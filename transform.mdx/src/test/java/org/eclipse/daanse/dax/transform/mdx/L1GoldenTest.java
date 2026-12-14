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
package org.eclipse.daanse.dax.transform.mdx;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.eclipse.daanse.dax.transform.mdx.SteelWheelsFixture.normalize;

import org.eclipse.daanse.dax.transform.api.DaxTransformException;
import org.eclipse.daanse.dax.transform.api.DaxTransformationResult;
import org.junit.jupiter.api.Test;

/**
 * Golden tests for the L1 rules R-07 to R-12, expected MDX quoted from
 * docs/planung/dax/04-weg1-dax-zu-mdx.md sections 3.7 to 3.12.
 */
class L1GoldenTest {

    private final SteelWheelsFixture fixture = SteelWheelsFixture.standard();

    // --- R-07 ---------------------------------------------------------------

    @Test
    void r07DefineMeasureBecomesWithMember() {
        DaxTransformationResult result = fixture.convert("""
                DEFINE
                  MEASURE 'Sales'[Avg Price] = DIVIDE([Sales], [Quantity])
                EVALUATE
                  SUMMARIZECOLUMNS('Product'[Line], "AvgPrice", [Avg Price])
                """);
        assertThat(normalize(result.mdx())).isEqualTo(normalize("""
                WITH MEMBER [Measures].[Avg Price] AS
                    IIF([Measures].[Quantity] = 0 OR ISEMPTY([Measures].[Quantity]),
                        NULL,
                        [Measures].[Sales] / [Measures].[Quantity]),
                    SOLVE_ORDER = 10
                SELECT { [Measures].[Avg Price] } ON COLUMNS,
                  NON EMPTY [Product].[Line].[Line].Members
                  PROPERTIES MEMBER_CAPTION ON ROWS
                FROM [SteelWheelsSales]
                """));
    }

    @Test
    void r07SolveOrdersAreStaggered() {
        DaxTransformationResult result = fixture.convert("""
                DEFINE
                  MEASURE 'Sales'[A] = [Sales] + 1
                  MEASURE 'Sales'[B] = [A] * 2
                EVALUATE
                  SUMMARIZECOLUMNS('Product'[Line], "B", [B])
                """);
        assertThat(result.mdx()).contains("SOLVE_ORDER = 10").contains("SOLVE_ORDER = 20");
        assertThat(normalize(result.mdx())).contains("[Measures].[A] * 2");
    }

    @Test
    void r07OperatorMap() {
        DaxTransformationResult result = fixture.convert("""
                DEFINE
                  MEASURE 'Sales'[Flag] = IF([Sales] > 100 && [Quantity] <> 0, 1, 0)
                EVALUATE
                  SUMMARIZECOLUMNS('Product'[Line], "Flag", [Flag])
                """);
        assertThat(normalize(result.mdx())).contains(normalize(
                "IIF(([Measures].[Sales] > 100) AND ([Measures].[Quantity] <> 0), 1, 0)"));
    }

    @Test
    void r07PowerOperatorBecomesPowerFunction() {
        // MDX has no power operator; the engine registers a Power function
        DaxTransformationResult result = fixture.convert("""
                DEFINE
                  MEASURE 'Sales'[Squared] = [Sales] ^ 2
                EVALUATE
                  SUMMARIZECOLUMNS('Product'[Line], "Squared", [Squared])
                """);
        assertThat(normalize(result.mdx())).contains(normalize("Power([Measures].[Sales], 2)"));
    }

    @Test
    void r07ConcatenationBecomesMdxConcatOperator() {
        DaxTransformationResult result = fixture.convert("""
                DEFINE
                  MEASURE 'Sales'[Label] = 'Product'[Line] & "-X"
                EVALUATE
                  SUMMARIZECOLUMNS('Product'[Line], "Label", [Label])
                """);
        assertThat(normalize(result.mdx())).contains(normalize(
                "[Product].[Line].CurrentMember.Member_Caption || \"-X\""));
    }

    @Test
    void r07UntranslatableFunctionFaultsWholeQuery() {
        assertThatThrownBy(() -> fixture.convert("""
                DEFINE
                  MEASURE 'Sales'[R] = RANKX(ALL('Product'[Line]), [Sales])
                EVALUATE
                  SUMMARIZECOLUMNS('Product'[Line], "R", [R])
                """))
                .isInstanceOfSatisfying(DaxTransformException.class,
                        e -> assertThat(e.code()).isEqualTo("DAX-UNSUP-RANKX"));
    }

    // --- R-08 ---------------------------------------------------------------

    @Test
    void r08ScalarVarIsInlined() {
        DaxTransformationResult result = fixture.convert("""
                DEFINE
                  VAR __threshold = 100
                  MEASURE 'Sales'[Big] = IF([Sales] > __threshold, [Sales], BLANK())
                EVALUATE
                  SUMMARIZECOLUMNS('Product'[Line], "Big", [Big])
                """);
        assertThat(normalize(result.mdx())).contains(normalize("IIF([Measures].[Sales] > 100"));
    }

    @Test
    void r08VarInsideCalculateRejected() {
        assertThatThrownBy(() -> fixture.convert("""
                DEFINE
                  VAR v = 2005
                  MEASURE 'Sales'[X] = CALCULATE([Sales] + v, 'Time'[Years] = 2005)
                EVALUATE
                  SUMMARIZECOLUMNS('Product'[Line], "X", [X])
                """))
                .isInstanceOfSatisfying(DaxTransformException.class,
                        e -> assertThat(e.code()).isEqualTo("DAX-UNSUP-VAR-IN-CALCULATE"));
    }

    // --- R-09 / R-16 ---------------------------------------------------------

    @Test
    void r09CalculateSingleValueFilterBecomesTupleOverlay() {
        DaxTransformationResult result = fixture.convert("""
                DEFINE MEASURE 'Sales'[Sales EMEA] =
                    CALCULATE([Sales], 'Markets'[Territory] = "EMEA")
                EVALUATE SUMMARIZECOLUMNS('Product'[Line], "EMEA", [Sales EMEA])
                """);
        assertThat(normalize(result.mdx())).contains(normalize(
                "MEMBER [Measures].[Sales EMEA] AS ([Measures].[Sales], [Markets].[Territory].[EMEA])"));
    }

    @Test
    void r09CalculateInListBecomesAggregate() {
        DaxTransformationResult result = fixture.convert("""
                DEFINE MEASURE 'Sales'[X] =
                    CALCULATE([Sales], 'Time'[Years] IN { 2004, 2005 })
                EVALUATE SUMMARIZECOLUMNS('Product'[Line], "X", [X])
                """);
        assertThat(normalize(result.mdx())).contains(normalize(
                "Aggregate({ [Time].[Years].[2004], [Time].[Years].[2005] }, [Measures].[Sales])"));
    }

    @Test
    void r09KeepFiltersInCalculateRejected() {
        assertThatThrownBy(() -> fixture.convert("""
                DEFINE MEASURE 'Sales'[X] =
                    CALCULATE([Sales], KEEPFILTERS('Markets'[Territory] = "EMEA"))
                EVALUATE SUMMARIZECOLUMNS('Product'[Line], "X", [X])
                """))
                .isInstanceOfSatisfying(DaxTransformException.class,
                        e -> assertThat(e.code()).isEqualTo("DAX-UNSUP-KEEPFILTERS"));
    }

    @Test
    void r16AllTableOverlaysEveryHierarchy() {
        DaxTransformationResult result = fixture.convert("""
                DEFINE MEASURE 'Sales'[All Sales] = CALCULATE([Sales], ALL('Markets'))
                EVALUATE SUMMARIZECOLUMNS('Markets'[Territory], "All", [All Sales])
                """);
        assertThat(normalize(result.mdx())).contains(normalize(
                "([Measures].[Sales], [Markets].[Territory].[All], [Markets].[Country].[All])"));
    }

    @Test
    void r16AllExceptSkipsTheNamedColumn() {
        DaxTransformationResult result = fixture.convert("""
                DEFINE MEASURE 'Sales'[X] = CALCULATE([Sales], ALLEXCEPT('Markets', 'Markets'[Country]))
                EVALUATE SUMMARIZECOLUMNS('Markets'[Country], "X", [X])
                """);
        assertThat(normalize(result.mdx()))
                .contains(normalize("([Measures].[Sales], [Markets].[Territory].[All])"))
                .doesNotContain("[Markets].[Country].[All]");
    }

    // --- R-10 ---------------------------------------------------------------

    @Test
    void r10FilterBecomesFilterSet() {
        DaxTransformationResult result = fixture.convert(
                "EVALUATE FILTER(VALUES('Markets'[Country]), [Sales] > 100000)");
        assertThat(normalize(result.mdx())).isEqualTo(normalize("""
                SELECT {} ON COLUMNS,
                  Filter([Markets].[Country].[Country].Members,
                         [Measures].[Sales] > 100000)
                  PROPERTIES MEMBER_CAPTION ON ROWS
                FROM [SteelWheelsSales]
                """));
    }

    @Test
    void r10CaptionPredicate() {
        DaxTransformationResult result = fixture.convert(
                "EVALUATE FILTER(VALUES('Markets'[Country]), 'Markets'[Country] <> \"USA\")");
        assertThat(normalize(result.mdx())).contains(normalize(
                "Filter([Markets].[Country].[Country].Members, [Markets].[Country].CurrentMember.Member_Caption <> \"USA\")"));
    }

    @Test
    void r10FactTableIterationRejected() {
        fixture.factTable("SalesFacts");
        assertThatThrownBy(() -> fixture.convert("EVALUATE FILTER('SalesFacts', [Sales] > 1)"))
                .isInstanceOfSatisfying(DaxTransformException.class,
                        e -> assertThat(e.code()).isEqualTo("DAX-UNSUP-ROWITERATION"));
    }

    // --- R-11 ---------------------------------------------------------------

    @Test
    void r11AddColumnsHasNoNonEmpty() {
        DaxTransformationResult result = fixture.convert(
                "EVALUATE ADDCOLUMNS(VALUES('Product'[Line]), \"Sales\", [Sales])");
        assertThat(normalize(result.mdx())).isEqualTo(normalize("""
                SELECT { [Measures].[Sales] } ON COLUMNS,
                  [Product].[Line].[Line].Members
                  PROPERTIES MEMBER_CAPTION ON ROWS
                FROM [SteelWheelsSales]
                """));
    }

    @Test
    void r11ContextTransitionRejected() {
        assertThatThrownBy(() -> fixture.convert(
                "EVALUATE ADDCOLUMNS(VALUES('Product'[Line]), \"X\", CALCULATE([Sales]))"))
                .isInstanceOfSatisfying(DaxTransformException.class,
                        e -> assertThat(e.code()).isEqualTo("DAX-UNSUP-CONTEXTTRANSITION"));
    }

    // --- R-12 / R-15 ----------------------------------------------------------

    @Test
    void r12DistinctBecomesLevelMembers() {
        DaxTransformationResult result = fixture.convert("EVALUATE DISTINCT('Markets'[Country])");
        assertThat(normalize(result.mdx()))
                .contains("[Markets].[Country].[Country].Members");
    }

    @Test
    void r12ValuesInsideMeasureBecomesExisting() {
        DaxTransformationResult result = fixture.convert("""
                DEFINE MEASURE 'Sales'[Countries] = COUNTROWS(VALUES('Markets'[Country]))
                EVALUATE SUMMARIZECOLUMNS('Markets'[Territory], "C", [Countries])
                """);
        assertThat(normalize(result.mdx())).contains(normalize(
                "Count(Existing [Markets].[Country].[Country].Members)"));
    }

    @Test
    void r15AverageXOverSummarize() {
        DaxTransformationResult result = fixture.convert("""
                DEFINE MEASURE 'Sales'[AvgCountrySales] =
                    AVERAGEX(SUMMARIZE('Sales', 'Markets'[Country]), [Sales])
                EVALUATE SUMMARIZECOLUMNS('Markets'[Territory], "A", [AvgCountrySales])
                """);
        assertThat(normalize(result.mdx())).contains(normalize(
                "Avg(Existing [Markets].[Country].[Country].Members, [Measures].[Sales])"));
    }

    @Test
    void r15FreeIteratorRejected() {
        assertThatThrownBy(() -> fixture.convert("""
                DEFINE MEASURE 'Sales'[X] = SUMX('Product', [Sales])
                EVALUATE SUMMARIZECOLUMNS('Product'[Line], "X", [X])
                """))
                .isInstanceOfSatisfying(DaxTransformException.class,
                        e -> assertThat(e.code()).isEqualTo("DAX-UNSUP-ITERATOR"));
    }
}
