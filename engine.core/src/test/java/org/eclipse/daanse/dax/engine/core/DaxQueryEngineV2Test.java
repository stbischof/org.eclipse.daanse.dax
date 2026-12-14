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

import org.eclipse.daanse.cwm.model.cwmx.tabular.Cardinality;
import org.eclipse.daanse.cwm.model.cwmx.tabular.Relationship;
import org.eclipse.daanse.dax.engine.api.DaxEngineErrorCodes;
import org.eclipse.daanse.dax.engine.api.DaxEngineException;
import org.eclipse.daanse.dax.engine.api.DaxEngineResult;
import org.eclipse.daanse.dax.parser.ccc.CCCDaxParserProvider;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * v2-Umfang: VAR…RETURN, erweiterte CALCULATE-Filter (Vergleich, ALL),
 * Kontexttransition (Kennzahl im Zeilenkontext, korrelierte Subquery),
 * Zeitintelligenz-Erstausbau (TOTALYTD, SAMEPERIODLASTYEAR) und
 * MANY_TO_MANY-Ablehnung.
 */
class DaxQueryEngineV2Test {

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
    // VAR ... RETURN
    // ------------------------------------------------------------------

    @Test
    void varInMeasure() {
        DaxEngineResult result = run("""
                DEFINE MEASURE FACT[M] = VAR t = SUM(FACT[AMOUNT]) RETURN t
                EVALUATE SUMMARIZECOLUMNS('PRODUCT'[CATEGORY], "M", [M])
                ORDER BY 'PRODUCT'[CATEGORY]""");
        assertThat(result.rows()).hasSize(2);
        assertThat((BigDecimal) result.rows().get(0).get(1)).isEqualByComparingTo("60");
        assertThat((BigDecimal) result.rows().get(1).get(1)).isEqualByComparingTo("5");
    }

    @Test
    void varInFilterExpression() {
        DaxEngineResult result = run(
                "EVALUATE FILTER('FACT', VAR limit = 15 RETURN 'FACT'[AMOUNT] > limit)");
        assertThat(result.rowCount()).isEqualTo(2);
    }

    @Test
    void nestedVarsShadow() {
        DaxEngineResult result = run("""
                EVALUATE FILTER('FACT', VAR a = 10 RETURN (VAR b = a + 5 RETURN 'FACT'[AMOUNT] > b))""");
        assertThat(result.rowCount()).isEqualTo(2); // > 15
    }

    // ------------------------------------------------------------------
    // CALCULATE: Vergleichsfilter und ALL
    // ------------------------------------------------------------------

    @Test
    void calculateComparisonFilter() {
        DaxEngineResult result = run("""
                EVALUATE SUMMARIZECOLUMNS('PRODUCT'[CATEGORY], "Big",
                    CALCULATE(SUM('FACT'[AMOUNT]), 'FACT'[AMOUNT] >= 20))
                ORDER BY 'PRODUCT'[CATEGORY]""");
        assertThat(result.rows()).hasSize(2);
        assertThat((BigDecimal) result.rows().get(0).get(1)).isEqualByComparingTo("50"); // Alpha: 20+30
        assertThat(result.rows().get(1).get(1)).isNull(); // Beta: nichts >= 20
    }

    @Test
    void calculateAllRemovesGroupContext() {
        DaxEngineResult result = run("""
                EVALUATE SUMMARIZECOLUMNS('PRODUCT'[CATEGORY], "All",
                    CALCULATE(SUM('FACT'[AMOUNT]), ALL('PRODUCT')))
                ORDER BY 'PRODUCT'[CATEGORY]""");
        assertThat(result.rows()).hasSize(2);
        // Gesamtsumme 65 fuer jede Gruppe
        assertThat((BigDecimal) result.rows().get(0).get(1)).isEqualByComparingTo("65");
        assertThat((BigDecimal) result.rows().get(1).get(1)).isEqualByComparingTo("65");
    }

    @Test
    void calculateAllColumnKeepsOtherFilters() {
        DaxEngineResult result = run("""
                EVALUATE SUMMARIZECOLUMNS('PRODUCT'[CATEGORY], "AllCat",
                    CALCULATE(SUM('FACT'[AMOUNT]), REMOVEFILTERS('PRODUCT'[CATEGORY]), 'FACT'[AMOUNT] >= 20))
                ORDER BY 'PRODUCT'[CATEGORY]""");
        assertThat(result.rows()).hasSize(2);
        // Ueber alle Kategorien, aber nur Betraege >= 20: 20+30 = 50
        assertThat((BigDecimal) result.rows().get(0).get(1)).isEqualByComparingTo("50");
        assertThat((BigDecimal) result.rows().get(1).get(1)).isEqualByComparingTo("50");
    }

    // ------------------------------------------------------------------
    // Kontexttransition
    // ------------------------------------------------------------------

    @Test
    void measureInFilterRowContext() {
        DaxEngineResult result = run("EVALUATE FILTER('PRODUCT', [Total Amount] > 20)");
        // Widget 30, Gadget 30, Gizmo 5 -> 2 Zeilen
        assertThat(result.rowCount()).isEqualTo(2);
    }

    @Test
    void measureInAddColumnsRowContext() {
        DaxEngineResult result = run("""
                EVALUATE ADDCOLUMNS('PRODUCT', "T", [Total Amount])
                ORDER BY 'PRODUCT'[NAME]""");
        assertThat(result.rows()).hasSize(3);
        // Gadget 30, Gizmo 5, Widget 30
        assertThat((BigDecimal) result.rows().get(0).get(3)).isEqualByComparingTo("30");
        assertThat((BigDecimal) result.rows().get(1).get(3)).isEqualByComparingTo("5");
        assertThat((BigDecimal) result.rows().get(2).get(3)).isEqualByComparingTo("30");
    }

    @Test
    void measureWithCalculateFilterInRowContext() {
        DaxEngineResult result = run("""
                DEFINE MEASURE FACT[Big] = CALCULATE(SUM(FACT[AMOUNT]), FACT[AMOUNT] >= 20)
                EVALUATE ADDCOLUMNS('PRODUCT', "B", [Big])
                ORDER BY 'PRODUCT'[NAME]""");
        // Gadget: 30, Gizmo: BLANK, Widget: 20
        assertThat((BigDecimal) result.rows().get(0).get(3)).isEqualByComparingTo("30");
        assertThat(result.rows().get(1).get(3)).isNull();
        assertThat((BigDecimal) result.rows().get(2).get(3)).isEqualByComparingTo("20");
    }

    // ------------------------------------------------------------------
    // Zeitintelligenz
    // ------------------------------------------------------------------

    @Test
    void totalYtd() {
        DaxEngineResult result = run("""
                EVALUATE SUMMARIZECOLUMNS('DATES'[D], "YTD", TOTALYTD(SUM('FACT'[AMOUNT]), 'DATES'[D]))
                ORDER BY 'DATES'[D]""");
        assertThat(result.rows()).hasSize(5);
        assertThat((BigDecimal) result.rows().get(0).get(1)).isEqualByComparingTo("10"); // 2025-01
        assertThat((BigDecimal) result.rows().get(1).get(1)).isEqualByComparingTo("30"); // 2025-02
        assertThat((BigDecimal) result.rows().get(2).get(1)).isEqualByComparingTo("60"); // 2025-03
        assertThat(result.rows().get(3).get(1)).isNull(); // 2026-01: nur NULL-Betrag
        assertThat((BigDecimal) result.rows().get(4).get(1)).isEqualByComparingTo("5"); // 2026-02
    }

    @Test
    void samePeriodLastYear() {
        DaxEngineResult result = run("""
                EVALUATE SUMMARIZECOLUMNS('DATES'[D], "P",
                    CALCULATE(SUM('FACT'[AMOUNT]), SAMEPERIODLASTYEAR('DATES'[D])))
                ORDER BY 'DATES'[D]""");
        assertThat(result.rows()).hasSize(5);
        assertThat(result.rows().get(0).get(1)).isNull(); // 2025-01: kein Vorjahr
        assertThat((BigDecimal) result.rows().get(3).get(1)).isEqualByComparingTo("10"); // 2026-01 -> 2025-01
        assertThat((BigDecimal) result.rows().get(4).get(1)).isEqualByComparingTo("20"); // 2026-02 -> 2025-02
    }

    // ------------------------------------------------------------------
    // MANY_TO_MANY
    // ------------------------------------------------------------------

    @Test
    void manyToManyRelationshipIsNotJoinable() {
        Relationship toCustomer = fixture.tabularModel().getRelationships().stream()
                .filter(r -> "FactCustomer".equals(r.getName()))
                .findFirst().orElseThrow();
        boolean wasActive = toCustomer.isActive();
        Cardinality wasCardinality = toCustomer.getCardinality();
        try {
            toCustomer.setActive(true);
            toCustomer.setCardinality(Cardinality.MANY_TO_MANY);
            assertThatThrownBy(() -> run("EVALUATE ADDCOLUMNS('FACT', \"City\", RELATED('CUSTOMER'[CITY]))"))
                    .isInstanceOf(DaxEngineException.class)
                    .extracting(e -> ((DaxEngineException) e).code())
                    .isEqualTo(DaxEngineErrorCodes.RELATIONSHIP);
        } finally {
            toCustomer.setActive(wasActive);
            toCustomer.setCardinality(wasCardinality);
        }
    }

    // ------------------------------------------------------------------
    // CWM-Constraints zuerst
    // ------------------------------------------------------------------

    @Test
    void cwmForeignKeysCarryRelationshipsWithoutTabularEntries() throws Exception {
        // Frische Fixture ohne Tabular-Beziehungen: die in CWM definierten
        // FK-Constraints muessen die Joins tragen.
        try (EngineTestFixture bare = EngineTestFixture.create()) {
            bare.tabularModel().getRelationships().clear();
            DaxEngineResult result = engine.executeQuery("""
                    EVALUATE SUMMARIZECOLUMNS('PRODUCT'[CATEGORY], "T", SUM('FACT'[AMOUNT]))
                    ORDER BY 'PRODUCT'[CATEGORY]""", bare);
            assertThat(result.rows()).hasSize(2);
            assertThat((BigDecimal) result.rows().get(0).get(1)).isEqualByComparingTo("60");
        }
    }

    @Test
    void tabularRelationshipOverridesCwmForeignKey() {
        // FACT->CUSTOMER hat einen CWM-FK (waere aktiv), aber das Tabular-
        // Modell setzt die Beziehung inaktiv — Tabular gewinnt.
        assertThatThrownBy(
                () -> run("EVALUATE ADDCOLUMNS('FACT', \"City\", RELATED('CUSTOMER'[CITY]))"))
                .isInstanceOf(DaxEngineException.class)
                .extracting(e -> ((DaxEngineException) e).code())
                .isEqualTo(DaxEngineErrorCodes.RELATIONSHIP);
    }

    // ------------------------------------------------------------------
    // Capabilities
    // ------------------------------------------------------------------

    @Test
    void fixtureDeclaresTruthfulCapabilities() {
        var capabilities = fixture.tabularModel().getCapabilities();
        assertThat(capabilities.isSummarizeColumns()).isTrue();
        assertThat(capabilities.isVariables()).isTrue();
        assertThat(capabilities.isTopNTies()).isTrue();
        assertThat(capabilities.isTreatAs()).isFalse();
    }
}
