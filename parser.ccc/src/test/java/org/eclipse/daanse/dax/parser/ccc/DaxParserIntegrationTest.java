/*
 * Copyright (c) 2025 Contributors to the Eclipse Foundation.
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
package org.eclipse.daanse.dax.parser.ccc;

import static org.assertj.core.api.Assertions.assertThat;

import org.eclipse.daanse.dax.model.api.DaxStatement;
import org.eclipse.daanse.dax.model.api.OrderByClause;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.junit.jupiter.api.Test;
import org.osgi.service.component.annotations.RequireServiceComponentRuntime;

/**
 * Complex integration tests for DAX parser.
 * Tests complete real-world queries with multiple features combined.
 */
@RequireServiceComponentRuntime
class DaxParserIntegrationTest {

    @Test
    void testComplexSalesAnalysisQuery() throws DaxParserException {
        String dax = """
            DEFINE
                MEASURE Sales[Total Sales] = SUMX('Sales', [Quantity] * [Price])
                MEASURE Sales[Average Price] = AVERAGE('Sales'[Price])
                VAR MinPrice = 10
                TABLE TopProducts = FILTER(
                    ADDCOLUMNS(
                        'Product',
                        "Total", [Total Sales],
                        "AvgPrice", [Average Price]
                    ),
                    [AvgPrice] >= MinPrice
                )
            EVALUATE TopProducts
            ORDER BY [Total] DESC
            START AT 1
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).hasSize(4);
        assertThat(stmt.evaluateStatements()).hasSize(1);
        assertThat(stmt.evaluateStatements().get(0).orderByClause()).isPresent();
        OrderByClause orderBy = stmt.evaluateStatements().get(0).orderByClause().get();
        assertThat(orderBy.startAtClause()).isPresent();
    }

    @Test
    void testComplexFinancialCalculations() throws DaxParserException {
        String dax = """
            DEFINE
                MEASURE Finance[Revenue] = SUM('Transactions'[Amount])
                MEASURE Finance[COGS] = SUM('Transactions'[Cost])
                MEASURE Finance[Gross Profit] = [Revenue] - [COGS]
                MEASURE Finance[Margin %] = DIVIDE([Gross Profit], [Revenue], 0) * 100
                VAR CurrentYear = YEAR(TODAY())
                VAR PreviousYear = CurrentYear - 1
                TABLE YearlyComparison = SUMMARIZE(
                    FILTER('Transactions', YEAR([Date]) >= PreviousYear),
                    [Year],
                    "Revenue", [Revenue],
                    "Profit", [Gross Profit],
                    "Margin", [Margin %]
                )
            EVALUATE YearlyComparison
            ORDER BY
                [Year] DESC,
                [Revenue] DESC
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).hasSize(7);
        assertThat(stmt.evaluateStatements()).hasSize(1);
    }

    @Test
    void testComplexFilterWithMultipleConditions() throws DaxParserException {
        String dax = """
            DEFINE
                VAR HighValue = 1000
                VAR RecentDate = DATE(2024, 1, 1)
                TABLE FilteredData = FILTER(
                    'Sales',
                    [Amount] > HighValue &&
                    [Date] >= RecentDate &&
                    [Status] = "Active" &&
                    NOT([Region] = "Excluded")
                )
            EVALUATE FilteredData
            ORDER BY [Amount] DESC
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).hasSize(3);
        assertThat(stmt.evaluateStatements()).hasSize(1);
    }

    @Test
    void testTimeIntelligenceQuery() throws DaxParserException {
        String dax = """
            DEFINE
                MEASURE Sales[YTD Sales] = CALCULATE(
                    SUM('Sales'[Amount]),
                    DATESYTD('Calendar'[Date])
                )
                MEASURE Sales[Previous Year Sales] = CALCULATE(
                    SUM('Sales'[Amount]),
                    SAMEPERIODLASTYEAR('Calendar'[Date])
                )
                MEASURE Sales[YoY Growth %] = DIVIDE(
                    [YTD Sales] - [Previous Year Sales],
                    [Previous Year Sales],
                    0
                ) * 100
            EVALUATE
                ADDCOLUMNS(
                    VALUES('Calendar'[Year]),
                    "YTD", [YTD Sales],
                    "PY", [Previous Year Sales],
                    "Growth", [YoY Growth %]
                )
            ORDER BY [Year] DESC
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).hasSize(3);
        assertThat(stmt.evaluateStatements()).hasSize(1);
    }

    @Test
    void testCustomerSegmentation() throws DaxParserException {
        String dax = """
            DEFINE
                MEASURE Customers[Total Purchases] = SUM('Orders'[Amount])
                VAR HighValueThreshold = 5000
                VAR MediumValueThreshold = 1000
                COLUMN Customers[Segment] = SWITCH(
                    TRUE(),
                    [Total Purchases] >= HighValueThreshold, "High Value",
                    [Total Purchases] >= MediumValueThreshold, "Medium Value",
                    "Low Value"
                )
            EVALUATE
                SUMMARIZE(
                    'Customers',
                    [Segment],
                    "Count", COUNTROWS('Customers'),
                    "Revenue", [Total Purchases]
                )
            ORDER BY [Revenue] DESC
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).hasSize(4);
        assertThat(stmt.evaluateStatements()).hasSize(1);
    }

    @Test
    void testComplexAggregationsWithIterators() throws DaxParserException {
        String dax = """
            EVALUATE
                ADDCOLUMNS(
                    VALUES('Product'[Category]),
                    "Total Revenue", SUMX(
                        RELATEDTABLE('Sales'),
                        [Quantity] * [Unit Price] * (1 - [Discount])
                    ),
                    "Avg Order Value", AVERAGEX(
                        RELATEDTABLE('Sales'),
                        [Quantity] * [Unit Price]
                    ),
                    "Product Count", COUNTX(
                        FILTER(
                            RELATEDTABLE('Sales'),
                            [Quantity] > 0
                        ),
                        [Product ID]
                    )
                )
            ORDER BY [Total Revenue] DESC
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).isEmpty();
        assertThat(stmt.evaluateStatements()).hasSize(1);
    }

    @Test
    void testRankingAndTopN() throws DaxParserException {
        String dax = """
            DEFINE
                MEASURE Sales[Total] = SUM('Sales'[Amount])
                TABLE RankedProducts = ADDCOLUMNS(
                    'Product',
                    "Sales Amount", [Total],
                    "Rank", RANKX(
                        ALL('Product'),
                        [Total],
                        ,
                        DESC,
                        DENSE
                    )
                )
                TABLE Top10 = FILTER(RankedProducts, [Rank] <= 10)
            EVALUATE Top10
            ORDER BY [Rank] ASC
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).hasSize(3);
        assertThat(stmt.evaluateStatements()).hasSize(1);
    }

    @Test
    void testComplexCalculatedColumns() throws DaxParserException {
        String dax = """
            DEFINE
                COLUMN Sales[Extended Price] = [Quantity] * [Unit Price]
                COLUMN Sales[Discount Amount] = [Extended Price] * [Discount %]
                COLUMN Sales[Net Amount] = [Extended Price] - [Discount Amount]
                COLUMN Sales[Tax] = [Net Amount] * 0.20
                COLUMN Sales[Total] = [Net Amount] + [Tax]
            EVALUATE
                SELECTCOLUMNS(
                    'Sales',
                    "Order", [Order ID],
                    "Extended", [Extended Price],
                    "Discount", [Discount Amount],
                    "Net", [Net Amount],
                    "Tax", [Tax],
                    "Total", [Total]
                )
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).hasSize(5);
        assertThat(stmt.evaluateStatements()).hasSize(1);
    }

    @Test
    void testComplexMultiTableJoin() throws DaxParserException {
        String dax = """
            EVALUATE
                NATURALINNERJOIN(
                    NATURALINNERJOIN(
                        'Sales',
                        'Product'
                    ),
                    'Customer'
                )
            ORDER BY 'Sales'[Order ID]
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).isEmpty();
        assertThat(stmt.evaluateStatements()).hasSize(1);
    }

    @Test
    void testParenthesesCalculationOrderIntegration() throws DaxParserException {
        String dax = """
            DEFINE
                // Test from DAX documentation
                MEASURE Test[Example1] = 5 + 2 * 3  // Should be 11
                MEASURE Test[Example2] = (5 + 2) * 3  // Should be 21
                MEASURE Test[Example3] = (3 + 0.25) / (3 - 0.25)  // Division with grouped ops
                MEASURE Test[Example4] = -2 ^ 2  // Exponent before sign = -4
                MEASURE Test[Example5] = (-2) ^ 2  // Sign before exponent = 4
                MEASURE Test[Complex] = ((10 + 5) * 2 - (3 + 1)) / ((2 + 3) * (4 - 1))
            EVALUATE {
                [Example1],
                [Example2],
                [Example3],
                [Example4],
                [Example5],
                [Complex]
            }
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).hasSize(6);
        assertThat(stmt.evaluateStatements()).hasSize(1);
    }

    @Test
    void testWithCommentsAndFormatting() throws DaxParserException {
        String dax = """
            // Sales Analysis Report
            /* This query calculates various sales metrics
               for reporting purposes */
            DEFINE
                // Total sales measure
                MEASURE Sales[Total] = SUM('Sales'[Amount])

                /* Variable for filtering threshold */
                VAR MinAmount = 100

                // Filtered sales table
                TABLE Significant = FILTER(
                    'Sales',  // Base table
                    [Amount] >= MinAmount  // Filter condition
                )

            // Return the filtered results
            EVALUATE Significant
            ORDER BY
                [Amount] DESC  // Descending by amount
            START AT 1  // First sort value
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).hasSize(3);
        assertThat(stmt.evaluateStatements()).hasSize(1);
        OrderByClause orderBy = stmt.evaluateStatements().get(0).orderByClause().get();
        assertThat(orderBy.startAtClause()).isPresent();
    }

    @Test
    void testCompleteBusinessIntelligenceQuery() throws DaxParserException {
        String dax = """
            DEFINE
                // ====== Measures ======
                MEASURE Sales[Revenue] = SUMX('Sales', [Quantity] * [Price])
                MEASURE Sales[Cost] = SUMX('Sales', [Quantity] * [Cost Per Unit])
                MEASURE Sales[Profit] = [Revenue] - [Cost]
                MEASURE Sales[Margin %] = DIVIDE([Profit], [Revenue], 0) * 100

                // ====== Variables ======
                VAR TopN = 10
                VAR MinMargin = 20
                VAR CurrentYear = YEAR(TODAY())

                // ====== Calculated Tables ======
                TABLE ProfitableProducts = FILTER(
                    ADDCOLUMNS(
                        'Product',
                        "@Revenue", [Revenue],
                        "@Profit", [Profit],
                        "@Margin", [Margin %],
                        "@Rank", RANKX(ALL('Product'), [Profit], , DESC)
                    ),
                    [@Margin] >= MinMargin && [@Rank] <= TopN
                )

                // ====== Columns ======
                COLUMN ProfitableProducts[Performance] = SWITCH(
                    TRUE(),
                    [Margin %] >= 40, "Excellent",
                    [Margin %] >= 30, "Good",
                    [Margin %] >= 20, "Average",
                    "Below Average"
                )

            // ====== Query ======
            EVALUATE ProfitableProducts
            ORDER BY
                [@Rank] ASC,
                [@Revenue] DESC
            START AT 1
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).hasSize(9);
        assertThat(stmt.evaluateStatements()).hasSize(1);
        assertThat(stmt.evaluateStatements().get(0).orderByClause()).isPresent();
        OrderByClause orderBy = stmt.evaluateStatements().get(0).orderByClause().get();
        assertThat(orderBy.startAtClause()).isPresent();
    }
}
