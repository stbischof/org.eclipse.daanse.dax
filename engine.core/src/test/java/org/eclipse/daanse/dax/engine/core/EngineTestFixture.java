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

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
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
import org.eclipse.daanse.cwm.model.cwmx.tabular.Relationship;
import org.eclipse.daanse.cwm.model.cwmx.tabular.TableInfo;
import org.eclipse.daanse.cwm.model.cwmx.tabular.TabularFactory;
import org.eclipse.daanse.cwm.model.cwmx.tabular.TabularModel;
import org.eclipse.daanse.dax.engine.api.DaxEngineSession;
import org.eclipse.daanse.sql.dialect.api.Dialect;
import org.eclipse.daanse.sql.dialect.db.h2.H2Dialect;
import org.eclipse.daanse.sql.statement.api.exec.StatementExecutor;
import org.eclipse.daanse.sql.statement.exec.JdbcStatementExecutor;

/**
 * H2-Fixture: SALES-Sternschema (FACT mit aktiver Beziehung zu PRODUCT und
 * inaktiver zu CUSTOMER), CWM-Metadaten programmatisch, Tabular-Side-Car
 * mit Kennzahlen.
 *
 * <pre>
 * PRODUCT: (1, Widget, Alpha), (2, Gadget, Alpha), (3, Gizmo, Beta)
 * CUSTOMER: (1, Jena), (2, Erfurt)
 * FACT: id, product_id, customer_id, amount
 *   (1,1,1,10.00) (2,1,2,20.00) (3,2,1,30.00) (4,3,2,NULL) (5,3,1,5.00)
 * </pre>
 */
public final class EngineTestFixture implements DaxEngineSession, AutoCloseable {

    private static final RelationalFactory RF = RelationalFactory.eINSTANCE;
    private static final TabularFactory TF = TabularFactory.eINSTANCE;

    private final Connection connection;
    private final Schema schema;
    private final TabularModel tabular;
    private final StatementExecutor executor;
    private final Dialect dialect = new H2Dialect();

    private EngineTestFixture(Connection connection, Schema schema, TabularModel tabular) {
        this.connection = connection;
        this.schema = schema;
        this.tabular = tabular;
        this.executor = new JdbcStatementExecutor(connection);
    }

    public static EngineTestFixture create() {
        try {
            Connection connection = DriverManager
                    .getConnection("jdbc:h2:mem:daxengine" + System.nanoTime() + ";DB_CLOSE_DELAY=-1");
            createData(connection);
            Schema schema = createCwm();
            TabularModel tabular = createTabular(schema);
            return new EngineTestFixture(connection, schema, tabular);
        } catch (SQLException e) {
            throw new IllegalStateException("H2-Fixture nicht aufbaubar", e);
        }
    }

    private static void createData(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE PRODUCT (ID INT PRIMARY KEY, NAME VARCHAR(64), CATEGORY VARCHAR(32))");
            statement.execute("CREATE TABLE CUSTOMER (ID INT PRIMARY KEY, CITY VARCHAR(64))");
            statement.execute("CREATE TABLE DATES (D DATE PRIMARY KEY)");
            statement.execute("""
                    CREATE TABLE FACT (ID INT PRIMARY KEY, PRODUCT_ID INT, CUSTOMER_ID INT, AMOUNT DECIMAL(10,2),
                        SALES_DATE DATE,
                        FOREIGN KEY (PRODUCT_ID) REFERENCES PRODUCT(ID),
                        FOREIGN KEY (CUSTOMER_ID) REFERENCES CUSTOMER(ID),
                        FOREIGN KEY (SALES_DATE) REFERENCES DATES(D))""");
            statement.execute("INSERT INTO PRODUCT VALUES (1,'Widget','Alpha'),(2,'Gadget','Alpha'),(3,'Gizmo','Beta')");
            statement.execute("INSERT INTO CUSTOMER VALUES (1,'Jena'),(2,'Erfurt')");
            statement.execute("""
                    INSERT INTO DATES VALUES ('2025-01-15'),('2025-02-15'),('2025-03-15'),('2026-01-15'),('2026-02-15')""");
            statement.execute("""
                    INSERT INTO FACT VALUES (1,1,1,10.00,'2025-01-15'),(2,1,2,20.00,'2025-02-15'),
                        (3,2,1,30.00,'2025-03-15'),(4,3,2,NULL,'2026-01-15'),(5,3,1,5.00,'2026-02-15')""");
        }
    }

    private static Schema createCwm() {
        SQLSimpleType intType = simpleType("INTEGER", java.sql.Types.INTEGER);
        SQLSimpleType decimalType = simpleType("DECIMAL", java.sql.Types.DECIMAL);
        SQLSimpleType varcharType = simpleType("VARCHAR", java.sql.Types.VARCHAR);
        SQLSimpleType dateType = simpleType("DATE", java.sql.Types.DATE);

        Schema schema = RF.createSchema();
        schema.setName("PUBLIC");
        schema.getOwnedElement().add(intType);
        schema.getOwnedElement().add(decimalType);
        schema.getOwnedElement().add(varcharType);
        schema.getOwnedElement().add(dateType);

        Table product = table(schema, "PRODUCT");
        column(product, "ID", intType);
        column(product, "NAME", varcharType);
        column(product, "CATEGORY", varcharType);
        primaryKey(product, "ID");

        Table customer = table(schema, "CUSTOMER");
        column(customer, "ID", intType);
        column(customer, "CITY", varcharType);
        primaryKey(customer, "ID");

        Table dates = table(schema, "DATES");
        column(dates, "D", dateType);
        primaryKey(dates, "D");

        Table fact = table(schema, "FACT");
        column(fact, "ID", intType);
        column(fact, "PRODUCT_ID", intType);
        column(fact, "CUSTOMER_ID", intType);
        Column amount = column(fact, "AMOUNT", decimalType);
        amount.setIsNullable(
                org.eclipse.daanse.cwm.model.cwm.resource.relational.enumerations.NullableType.COLUMN_NULLABLE);
        column(fact, "SALES_DATE", dateType);
        primaryKey(fact, "ID");
        foreignKey(fact, "PRODUCT_ID", product);
        foreignKey(fact, "CUSTOMER_ID", customer);
        foreignKey(fact, "SALES_DATE", dates);

        return schema;
    }

    private static TabularModel createTabular(Schema schema) {
        TabularModel tabular = TF.createTabularModel();
        tabular.setName("Sales");
        tabular.getCwmSchemas().add(schema);

        TableInfo productInfo = tableInfo(tabular, schema, "PRODUCT");
        TableInfo customerInfo = tableInfo(tabular, schema, "CUSTOMER");
        TableInfo datesInfo = tableInfo(tabular, schema, "DATES");
        TableInfo factInfo = tableInfo(tabular, schema, "FACT");

        Measure total = TF.createMeasure();
        total.setName("Total Amount");
        total.setExpression("SUM(FACT[AMOUNT])");
        factInfo.getMeasures().add(total);

        Measure orders = TF.createMeasure();
        orders.setName("Order Count");
        orders.setExpression("COUNTROWS(FACT)");
        factInfo.getMeasures().add(orders);

        // FactProduct/FactDates kommen aus den CWM-Fremdschluesseln
        // (CWM-first); nur der Override auf inaktiv steht im Side-Car.
        Relationship toCustomer = TF.createRelationship();
        toCustomer.setName("FactCustomer");
        toCustomer.getFromColumns().add(columnInfoOf(factInfo, "CUSTOMER_ID"));
        toCustomer.getToColumns().add(columnInfoOf(customerInfo, "ID"));
        toCustomer.setActive(false);
        tabular.getRelationships().add(toCustomer);

        tabular.setCapabilities(org.eclipse.daanse.dax.engine.api.DaxEngineCapabilities.supported());

        return tabular;
    }

    private static TableInfo tableInfo(TabularModel tabular, Schema schema, String tableName) {
        Table cwmTable = (Table) schema.getOwnedElement().stream()
                .filter(Table.class::isInstance)
                .filter(t -> tableName.equals(((Table) t).getName()))
                .findFirst().orElseThrow();
        TableInfo info = TF.createTableInfo();
        info.setCwmTable(cwmTable);
        info.setCaption(tableName);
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

    private static Table table(Schema schema, String name) {
        Table table = RF.createTable();
        table.setName(name);
        schema.getOwnedElement().add(table);
        return table;
    }

    private static Column column(Table table, String name, SQLSimpleType type) {
        Column column = RF.createColumn();
        column.setName(name);
        column.setType(type);
        table.getFeature().add(column);
        return column;
    }

    private static void primaryKey(Table table, String columnName) {
        PrimaryKey pk = RF.createPrimaryKey();
        pk.setName("PK_" + table.getName());
        table.getFeature().stream()
                .filter(Column.class::isInstance)
                .map(Column.class::cast)
                .filter(c -> columnName.equals(c.getName()))
                .findFirst()
                .ifPresent(c -> pk.getFeature().add(c));
        table.getOwnedElement().add(pk);
    }

    private static void foreignKey(Table table, String columnName, Table target) {
        PrimaryKey targetPk = (PrimaryKey) target.getOwnedElement().stream()
                .filter(PrimaryKey.class::isInstance)
                .findFirst().orElseThrow();
        ForeignKey fk = RF.createForeignKey();
        fk.setName("FK_" + table.getName() + "_" + target.getName());
        fk.setUniqueKey(targetPk);
        table.getFeature().stream()
                .filter(Column.class::isInstance)
                .map(Column.class::cast)
                .filter(c -> columnName.equals(c.getName()))
                .findFirst()
                .ifPresent(c -> fk.getFeature().add(c));
        table.getOwnedElement().add(fk);
    }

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

    @Override
    public void close() throws SQLException {
        connection.close();
    }
}
