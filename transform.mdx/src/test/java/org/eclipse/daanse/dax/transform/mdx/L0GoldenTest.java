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

import java.util.LinkedHashMap;
import java.util.Map;

import org.eclipse.daanse.dax.transform.api.ColumnSource;
import org.eclipse.daanse.dax.transform.api.DaxTransformException;
import org.eclipse.daanse.dax.transform.api.DaxTransformationResult;
import org.eclipse.daanse.olap.api.element.LevelType;
import org.junit.jupiter.api.Test;

/**
 * Golden tests for the L0 rules R-01 to R-06, expected MDX quoted from
 * docs/planung/dax/04-weg1-dax-zu-mdx.md sections 3.1 to 3.6.
 */
class L0GoldenTest {

    private final SteelWheelsFixture fixture = SteelWheelsFixture.standard();

    // --- R-01 ---------------------------------------------------------------

    @Test
    void r01EvaluateTable() {
        DaxTransformationResult result = fixture.convert("EVALUATE 'Product'");
        assertThat(normalize(result.mdx())).isEqualTo(normalize("""
                SELECT
                  {} ON COLUMNS,
                  Crossjoin(
                    [Product].[Line].[Line].Members,
                    Crossjoin(
                      [Product].[Vendor].[Vendor].Members,
                      [Product].[Product].[Product].Members))
                  PROPERTIES MEMBER_CAPTION ON ROWS
                FROM [SteelWheelsSales]
                """));
        assertThat(result.columnPlans()).hasSize(3);
        assertThat(result.columnPlans().get(0).daxName()).isEqualTo("Product[Line]");
        assertThat(result.columnPlans().get(0).source()).isEqualTo(new ColumnSource.RowMember(0));
    }

    @Test
    void r01FactTableScanRejected() {
        fixture.factTable("Sales");
        assertThatThrownBy(() -> fixture.convert("EVALUATE 'Sales'"))
                .isInstanceOfSatisfying(DaxTransformException.class,
                        e -> assertThat(e.code()).isEqualTo("DAX-UNSUP-FACTTABLE-SCAN"));
    }

    @Test
    void r01DrillHierarchyScanRejected() {
        Map<String, LevelType> levels = new LinkedHashMap<>();
        levels.put("Years", LevelType.TIME_YEARS);
        levels.put("Months", LevelType.TIME_MONTHS);
        fixture.drillTimeDimension("Calendar", levels);
        assertThatThrownBy(() -> fixture.convert("EVALUATE 'Calendar'"))
                .isInstanceOfSatisfying(DaxTransformException.class,
                        e -> assertThat(e.code()).isEqualTo("DAX-UNSUP-MULTIHIERARCHY-SCAN"));
    }

    @Test
    void r01UnboundedScanRejected() {
        fixture.hugeDimension("Customer", "Name");
        assertThatThrownBy(() -> fixture.convert("EVALUATE 'Customer'"))
                .isInstanceOfSatisfying(DaxTransformException.class,
                        e -> assertThat(e.code()).isEqualTo("DAX-UNSUP-UNBOUNDED-SCAN"));
    }

    // --- R-02 ---------------------------------------------------------------

    @Test
    void r02SummarizeColumns() {
        DaxTransformationResult result = fixture.convert("""
                EVALUATE
                SUMMARIZECOLUMNS(
                    'Markets'[Country],
                    'Product'[Line],
                    "Sales",    [Sales],
                    "Quantity", [Quantity]
                )
                """);
        assertThat(normalize(result.mdx())).isEqualTo(normalize("""
                SELECT
                  { [Measures].[Sales], [Measures].[Quantity] } ON COLUMNS,
                  NON EMPTY
                    Crossjoin(
                      [Markets].[Country].[Country].Members,
                      [Product].[Line].[Line].Members)
                    PROPERTIES MEMBER_CAPTION ON ROWS
                FROM [SteelWheelsSales]
                """));
        assertThat(result.columnPlans()).extracting("daxName")
                .containsExactly("Markets[Country]", "Product[Line]", "[Sales]", "[Quantity]");
        assertThat(result.columnPlans().get(2).source()).isEqualTo(new ColumnSource.CellRef(0));
    }

    @Test
    void r02WithoutMeasuresHasNoNonEmpty() {
        DaxTransformationResult result = fixture.convert("EVALUATE SUMMARIZECOLUMNS('Markets'[Country])");
        assertThat(result.mdx()).doesNotContain("NON EMPTY");
    }

    @Test
    void r02IgnoreRejected() {
        assertThatThrownBy(() -> fixture.convert(
                "EVALUATE SUMMARIZECOLUMNS('Markets'[Country], \"Sales\", IGNORE([Sales]))"))
                .isInstanceOfSatisfying(DaxTransformException.class,
                        e -> assertThat(e.code()).isEqualTo("DAX-UNSUP-IGNORE"));
    }

    // --- R-03 ---------------------------------------------------------------

    @Test
    void r03UngroupedFilterBecomesSlicerTuple() {
        DaxTransformationResult result = fixture.convert("""
                EVALUATE SUMMARIZECOLUMNS('Product'[Line], "Sales", [Sales],
                                          FILTER(VALUES('Time'[Years]), 'Time'[Years] = 2005))
                """);
        assertThat(normalize(result.mdx())).isEqualTo(normalize("""
                SELECT { [Measures].[Sales] } ON COLUMNS,
                  NON EMPTY [Product].[Line].[Line].Members
                  PROPERTIES MEMBER_CAPTION ON ROWS
                FROM [SteelWheelsSales]
                WHERE ( [Time].[Years].[2005] )
                """));
    }

    @Test
    void r03GroupedFilterRestrictsAxisSet() {
        DaxTransformationResult result = fixture.convert("""
                EVALUATE SUMMARIZECOLUMNS('Markets'[Territory], "Sales", [Sales],
                                          TREATAS({"EMEA"}, 'Markets'[Territory]))
                """);
        assertThat(normalize(result.mdx()))
                .contains("{ [Markets].[Territory].[EMEA] }")
                .doesNotContain("WHERE");
    }

    @Test
    void r03MultiValueFilterBecomesSlicerSet() {
        DaxTransformationResult result = fixture.convert("""
                EVALUATE SUMMARIZECOLUMNS('Product'[Line], "Sales", [Sales],
                                          'Time'[Years] IN { 2004, 2005 })
                """);
        assertThat(normalize(result.mdx()))
                .contains("WHERE { [Time].[Years].[2004], [Time].[Years].[2005] }");
    }

    @Test
    void r03KeepFiltersWrapperIsStripped() {
        DaxTransformationResult result = fixture.convert("""
                EVALUATE SUMMARIZECOLUMNS('Product'[Line], "Sales", [Sales],
                                          KEEPFILTERS(TREATAS({"EMEA"}, 'Markets'[Territory])))
                """);
        assertThat(normalize(result.mdx())).contains(normalize("WHERE ( [Markets].[Territory].[EMEA] )"));
    }

    @Test
    void r03UnresolvedValueYieldsEmptySetNotError() {
        DaxTransformationResult result = fixture.convert("""
                EVALUATE SUMMARIZECOLUMNS('Markets'[Territory], "Sales", [Sales],
                                          TREATAS({"ATLANTIS"}, 'Markets'[Territory]))
                """);
        assertThat(normalize(result.mdx())).contains("NON EMPTY {}");
    }

    @Test
    void r03StringLiteralAgainstNumericColumnIsTypeError() {
        assertThatThrownBy(() -> fixture.convert("""
                EVALUATE SUMMARIZECOLUMNS('Product'[Line], "Sales", [Sales],
                                          'Time'[Years] = "no year")
                """))
                .isInstanceOfSatisfying(DaxTransformException.class,
                        e -> assertThat(e.code()).isEqualTo("DAX-TYPE-FILTER"));
    }

    @Test
    void r03PredicateFilterBecomesFilterSet() {
        DaxTransformationResult result = fixture.convert("""
                EVALUATE SUMMARIZECOLUMNS('Product'[Line], "Sales", [Sales],
                                          FILTER(VALUES('Time'[Years]), 'Time'[Years] > 2004))
                """);
        assertThat(normalize(result.mdx())).contains(normalize(
                "WHERE Filter([Time].[Years].[Years].Members, [Time].[Years].CurrentMember.MemberValue > 2004)"));
    }

    // --- R-04 ---------------------------------------------------------------

    @Test
    void r04TopnBecomesTopCount() {
        DaxTransformationResult result = fixture.convert(
                "EVALUATE TOPN(10, SUMMARIZECOLUMNS('Markets'[Country], \"Sales\", [Sales]), [Sales], DESC)");
        assertThat(normalize(result.mdx())).isEqualTo(normalize("""
                SELECT { [Measures].[Sales] } ON COLUMNS,
                  TopCount(
                    NonEmpty([Markets].[Country].[Country].Members, { [Measures].[Sales] }),
                    10, [Measures].[Sales])
                  PROPERTIES MEMBER_CAPTION ON ROWS
                FROM [SteelWheelsSales]
                """));
    }

    @Test
    void r04AscendingBecomesBottomCount() {
        DaxTransformationResult result = fixture.convert(
                "EVALUATE TOPN(5, SUMMARIZECOLUMNS('Markets'[Country], \"Sales\", [Sales]), [Sales], ASC)");
        assertThat(result.mdx()).contains("BottomCount(");
    }

    @Test
    void r04NumericSortFlagAlsoWorks() {
        // DAX also accepts 0 (descending, the default) and 1 (ascending)
        assertThat(fixture.convert(
                "EVALUATE TOPN(5, SUMMARIZECOLUMNS('Markets'[Country], \"Sales\", [Sales]), [Sales], 1)").mdx())
                .contains("BottomCount(");
        assertThat(fixture.convert(
                "EVALUATE TOPN(5, SUMMARIZECOLUMNS('Markets'[Country], \"Sales\", [Sales]), [Sales], 0)").mdx())
                .contains("TopCount(");
    }

    // --- R-05 ---------------------------------------------------------------

    @Test
    void r05OrderByNestsInnermostLast() {
        DaxTransformationResult result = fixture.convert("""
                EVALUATE SUMMARIZECOLUMNS('Markets'[Country], "Sales", [Sales])
                ORDER BY [Sales] DESC, 'Markets'[Country] ASC
                """);
        assertThat(normalize(result.mdx())).isEqualTo(normalize("""
                SELECT { [Measures].[Sales] } ON COLUMNS,
                  Order(
                    Order(
                      NonEmpty([Markets].[Country].[Country].Members, { [Measures].[Sales] }),
                      [Markets].[Country].CurrentMember.Member_Caption, BASC),
                    [Measures].[Sales], BDESC)
                  PROPERTIES MEMBER_CAPTION ON ROWS
                FROM [SteelWheelsSales]
                """));
    }

    @Test
    void r05BlankOrderIsAParseError() {
        // BLANKS FIRST/LAST is not DAX; the parser rejects it outright
        assertThatThrownBy(() -> fixture.convert("""
                EVALUATE SUMMARIZECOLUMNS('Markets'[Country], "Sales", [Sales])
                ORDER BY [Sales] DESC BLANKS FIRST
                """))
                .isInstanceOfSatisfying(DaxTransformException.class,
                        e -> assertThat(e.code()).isEqualTo("DAX-UNSUP-STATEMENT"));
    }

    // --- R-06 ---------------------------------------------------------------

    @Test
    void r06StartAtBecomesOrderFilter() {
        // value-based START AT: Filter over the ordered set, "reaches the
        // start value" = >= in sort direction (DESC here, so <=)
        DaxTransformationResult result = fixture.convert("""
                EVALUATE SUMMARIZECOLUMNS('Markets'[Country], "Sales", [Sales])
                ORDER BY [Sales] DESC
                START AT 11
                """);
        String mdx = normalize(result.mdx());
        assertThat(mdx).contains("Filter(Order(");
        assertThat(mdx).contains("< 11 OR");
        assertThat(mdx).contains("= 11");
    }

    @Test
    void r06StartAtIsLexicographicOverLeadingKeys() {
        DaxTransformationResult result = fixture.convert("""
                EVALUATE SUMMARIZECOLUMNS('Markets'[Country], "Sales", [Sales])
                ORDER BY 'Markets'[Country], [Sales] DESC
                START AT "Germany", 100
                """);
        String mdx = normalize(result.mdx());
        assertThat(mdx).contains("Filter(");
        // k1 > v1 OR (k1 = v1 AND (k2 < v2 OR k2 = v2))
        assertThat(mdx).contains("> \"Germany\" OR (");
        assertThat(mdx).contains("= \"Germany\" AND (");
        assertThat(mdx).contains("< 100 OR");
    }

    @Test
    void r06StartAtBindsParameters() {
        DaxTransformationResult result = new DaxToMdxConverterService(
                new org.eclipse.daanse.dax.parser.ccc.CCCDaxParserProvider()).convert("""
                        EVALUATE SUMMARIZECOLUMNS('Markets'[Country], "Sales", [Sales])
                        ORDER BY [Sales] DESC
                        START AT @MinSales
                        """,
                new org.eclipse.daanse.dax.transform.api.DaxConversionContext(fixture.context().binder(),
                        fixture.context().cubeName(), Map.of("MinSales", 11)));
        assertThat(normalize(result.mdx())).contains("< 11 OR");
    }

    @Test
    void r06UnboundParameterIsABindError() {
        assertThatThrownBy(() -> fixture.convert("""
                EVALUATE SUMMARIZECOLUMNS('Markets'[Country], "Sales", [Sales])
                ORDER BY [Sales] DESC
                START AT @Missing
                """))
                .isInstanceOfSatisfying(DaxTransformException.class,
                        e -> assertThat(e.code()).isEqualTo("DAX-BIND-PARAMETER"));
    }

    @Test
    void r06ParameterInScalarExpressionIsInlined() {
        DaxTransformationResult result = new DaxToMdxConverterService(
                new org.eclipse.daanse.dax.parser.ccc.CCCDaxParserProvider()).convert(
                        "DEFINE MEASURE 'Sales'[X] = [Sales] * @Factor "
                                + "EVALUATE SUMMARIZECOLUMNS('Markets'[Country], \"X\", [X])",
                new org.eclipse.daanse.dax.transform.api.DaxConversionContext(fixture.context().binder(),
                        fixture.context().cubeName(), Map.of("Factor", 2)));
        assertThat(normalize(result.mdx())).contains("* 2");
    }

    // --- Multi-EVALUATE-Batch ------------------------------------------------

    @Test
    void multiEvaluateBatchYieldsOneMdxPerEvaluate() {
        var results = new DaxToMdxConverterService(new org.eclipse.daanse.dax.parser.ccc.CCCDaxParserProvider())
                .convertBatch("""
                        DEFINE MEASURE 'Sales'[X] = [Sales] + 1
                        EVALUATE SUMMARIZECOLUMNS('Product'[Line], "X", [X])
                        EVALUATE SUMMARIZECOLUMNS('Markets'[Country], "X", [X])
                        """, fixture.context());
        assertThat(results).hasSize(2);
        assertThat(normalize(results.get(0).mdx())).contains("[Product].[Line]");
        assertThat(normalize(results.get(1).mdx())).contains("[Markets].[Country]");
    }
}
