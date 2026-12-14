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

import java.util.Locale;

import org.eclipse.daanse.dax.engine.core.binder.BoundModel;
import org.eclipse.daanse.dax.engine.core.binder.MeasureRegistry;
import org.eclipse.daanse.dax.engine.core.binder.TabularBinder;
import org.eclipse.daanse.dax.engine.core.planner.DaxPlanner;
import org.eclipse.daanse.dax.engine.core.sql.SqlPlanCompiler;
import org.eclipse.daanse.dax.engine.core.sql.SqlPlanCompiler.CompiledQuery;
import org.eclipse.daanse.dax.parser.ccc.CCCDaxParserProvider;
import org.eclipse.daanse.sql.statement.render.DialectSqlRenderer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Golden-SQL-Waechter: prueft die gerenderte SQL (H2-Dialekt) der
 * Kern-Konstrukte auf ihre tragenden Muster — Join ueber die Beziehung,
 * GROUP BY, CASE-Filter fuer CALCULATE, BLANK-COALESCE bei Addition,
 * UNION ALL fuer DAX-UNION.
 */
class SqlGoldenTest {

    private static EngineTestFixture fixture;
    private static BoundModel model;
    private static CCCDaxParserProvider parser;

    @BeforeAll
    static void setUp() {
        fixture = EngineTestFixture.create();
        model = new TabularBinder().bind(fixture);
        parser = new CCCDaxParserProvider();
    }

    @AfterAll
    static void tearDown() throws Exception {
        fixture.close();
    }

    private String sql(String dax) {
        try {
            var evaluate = parser.newParser(dax).parseDaxStatement().evaluateStatements().get(0);
            DaxPlanner planner = new DaxPlanner(model, new MeasureRegistry());
            CompiledQuery compiled = new SqlPlanCompiler(model).compile(planner.plan(evaluate));
            return new DialectSqlRenderer(fixture.dialect()).render(compiled.statement()).sql()
                    .toLowerCase(Locale.ROOT);
        } catch (org.eclipse.daanse.dax.parser.api.DaxParserException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void summarizeColumnsJoinsAndGroups() {
        String sql = sql("EVALUATE SUMMARIZECOLUMNS('PRODUCT'[NAME], \"Total\", SUM('FACT'[AMOUNT]))");
        assertThat(sql).contains("group by");
        assertThat(sql).contains("join");
        assertThat(sql).contains("sum(");
        assertThat(sql).containsIgnoringCase("product_id");
    }

    @Test
    void calculateBecomesCaseInsideAggregate() {
        String sql = sql("""
                EVALUATE SUMMARIZECOLUMNS('PRODUCT'[NAME], "A",
                    CALCULATE(SUM('FACT'[AMOUNT]), 'PRODUCT'[CATEGORY] = "Alpha"))""");
        assertThat(sql).contains("case");
        assertThat(sql).contains("when");
        assertThat(sql).contains("sum(");
    }

    @Test
    void additionUsesBlankCoalesce() {
        String sql = sql("EVALUATE ADDCOLUMNS('FACT', \"X\", 'FACT'[AMOUNT] + 1)");
        assertThat(sql).contains("coalesce");
        assertThat(sql).contains("is null");
    }

    @Test
    void additionOnNotNullColumnSkipsCoalesce() {
        // FACT.ID ist NOT NULL (CWM COLUMN_NO_NULLS) -> keine BLANK-Behandlung noetig
        String sql = sql("EVALUATE ADDCOLUMNS('FACT', \"X\", 'FACT'[ID] + 1)");
        assertThat(sql).doesNotContain("coalesce");
    }

    @Test
    void unionRendersUnionAll() {
        String sql = sql("EVALUATE UNION(VALUES('PRODUCT'[CATEGORY]), VALUES('PRODUCT'[CATEGORY]))");
        assertThat(sql).contains("union all");
    }

    @Test
    void distinctForValues() {
        String sql = sql("EVALUATE VALUES('PRODUCT'[CATEGORY])");
        assertThat(sql).contains("distinct");
    }

    @Test
    void samePeriodLastYearIsDialectPortable() {
        String sql = sql("""
                EVALUATE SUMMARIZECOLUMNS('DATES'[D], "P",
                    CALCULATE(SUM('FACT'[AMOUNT]), SAMEPERIODLASTYEAR('DATES'[D])))""");
        // Der Dialekt buchstabiert YEAR/MONTH/DAY (z. B. EXTRACT) — Hauptsache kein DATEADD
        assertThat(sql).doesNotContain("dateadd");
        assertThat(sql).contains("year");
        assertThat(sql).contains("month");
        assertThat(sql).contains("day");
    }

    @Test
    void filterBecomesWhere() {
        String sql = sql("EVALUATE FILTER('FACT', 'FACT'[AMOUNT] > 15)");
        assertThat(sql).contains("where");
        assertThat(sql).doesNotContain("order by"); // Sortierung ist Residual-Sache
    }
}
