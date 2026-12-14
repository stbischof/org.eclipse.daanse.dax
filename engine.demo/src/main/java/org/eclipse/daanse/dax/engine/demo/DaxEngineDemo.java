/*
 * Copyright (c) 2026 Contributors to the Eclipse Foundation.
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *   Stefan Bischof (bipolis.org) - initial
 */
package org.eclipse.daanse.dax.engine.demo;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;

import org.eclipse.daanse.cwm.model.cwm.resource.relational.Column;
import org.eclipse.daanse.cwm.model.cwm.resource.relational.ForeignKey;
import org.eclipse.daanse.cwm.model.cwm.resource.relational.PrimaryKey;
import org.eclipse.daanse.cwm.model.cwm.resource.relational.RelationalFactory;
import org.eclipse.daanse.cwm.model.cwm.resource.relational.SQLSimpleType;
import org.eclipse.daanse.cwm.model.cwm.resource.relational.Schema;
import org.eclipse.daanse.cwm.model.cwm.resource.relational.Table;
import org.eclipse.daanse.cwm.model.cwmx.tabular.ColumnInfo;
import org.eclipse.daanse.cwm.model.cwmx.tabular.Measure;
import org.eclipse.daanse.cwm.model.cwmx.tabular.TableInfo;
import org.eclipse.daanse.cwm.model.cwmx.tabular.TabularFactory;
import org.eclipse.daanse.cwm.model.cwmx.tabular.TabularModel;
import org.eclipse.daanse.dax.engine.api.DaxColumnDescriptor;
import org.eclipse.daanse.dax.engine.api.DaxEngineResult;
import org.eclipse.daanse.dax.engine.api.DaxEngineSession;
import org.eclipse.daanse.dax.engine.core.DaxQueryEngineImpl;
import org.eclipse.daanse.dax.parser.ccc.CCCDaxParserProvider;
import org.eclipse.daanse.sql.dialect.api.Dialect;
import org.eclipse.daanse.sql.dialect.db.h2.H2Dialect;
import org.eclipse.daanse.sql.statement.api.exec.StatementExecutor;
import org.eclipse.daanse.sql.statement.exec.JdbcStatementExecutor;

/**
 * Lauffaehige Demo der DAX-Engine (analog zur sql-Statement-Demo):
 * H2 befuellen, CWM+Tabular-Metadaten aufbauen, drei DAX-Anfragen
 * ausfuehren und die Ergebnisse ausgeben.
 */
public final class DaxEngineDemo {

    private static final RelationalFactory RF = RelationalFactory.eINSTANCE;
    private static final TabularFactory TF = TabularFactory.eINSTANCE;

    private DaxEngineDemo() {
    }

    public static void main(String[] args) throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:h2:mem:daxdemo;DB_CLOSE_DELAY=-1")) {
            createData(connection);
            DaxEngineSession session = session(connection);
            DaxQueryEngineImpl engine = new DaxQueryEngineImpl(new CCCDaxParserProvider());

            run(engine, session, "EVALUATE 'PRODUCT'");
            run(engine, session, """
                    EVALUATE SUMMARIZECOLUMNS('PRODUCT'[NAME], "Total", [Total Amount])
                    ORDER BY 'PRODUCT'[NAME]""");
            run(engine, session, "EVALUATE TOPN(2, 'FACT', 'FACT'[AMOUNT], DESC)");
        }
    }

    private static void run(DaxQueryEngineImpl engine, DaxEngineSession session, String dax) {
        System.out.println("-- DAX: " + dax.replace('\n', ' '));
        DaxEngineResult result = engine.executeQuery(dax, session);
        System.out.println(result.columns().stream().map(DaxColumnDescriptor::name).toList());
        result.rows().forEach(System.out::println);
        System.out.println();
    }

    private static void createData(Connection connection) throws Exception {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE PRODUCT (ID INT PRIMARY KEY, NAME VARCHAR(64))");
            statement.execute("""
                    CREATE TABLE FACT (ID INT PRIMARY KEY, PRODUCT_ID INT, AMOUNT DECIMAL(10,2),
                        FOREIGN KEY (PRODUCT_ID) REFERENCES PRODUCT(ID))""");
            statement.execute("INSERT INTO PRODUCT VALUES (1,'Widget'),(2,'Gadget')");
            statement.execute("INSERT INTO FACT VALUES (1,1,10.00),(2,1,20.00),(3,2,30.00)");
        }
    }

    private static DaxEngineSession session(Connection connection) {
        SQLSimpleType intType = simpleType("INTEGER", java.sql.Types.INTEGER);
        SQLSimpleType decimalType = simpleType("DECIMAL", java.sql.Types.DECIMAL);
        SQLSimpleType varcharType = simpleType("VARCHAR", java.sql.Types.VARCHAR);

        Schema schema = RF.createSchema();
        schema.setName("PUBLIC");
        schema.getOwnedElement().add(intType);
        schema.getOwnedElement().add(decimalType);
        schema.getOwnedElement().add(varcharType);

        Table product = RF.createTable();
        product.setName("PRODUCT");
        schema.getOwnedElement().add(product);
        Column productId = column(product, "ID", intType);
        column(product, "NAME", varcharType);
        PrimaryKey pk = RF.createPrimaryKey();
        pk.getFeature().add(productId);
        product.getOwnedElement().add(pk);

        Table fact = RF.createTable();
        fact.setName("FACT");
        schema.getOwnedElement().add(fact);
        column(fact, "ID", intType);
        Column factProductId = column(fact, "PRODUCT_ID", intType);
        column(fact, "AMOUNT", decimalType);
        ForeignKey fk = RF.createForeignKey();
        fk.setUniqueKey(pk);
        fk.getFeature().add(factProductId);
        fact.getOwnedElement().add(fk);

        TabularModel tabular = TF.createTabularModel();
        tabular.setName("Demo");
        tabular.getCwmSchemas().add(schema);

        TableInfo productInfo = tableInfo(tabular, product);
        TableInfo factInfo = tableInfo(tabular, fact);

        Measure total = TF.createMeasure();
        total.setName("Total Amount");
        total.setExpression("SUM(FACT[AMOUNT])");
        factInfo.getMeasures().add(total);

        // Keine Tabular-Beziehung noetig: der CWM-Fremdschluessel
        // FACT.PRODUCT_ID -> PRODUCT.ID traegt den Join (CWM-first).

        StatementExecutor executor = new JdbcStatementExecutor(connection);
        Dialect dialect = new H2Dialect();
        return new DaxEngineSession() {
            @Override
            public List<Schema> cwmSchemas() {
                return List.of(schema);
            }

            @Override
            public TabularModel tabularModel() {
                return tabular;
            }

            @Override
            public StatementExecutor executor() {
                return executor;
            }

            @Override
            public Dialect dialect() {
                return dialect;
            }
        };
    }

    private static TableInfo tableInfo(TabularModel tabular, Table cwmTable) {
        TableInfo info = TF.createTableInfo();
        info.setCwmTable(cwmTable);
        info.setCaption(cwmTable.getName());
        cwmTable.getFeature().stream()
                .filter(Column.class::isInstance)
                .map(Column.class::cast)
                .forEach(column -> {
                    ColumnInfo columnInfo = TF.createColumnInfo();
                    columnInfo.setCwmColumn(column);
                    info.getColumns().add(columnInfo);
                });
        tabular.getTables().add(info);
        return info;
    }

    private static ColumnInfo columnInfoOf(TableInfo table, String columnName) {
        return table.getColumns().stream()
                .filter(c -> columnName.equals(c.getCwmColumn().getName()))
                .findFirst().orElseThrow();
    }

    private static SQLSimpleType simpleType(String name, int typeNumber) {
        SQLSimpleType type = RF.createSQLSimpleType();
        type.setName(name);
        type.setTypeNumber(typeNumber);
        return type;
    }

    private static Column column(Table table, String name, SQLSimpleType type) {
        Column column = RF.createColumn();
        column.setName(name);
        column.setType(type);
        table.getFeature().add(column);
        return column;
    }
}
