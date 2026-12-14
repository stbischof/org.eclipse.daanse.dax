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
package org.eclipse.daanse.dax.engine.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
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
import org.eclipse.daanse.cwm.model.cwmx.tabular.TableInfo;
import org.eclipse.daanse.cwm.model.cwmx.tabular.TabularFactory;
import org.eclipse.daanse.cwm.model.cwmx.tabular.TabularModel;
import org.eclipse.daanse.dax.engine.api.DaxEngineResult;
import org.eclipse.daanse.dax.engine.api.DaxEngineSession;
import org.eclipse.daanse.dax.parser.ccc.CCCDaxParserProvider;
import org.eclipse.daanse.sql.dialect.api.Dialect;
import org.eclipse.daanse.sql.dialect.db.h2.H2Dialect;
import org.eclipse.daanse.sql.statement.api.exec.StatementExecutor;
import org.eclipse.daanse.sql.statement.exec.JdbcStatementExecutor;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Mehrspaltige Fremdschluessel: der zusammengesetzte CWM-FK (K1,K2) traegt
 * den Join — ohne jeden Tabular-Beziehungs-Eintrag (CWM-first).
 */
class CompositeRelationshipTest {

    private static final RelationalFactory RF = RelationalFactory.eINSTANCE;
    private static final TabularFactory TF = TabularFactory.eINSTANCE;

    private static Connection connection;
    private static DaxEngineSession session;
    private static DaxQueryEngineImpl engine;

    @BeforeAll
    static void setUp() throws Exception {
        connection = DriverManager.getConnection("jdbc:h2:mem:composite" + System.nanoTime() + ";DB_CLOSE_DELAY=-1");
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE DIM (K1 INT, K2 INT, LABEL VARCHAR(16), PRIMARY KEY (K1, K2))");
            statement.execute("""
                    CREATE TABLE FACT (ID INT PRIMARY KEY, K1 INT, K2 INT, AMOUNT DECIMAL(10,2),
                        FOREIGN KEY (K1, K2) REFERENCES DIM(K1, K2))""");
            statement.execute("INSERT INTO DIM VALUES (1,1,'A'),(1,2,'B')");
            statement.execute("INSERT INTO FACT VALUES (1,1,1,10.00),(2,1,2,20.00),(3,1,1,5.00)");
        }

        SQLSimpleType intType = simpleType("INTEGER", java.sql.Types.INTEGER);
        SQLSimpleType decimalType = simpleType("DECIMAL", java.sql.Types.DECIMAL);
        SQLSimpleType varcharType = simpleType("VARCHAR", java.sql.Types.VARCHAR);

        Schema schema = RF.createSchema();
        schema.setName("PUBLIC");
        schema.getOwnedElement().add(intType);
        schema.getOwnedElement().add(decimalType);
        schema.getOwnedElement().add(varcharType);

        Table dim = RF.createTable();
        dim.setName("DIM");
        schema.getOwnedElement().add(dim);
        Column dimK1 = column(dim, "K1", intType);
        Column dimK2 = column(dim, "K2", intType);
        column(dim, "LABEL", varcharType);
        PrimaryKey dimPk = RF.createPrimaryKey();
        dimPk.getFeature().add(dimK1);
        dimPk.getFeature().add(dimK2);
        dim.getOwnedElement().add(dimPk);

        Table fact = RF.createTable();
        fact.setName("FACT");
        schema.getOwnedElement().add(fact);
        column(fact, "ID", intType);
        Column factK1 = column(fact, "K1", intType);
        Column factK2 = column(fact, "K2", intType);
        column(fact, "AMOUNT", decimalType);
        ForeignKey fk = RF.createForeignKey();
        fk.setName("FK_FACT_DIM");
        fk.setUniqueKey(dimPk);
        fk.getFeature().add(factK1);
        fk.getFeature().add(factK2);
        fact.getOwnedElement().add(fk);

        TabularModel tabular = TF.createTabularModel();
        tabular.setName("Composite");
        tabular.getCwmSchemas().add(schema);
        tableInfo(tabular, dim);
        tableInfo(tabular, fact);
        // bewusst KEINE Tabular-Beziehung: der zusammengesetzte CWM-FK traegt

        StatementExecutor executor = new JdbcStatementExecutor(connection);
        Dialect dialect = new H2Dialect();
        session = new DaxEngineSession() {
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
        engine = new DaxQueryEngineImpl(new CCCDaxParserProvider());
    }

    @AfterAll
    static void tearDown() throws Exception {
        connection.close();
    }

    @Test
    void compositeForeignKeyCarriesJoin() {
        DaxEngineResult result = engine.executeQuery("""
                EVALUATE SUMMARIZECOLUMNS('DIM'[LABEL], "T", SUM('FACT'[AMOUNT]))
                ORDER BY 'DIM'[LABEL]""", session);
        assertThat(result.rows()).hasSize(2);
        assertThat(result.rows().get(0).get(0)).isEqualTo("A");
        assertThat((BigDecimal) result.rows().get(0).get(1)).isEqualByComparingTo("15");
        assertThat(result.rows().get(1).get(0)).isEqualTo("B");
        assertThat((BigDecimal) result.rows().get(1).get(1)).isEqualByComparingTo("20");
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
