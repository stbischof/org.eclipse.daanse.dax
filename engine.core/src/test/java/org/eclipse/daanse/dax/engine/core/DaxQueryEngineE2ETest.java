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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import java.util.Comparator;

import org.eclipse.daanse.dax.engine.api.DaxEngineErrorCodes;
import org.eclipse.daanse.dax.engine.api.DaxEngineException;
import org.eclipse.daanse.dax.engine.api.DaxEngineResult;
import org.eclipse.daanse.dax.parser.ccc.CCCDaxParserProvider;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Ende-zu-Ende: DAX-Text → Engine → H2 → Ergebniszeilen. Deckt den
 * v1-Umfang ab (Report-Kern + Set-Ops + CROSSJOIN) inklusive
 * BLANK-Faellen und stabiler Fehlercodes.
 */
class DaxQueryEngineE2ETest {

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

    /** Fixture-Session mit XMLA-Parametern (Delegation, nur parameters() anders). */
    private static org.eclipse.daanse.dax.engine.api.DaxEngineSession withParameters(
            java.util.Map<String, Object> parameters) {
        return new org.eclipse.daanse.dax.engine.api.DaxEngineSession() {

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
            public java.util.Map<String, Object> parameters() {
                return parameters;
            }
        };
    }

    // ------------------------------------------------------------------
    // Tabellenzugriff und Filter
    // ------------------------------------------------------------------

    @Test
    void evaluateTable() {
        DaxEngineResult result = run("EVALUATE 'PRODUCT'");
        assertThat(result.columns()).extracting(c -> c.name())
                .containsExactly("PRODUCT[ID]", "PRODUCT[NAME]", "PRODUCT[CATEGORY]");
        assertThat(result.rowCount()).isEqualTo(3);
    }

    @Test
    void evaluateFilter() {
        DaxEngineResult result = run("EVALUATE FILTER('PRODUCT', 'PRODUCT'[CATEGORY] = \"Alpha\")");
        assertThat(result.rowCount()).isEqualTo(2);
    }

    @Test
    void evaluateFilterWithComparison() {
        DaxEngineResult result = run("EVALUATE FILTER('FACT', 'FACT'[AMOUNT] > 15)");
        assertThat(result.rowCount()).isEqualTo(2); // 20.00 und 30.00; NULL faellt raus
    }

    @Test
    void filterOnBlank() {
        DaxEngineResult result = run("EVALUATE FILTER('FACT', ISBLANK('FACT'[AMOUNT]))");
        assertThat(result.rowCount()).isEqualTo(1);
    }

    @Test
    void selectColumns() {
        DaxEngineResult result = run(
                "EVALUATE SELECTCOLUMNS('PRODUCT', \"Name\", 'PRODUCT'[NAME], \"Cat\", 'PRODUCT'[CATEGORY])");
        assertThat(result.columns()).extracting(c -> c.name()).containsExactly("Name", "Cat");
        assertThat(result.rowCount()).isEqualTo(3);
    }

    @Test
    void addColumnsComputes() {
        DaxEngineResult result = run(
                "EVALUATE ADDCOLUMNS('FACT', \"Doubled\", 'FACT'[AMOUNT] * 2)");
        assertThat(result.columns()).hasSize(6); // 5 FACT-Spalten + berechnete
        // NULL*2 bleibt BLANK
        List<Object> gizmoRow = result.rows().stream()
                .filter(r -> Integer.valueOf(4).equals(((Number) r.get(0)).intValue()))
                .findFirst().orElseThrow();
        assertThat(gizmoRow.get(5)).isNull();
    }

    // ------------------------------------------------------------------
    // Aggregation und Beziehungen
    // ------------------------------------------------------------------

    @Test
    void summarizeColumnsWithMeasureOverRelationship() {
        DaxEngineResult result = run("""
                EVALUATE SUMMARIZECOLUMNS('PRODUCT'[NAME], "Total", SUM('FACT'[AMOUNT]))
                ORDER BY 'PRODUCT'[NAME]""");
        assertThat(result.columns()).extracting(c -> c.name()).containsExactly("PRODUCT[NAME]", "Total");
        assertThat(result.rows()).hasSize(3);
        // Gadget=30, Gizmo=5 (NULL zaehlt nicht), Widget=30
        assertThat(result.rows().get(0).get(0)).isEqualTo("Gadget");
        assertThat(((BigDecimal) result.rows().get(0).get(1))).isEqualByComparingTo("30");
        assertThat(result.rows().get(1).get(0)).isEqualTo("Gizmo");
        assertThat(((BigDecimal) result.rows().get(1).get(1))).isEqualByComparingTo("5");
        assertThat(result.rows().get(2).get(0)).isEqualTo("Widget");
        assertThat(((BigDecimal) result.rows().get(2).get(1))).isEqualByComparingTo("30");
    }

    @Test
    void modelMeasureIsResolved() {
        DaxEngineResult result = run(
                "EVALUATE SUMMARIZECOLUMNS('PRODUCT'[CATEGORY], \"T\", [Total Amount]) ORDER BY 'PRODUCT'[CATEGORY]");
        assertThat(result.rows()).hasSize(2);
        assertThat(((BigDecimal) result.rows().get(0).get(1))).isEqualByComparingTo("60"); // Alpha
        assertThat(((BigDecimal) result.rows().get(1).get(1))).isEqualByComparingTo("5"); // Beta
    }

    @Test
    void defineMeasureWithCalculateFilter() {
        DaxEngineResult result = run("""
                DEFINE MEASURE FACT[Alpha Amount] = CALCULATE(SUM(FACT[AMOUNT]), PRODUCT[CATEGORY] = "Alpha")
                EVALUATE SUMMARIZECOLUMNS('PRODUCT'[CATEGORY], "A", [Alpha Amount])
                ORDER BY 'PRODUCT'[CATEGORY]""");
        assertThat(result.rows()).hasSize(2);
        assertThat(((BigDecimal) result.rows().get(0).get(1))).isEqualByComparingTo("60"); // Alpha
        assertThat(result.rows().get(1).get(1)).isNull(); // Beta: kein Alpha-Umsatz -> BLANK
    }

    @Test
    void countRowsMeasure() {
        DaxEngineResult result = run(
                "EVALUATE SUMMARIZECOLUMNS('PRODUCT'[CATEGORY], \"N\", [Order Count]) ORDER BY 'PRODUCT'[CATEGORY]");
        assertThat(result.rows()).hasSize(2);
        assertThat(((Number) result.rows().get(0).get(1)).longValue()).isEqualTo(3); // Alpha
        assertThat(((Number) result.rows().get(1).get(1)).longValue()).isEqualTo(2); // Beta
    }

    @Test
    void relatedOverActiveRelationship() {
        DaxEngineResult result = run(
                "EVALUATE FILTER(ADDCOLUMNS('FACT', \"Cat\", RELATED('PRODUCT'[CATEGORY])), 'FACT'[AMOUNT] > 5)");
        assertThat(result.rowCount()).isEqualTo(3);
    }

    @Test
    void relatedOverInactiveRelationshipFails() {
        assertThatThrownBy(() -> run("EVALUATE ADDCOLUMNS('FACT', \"City\", RELATED('CUSTOMER'[CITY]))"))
                .isInstanceOf(DaxEngineException.class)
                .extracting(e -> ((DaxEngineException) e).code())
                .isEqualTo(DaxEngineErrorCodes.RELATIONSHIP);
    }

    // ------------------------------------------------------------------
    // TOPN, ORDER BY, START AT, VALUES
    // ------------------------------------------------------------------

    @Test
    void topNWithTies() {
        // AMOUNT absteigend: 30, 20, 10, 5, NULL — TOPN(1) ohne Ties = 1 Zeile
        DaxEngineResult top1 = run("EVALUATE TOPN(1, 'FACT', 'FACT'[AMOUNT], DESC)");
        assertThat(top1.rowCount()).isEqualTo(1);

        // Kategorie-Ties: PRODUCT nach CATEGORY absteigend — 'Beta' 1x;
        // TOPN(2, ..., CATEGORY, DESC) → Beta + beide Alpha? nein: 2. Platz 'Alpha' doppelt → Ties
        DaxEngineResult ties = run("EVALUATE TOPN(2, 'PRODUCT', 'PRODUCT'[CATEGORY], DESC)");
        assertThat(ties.rowCount()).isEqualTo(3); // Beta, Alpha, Alpha (Ties mitgenommen)
    }

    @Test
    void orderByDescending() {
        DaxEngineResult result = run("""
                EVALUATE SELECTCOLUMNS('FACT', "Id", 'FACT'[ID])
                ORDER BY [Id] DESC""");
        assertThat(result.rows()).extracting(r -> ((Number) r.get(0)).intValue()).containsExactly(5, 4, 3, 2, 1);
    }

    @Test
    void startAtBeginsAtSortKeyValue() {
        // DESC 5,4,3,2,1 mit START AT 2: erst ab dem Schluesselwert 2
        DaxEngineResult result = run("""
                EVALUATE SELECTCOLUMNS('FACT', "Id", 'FACT'[ID])
                ORDER BY [Id] DESC
                START AT 2""");
        assertThat(result.rows()).extracting(r -> ((Number) r.get(0)).intValue()).containsExactly(2, 1);
    }

    @Test
    void startAtWithStringValueOnLeadingKey() {
        // Kategorien ASC: Alpha, Alpha, Beta — START AT "Beta" laesst Alpha aus
        DaxEngineResult result = run("""
                EVALUATE 'PRODUCT'
                ORDER BY 'PRODUCT'[CATEGORY], 'PRODUCT'[ID]
                START AT "Beta" """);
        assertThat(result.rowCount()).isEqualTo(1);
    }

    @Test
    void startAtWithParameterValue() {
        DaxEngineResult result = engine.executeQuery("""
                EVALUATE SELECTCOLUMNS('FACT', "Id", 'FACT'[ID])
                ORDER BY [Id] DESC
                START AT @StartId""", withParameters(java.util.Map.of("StartId", 2)));
        assertThat(result.rows()).extracting(r -> ((Number) r.get(0)).intValue()).containsExactly(2, 1);
    }

    @Test
    void unknownParameterIsRejected() {
        assertThatThrownBy(() -> run("""
                EVALUATE SELECTCOLUMNS('FACT', "Id", 'FACT'[ID])
                ORDER BY [Id]
                START AT @Missing"""))
                .isInstanceOf(DaxEngineException.class)
                .extracting(e -> ((DaxEngineException) e).code())
                .isEqualTo("DAXE-PARAM-001");
    }

    @Test
    void parameterInFilterPredicate() {
        // AMOUNT-Werte: 30, 20, 10, 5, NULL — > 15 trifft zwei Zeilen
        DaxEngineResult result = engine.executeQuery(
                "EVALUATE FILTER('FACT', 'FACT'[AMOUNT] > @Min)",
                withParameters(java.util.Map.of("Min", 15)));
        assertThat(result.rowCount()).isEqualTo(2);
    }

    // ------------------------------------------------------------------
    // Multi-EVALUATE-Batch
    // ------------------------------------------------------------------

    @Test
    void batchYieldsOneResultPerEvaluate() {
        var results = engine.executeQueryBatch("""
                DEFINE MEASURE FACT[Total] = SUM(FACT[AMOUNT])
                EVALUATE SUMMARIZECOLUMNS('PRODUCT'[CATEGORY], "T", [Total])
                EVALUATE VALUES('PRODUCT'[CATEGORY])""", fixture);
        assertThat(results).hasSize(2);
        assertThat(results.get(0).columns()).extracting(c -> c.name())
                .containsExactly("PRODUCT[CATEGORY]", "T");
        assertThat(results.get(1).columns()).hasSize(1);
        assertThat(results.get(1).rowCount()).isEqualTo(2);
    }

    @Test
    void singleStatementApiRejectsBatches() {
        assertThatThrownBy(() -> run("EVALUATE 'PRODUCT' EVALUATE 'CUSTOMER'"))
                .isInstanceOf(DaxEngineException.class)
                .hasMessageContaining("genau ein EVALUATE");
    }

    @Test
    void valuesDistinct() {
        DaxEngineResult result = run("EVALUATE VALUES('PRODUCT'[CATEGORY])");
        assertThat(result.rowCount()).isEqualTo(2);
    }

    // ------------------------------------------------------------------
    // Set-Operationen und CROSSJOIN
    // ------------------------------------------------------------------

    @Test
    void unionKeepsDuplicates() {
        DaxEngineResult result = run(
                "EVALUATE UNION(VALUES('PRODUCT'[CATEGORY]), VALUES('PRODUCT'[CATEGORY]))");
        assertThat(result.rowCount()).isEqualTo(4); // DAX-UNION dedupliziert nicht
    }

    @Test
    void exceptAndIntersect() {
        DaxEngineResult except = run("""
                EVALUATE EXCEPT(SELECTCOLUMNS('PRODUCT', "N", 'PRODUCT'[NAME]),
                    SELECTCOLUMNS(FILTER('PRODUCT', 'PRODUCT'[CATEGORY] = "Alpha"), "N", 'PRODUCT'[NAME]))""");
        assertThat(except.rowCount()).isEqualTo(1); // nur Gizmo

        DaxEngineResult intersect = run("""
                EVALUATE INTERSECT(SELECTCOLUMNS('PRODUCT', "N", 'PRODUCT'[NAME]),
                    SELECTCOLUMNS(FILTER('PRODUCT', 'PRODUCT'[CATEGORY] = "Alpha"), "N", 'PRODUCT'[NAME]))""");
        assertThat(intersect.rowCount()).isEqualTo(2); // Widget, Gadget
    }

    @Test
    void crossJoin() {
        DaxEngineResult result = run("EVALUATE CROSSJOIN('PRODUCT', 'CUSTOMER')");
        assertThat(result.rowCount()).isEqualTo(6);
        assertThat(result.columns()).hasSize(5);
    }

    // ------------------------------------------------------------------
    // Fehlercodes
    // ------------------------------------------------------------------

    @Test
    void unknownTable() {
        assertCode("EVALUATE 'NOPE'", DaxEngineErrorCodes.BIND_TABLE);
    }

    @Test
    void unknownColumn() {
        assertCode("EVALUATE FILTER('PRODUCT', 'PRODUCT'[NOPE] = 1)", DaxEngineErrorCodes.BIND_COLUMN);
    }

    @Test
    void unknownMeasure() {
        assertCode("EVALUATE SUMMARIZECOLUMNS('PRODUCT'[NAME], \"X\", [No Such Measure])",
                DaxEngineErrorCodes.BIND_COLUMN);
    }

    @Test
    void unsupportedFunctionNamesFunction() {
        assertThatThrownBy(() -> run("EVALUATE GENERATE('PRODUCT', 'CUSTOMER')"))
                .isInstanceOf(DaxEngineException.class)
                .hasMessageContaining("GENERATE")
                .extracting(e -> ((DaxEngineException) e).code())
                .isEqualTo(DaxEngineErrorCodes.UNSUPPORTED_FUNCTION);
    }

    @Test
    void parseErrorHasCode() {
        assertCode("EVALUATE FILTER(", DaxEngineErrorCodes.PARSE);
    }

    @Test
    void syntaxOnlyStatementRejected() {
        assertCode("EVALUATE SUMMARIZECOLUMNS('PRODUCT'[NAME], FILTER('FACT', 'FACT'[AMOUNT] > 1), \"T\", [Total Amount])",
                DaxEngineErrorCodes.UNSUPPORTED_CONSTRUCT);
    }

    private void assertCode(String dax, String code) {
        assertThatThrownBy(() -> run(dax))
                .isInstanceOf(DaxEngineException.class)
                .extracting(e -> ((DaxEngineException) e).code())
                .isEqualTo(code);
    }
}
