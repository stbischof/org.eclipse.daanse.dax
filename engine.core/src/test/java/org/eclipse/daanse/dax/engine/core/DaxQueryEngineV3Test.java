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

import org.eclipse.daanse.dax.engine.api.DaxEngineResult;
import org.eclipse.daanse.dax.parser.ccc.CCCDaxParserProvider;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * v3-Umfang: Iterator-Aggregate (SUMX-Familie), RELATEDTABLE im
 * Zeilenkontext, Aggregate ohne CALCULATE im Zeilenkontext (kein
 * Kontextuebergang) sowie das dialektportable SAMEPERIODLASTYEAR.
 */
class DaxQueryEngineV3Test {

    private static EngineTestFixture fixture;
    private static DaxQueryEngineImpl engine;

    @BeforeAll
    static void setUp() {
        fixture = EngineTestFixture.create();
        engine = new DaxQueryEngineImpl(new CCCDaxParserProvider());
    }

    @AfterAll
    static void tearDown() throws Exception {
        fixture.close();
    }

    private DaxEngineResult run(String dax) {
        return engine.executeQuery(dax, fixture);
    }

    // ------------------------------------------------------------------
    // Iteratoren im Aggregatkontext
    // ------------------------------------------------------------------

    @Test
    void sumxInlineInSummarize() {
        DaxEngineResult result = run("""
                EVALUATE SUMMARIZECOLUMNS('PRODUCT'[CATEGORY], "S", SUMX('FACT', 'FACT'[AMOUNT] * 2))
                ORDER BY 'PRODUCT'[CATEGORY]""");
        assertThat(result.rows()).hasSize(2);
        assertThat((BigDecimal) result.rows().get(0).get(1)).isEqualByComparingTo("120"); // Alpha 60*2
        assertThat((BigDecimal) result.rows().get(1).get(1)).isEqualByComparingTo("10"); // Beta 5*2
    }

    @Test
    void countxCountsNonBlankExpressions() {
        DaxEngineResult result = run(
                "EVALUATE SUMMARIZECOLUMNS('PRODUCT'[CATEGORY], \"N\", COUNTX('FACT', 'FACT'[AMOUNT])) "
                        + "ORDER BY 'PRODUCT'[CATEGORY]");
        // COUNT ueber Ausdruck ignoriert NULL: Alpha 3, Beta 1 (NULL faellt raus)
        assertThat(((Number) result.rows().get(0).get(1)).longValue()).isEqualTo(3);
        assertThat(((Number) result.rows().get(1).get(1)).longValue()).isEqualTo(1);
    }

    // ------------------------------------------------------------------
    // RELATEDTABLE im Zeilenkontext
    // ------------------------------------------------------------------

    @Test
    void countRowsOverRelatedTable() {
        DaxEngineResult result = run("""
                EVALUATE ADDCOLUMNS('PRODUCT', "N", COUNTROWS(RELATEDTABLE('FACT')))
                ORDER BY 'PRODUCT'[NAME]""");
        // Gadget 1, Gizmo 2, Widget 2
        assertThat(((Number) result.rows().get(0).get(3)).longValue()).isEqualTo(1);
        assertThat(((Number) result.rows().get(1).get(3)).longValue()).isEqualTo(2);
        assertThat(((Number) result.rows().get(2).get(3)).longValue()).isEqualTo(2);
    }

    @Test
    void sumxOverRelatedTable() {
        DaxEngineResult result = run("""
                EVALUATE ADDCOLUMNS('PRODUCT', "S", SUMX(RELATEDTABLE('FACT'), 'FACT'[AMOUNT]))
                ORDER BY 'PRODUCT'[NAME]""");
        // Gadget 30, Gizmo 5 (NULL zaehlt nicht), Widget 30
        assertThat((BigDecimal) result.rows().get(0).get(3)).isEqualByComparingTo("30");
        assertThat((BigDecimal) result.rows().get(1).get(3)).isEqualByComparingTo("5");
        assertThat((BigDecimal) result.rows().get(2).get(3)).isEqualByComparingTo("30");
    }

    @Test
    void sumxOverRelatedTableWithExpression() {
        DaxEngineResult result = run("""
                EVALUATE ADDCOLUMNS('PRODUCT', "S", SUMX(RELATEDTABLE('FACT'), 'FACT'[AMOUNT] * 2))
                ORDER BY 'PRODUCT'[NAME]""");
        // Gadget 60, Gizmo 10, Widget 60
        assertThat((BigDecimal) result.rows().get(0).get(3)).isEqualByComparingTo("60");
        assertThat((BigDecimal) result.rows().get(1).get(3)).isEqualByComparingTo("10");
        assertThat((BigDecimal) result.rows().get(2).get(3)).isEqualByComparingTo("60");
    }

    // ------------------------------------------------------------------
    // Aggregat ohne CALCULATE im Zeilenkontext: kein Kontextuebergang
    // ------------------------------------------------------------------

    @Test
    void plainAggregateInRowContextIgnoresRow() {
        DaxEngineResult result = run("EVALUATE ADDCOLUMNS('PRODUCT', \"All\", SUM('FACT'[AMOUNT]))");
        assertThat(result.rows()).hasSize(3);
        // Gesamtsumme 65 fuer jede Zeile — die Zeile filtert NICHT
        for (var row : result.rows()) {
            assertThat((BigDecimal) row.get(3)).isEqualByComparingTo("65");
        }
    }

    @Test
    void tableFilterHidesForbiddenTables() {
        var filtered = new org.eclipse.daanse.dax.engine.api.DaxEngineSession() {
            @Override
            public java.util.List<org.eclipse.daanse.cwm.model.cwm.resource.relational.Schema> cwmSchemas() {
                return fixture.cwmSchemas();
            }

            @Override
            public org.eclipse.daanse.cwm.model.cwmx.tabular.TabularModel tabularModel() {
                return fixture.tabularModel();
            }

            @Override
            public org.eclipse.daanse.sql.statement.api.exec.StatementExecutor executor() {
                return fixture.executor();
            }

            @Override
            public org.eclipse.daanse.sql.dialect.api.Dialect dialect() {
                return fixture.dialect();
            }

            @Override
            public java.util.function.Predicate<String> tableFilter() {
                return tableName -> !"CUSTOMER".equalsIgnoreCase(tableName);
            }
        };
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> engine.executeQuery("EVALUATE 'CUSTOMER'", filtered))
                .isInstanceOf(org.eclipse.daanse.dax.engine.api.DaxEngineException.class)
                .extracting(e -> ((org.eclipse.daanse.dax.engine.api.DaxEngineException) e).code())
                .isEqualTo(org.eclipse.daanse.dax.engine.api.DaxEngineErrorCodes.BIND_TABLE);
        // erlaubte Tabellen bleiben nutzbar
        assertThat(engine.executeQuery("EVALUATE 'PRODUCT'", filtered).rowCount()).isEqualTo(3);
    }

    @Test
    void calculateInRowContextTriggersTransition() {
        DaxEngineResult result = run("""
                EVALUATE ADDCOLUMNS('PRODUCT', "T", CALCULATE(SUM('FACT'[AMOUNT])))
                ORDER BY 'PRODUCT'[NAME]""");
        // CALCULATE loest den Kontextuebergang aus: pro Produkt
        assertThat((BigDecimal) result.rows().get(0).get(3)).isEqualByComparingTo("30"); // Gadget
        assertThat((BigDecimal) result.rows().get(1).get(3)).isEqualByComparingTo("5"); // Gizmo
        assertThat((BigDecimal) result.rows().get(2).get(3)).isEqualByComparingTo("30"); // Widget
    }
}
