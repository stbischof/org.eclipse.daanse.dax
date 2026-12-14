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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.eclipse.daanse.dax.model.api.DaxStatement;
import org.eclipse.daanse.dax.model.api.DefineColumnClause;
import org.eclipse.daanse.dax.model.api.DefineMeasureClause;
import org.eclipse.daanse.dax.model.api.DefineTableClause;
import org.eclipse.daanse.dax.model.api.DefineVarClause;
import org.eclipse.daanse.dax.model.api.expression.BinaryExpression;
import org.eclipse.daanse.dax.model.api.expression.FunctionCall;
import org.eclipse.daanse.dax.model.api.expression.Identifier;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.junit.jupiter.api.Test;
import org.osgi.service.component.annotations.RequireServiceComponentRuntime;

/**
 * Tests for parsing DEFINE blocks including MEASURE, TABLE, COLUMN, and VAR clauses.
 * Tests special characters, comments, and complex scenarios.
 */
@RequireServiceComponentRuntime
class DefineStatementParserTest {

    // ========== DEFINE MEASURE TESTS ==========

    @Test
    void testDefineMeasureSimple() throws DaxParserException {
        String dax = "DEFINE MEASURE Sales[Total] = SUM('Sales'[Amount]) EVALUATE Sales";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).hasSize(1);
        assertThat(stmt.evaluateStatements()).hasSize(1);
        assertThat(stmt.defineClauses().get(0)).isInstanceOf(DefineMeasureClause.class);
        DefineMeasureClause measure = (DefineMeasureClause) stmt.defineClauses().get(0);
        assertThat(measure.tableName()).isEqualTo("Sales");
        assertThat(measure.measureName()).isEqualTo("Total");
        assertThat(measure.expression()).isInstanceOf(FunctionCall.class);
    }

    @Test
    void testDefineMeasureWithComplexExpression() throws DaxParserException {
        String dax = "DEFINE MEASURE Sales[Profit] = SUM('Sales'[Revenue]) - SUM('Sales'[Cost]) EVALUATE Sales";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineMeasureClause measure = (DefineMeasureClause) stmt.defineClauses().get(0);
        assertThat(measure.expression()).isInstanceOf(BinaryExpression.class);
    }

    @Test
    void testDefineMeasureWithSpacesInName() throws DaxParserException {
        String dax = "DEFINE MEASURE 'Sales Data'[Total Amount] = 100 EVALUATE 'Sales Data'";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineMeasureClause measure = (DefineMeasureClause) stmt.defineClauses().get(0);
        assertThat(measure.tableName()).isEqualTo("Sales Data");
        assertThat(measure.measureName()).isEqualTo("Total Amount");
    }

    @Test
    void testDefineMeasureWithUnderscoreInName() throws DaxParserException {
        String dax = "DEFINE MEASURE Sales[Total_Revenue_USD] = 1000 EVALUATE Sales";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineMeasureClause measure = (DefineMeasureClause) stmt.defineClauses().get(0);
        assertThat(measure.measureName()).isEqualTo("Total_Revenue_USD");
    }

    // ========== DEFINE TABLE TESTS ==========

    @Test
    void testDefineTableSimple() throws DaxParserException {
        String dax = "DEFINE TABLE FilteredSales = FILTER('Sales', [Amount] > 100) EVALUATE FilteredSales";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses().get(0)).isInstanceOf(DefineTableClause.class);
        DefineTableClause table = (DefineTableClause) stmt.defineClauses().get(0);
        assertThat(table.name()).isEqualTo("FilteredSales");
    }

    @Test
    void testDefineTableWithComplexFilter() throws DaxParserException {
        String dax = """
            DEFINE
                TABLE TopSales = FILTER('Sales', [Amount] > 1000 && [Year] = 2024)
            EVALUATE TopSales
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineTableClause table = (DefineTableClause) stmt.defineClauses().get(0);
        assertThat(table.name()).isEqualTo("TopSales");
        assertThat(table.expression()).isInstanceOf(FunctionCall.class);
    }

    @Test
    void testDefineTableWithSpacesInName() throws DaxParserException {
        String dax = "DEFINE TABLE 'Filtered Sales' = FILTER('Sales', [Amount] > 0) EVALUATE 'Filtered Sales'";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineTableClause table = (DefineTableClause) stmt.defineClauses().get(0);
        assertThat(table.name()).isEqualTo("Filtered Sales");
    }

    // ========== DEFINE COLUMN TESTS ==========

    @Test
    void testDefineColumnSimple() throws DaxParserException {
        String dax = "DEFINE COLUMN Sales[Profit] = [Amount] - [Cost] EVALUATE Sales";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses().get(0)).isInstanceOf(DefineColumnClause.class);
        DefineColumnClause column = (DefineColumnClause) stmt.defineClauses().get(0);
        assertThat(column.tableName()).isEqualTo("Sales");
        assertThat(column.columnName()).isEqualTo("Profit");
    }

    @Test
    void testDefineColumnWithComplexExpression() throws DaxParserException {
        String dax = "DEFINE COLUMN Sales[Margin] = ([Revenue] - [Cost]) / [Revenue] * 100 EVALUATE Sales";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineColumnClause column = (DefineColumnClause) stmt.defineClauses().get(0);
        assertThat(column.expression()).isInstanceOf(BinaryExpression.class);
    }

    @Test
    void testDefineColumnWithSpacesInNames() throws DaxParserException {
        String dax = "DEFINE COLUMN 'Sales Data'[Total Profit] = [Amount] EVALUATE 'Sales Data'";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineColumnClause column = (DefineColumnClause) stmt.defineClauses().get(0);
        assertThat(column.tableName()).isEqualTo("Sales Data");
        assertThat(column.columnName()).isEqualTo("Total Profit");
    }

    // ========== DEFINE VAR TESTS ==========

    @Test
    void testDefineVarSimple() throws DaxParserException {
        String dax = "DEFINE VAR MyVar = 100 EVALUATE {MyVar}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses().get(0)).isInstanceOf(DefineVarClause.class);
        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        assertThat(var.name()).isEqualTo("MyVar");
    }

    @Test
    void testDefineVarWithExpression() throws DaxParserException {
        String dax = "DEFINE VAR Threshold = SUM('Sales'[Amount]) * 0.1 EVALUATE {Threshold}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        assertThat(var.expression()).isInstanceOf(BinaryExpression.class);
    }

    @Test
    void testDefineVarWithUnderscoreInName() throws DaxParserException {
        String dax = "DEFINE VAR My_Threshold_Value = 1000 EVALUATE {My_Threshold_Value}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        assertThat(var.name()).isEqualTo("My_Threshold_Value");
    }

    @Test
    void testDefineVarWithNumbersInName() throws DaxParserException {
        String dax = "DEFINE VAR Var2024 = 100 EVALUATE {Var2024}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        assertThat(var.name()).isEqualTo("Var2024");
    }

    // ========== MULTIPLE DEFINE CLAUSES TESTS ==========

    @Test
    void testMultipleDefineClauses() throws DaxParserException {
        String dax = """
            DEFINE
                MEASURE Sales[Total] = SUM('Sales'[Amount])
                VAR Threshold = 1000
                TABLE FilteredSales = FILTER('Sales', [Total] > Threshold)
            EVALUATE FilteredSales
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).hasSize(3);
        assertThat(stmt.defineClauses().get(0)).isInstanceOf(DefineMeasureClause.class);
        assertThat(stmt.defineClauses().get(1)).isInstanceOf(DefineVarClause.class);
        assertThat(stmt.defineClauses().get(2)).isInstanceOf(DefineTableClause.class);
    }

    @Test
    void testMultipleMeasures() throws DaxParserException {
        String dax = """
            DEFINE
                MEASURE Sales[Total] = SUM('Sales'[Amount])
                MEASURE Sales[Average] = AVERAGE('Sales'[Amount])
                MEASURE Sales[Count] = COUNT('Sales'[ID])
            EVALUATE Sales
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).hasSize(3);
        assertThat(stmt.defineClauses()).allMatch(c -> c instanceof DefineMeasureClause);
    }

    @Test
    void testMultipleVariables() throws DaxParserException {
        String dax = """
            DEFINE
                VAR MinValue = 100
                VAR MaxValue = 1000
                VAR MidValue = (MinValue + MaxValue) / 2
            EVALUATE {MidValue}
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).hasSize(3);
        assertThat(stmt.defineClauses()).allMatch(c -> c instanceof DefineVarClause);
    }

    // ========== MULTIPLE EVALUATE TESTS ==========

    @Test
    void testDefineWithMultipleEvaluateStatements() throws DaxParserException {
        String dax = """
            DEFINE
                MEASURE Sales[Total] = SUM('Sales'[Amount])
                VAR Threshold = 1000
            EVALUATE 'Product'
            ORDER BY [Total] DESC
            EVALUATE 'Markets'
            ORDER BY [Total] ASC
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        // Clause order of the DEFINE block is preserved
        assertThat(stmt.defineClauses()).hasSize(2);
        assertThat(stmt.defineClauses().get(0)).isInstanceOf(DefineMeasureClause.class);
        assertThat(stmt.defineClauses().get(1)).isInstanceOf(DefineVarClause.class);

        // Each EVALUATE keeps its own ORDER BY clause
        assertThat(stmt.evaluateStatements()).hasSize(2);
        Identifier firstTable = (Identifier) stmt.evaluateStatements().get(0).tableExpression();
        assertThat(firstTable.parts()).containsExactly("Product");
        assertThat(stmt.evaluateStatements().get(0).orderByClause()).isPresent();
        Identifier secondTable = (Identifier) stmt.evaluateStatements().get(1).tableExpression();
        assertThat(secondTable.parts()).containsExactly("Markets");
        assertThat(stmt.evaluateStatements().get(1).orderByClause()).isPresent();
    }

    @Test
    void testDefineAfterEvaluateIsRejected() {
        // The DEFINE block must precede the first EVALUATE
        String dax = "EVALUATE 'T' DEFINE MEASURE Sales[X] = 1 EVALUATE 'T'";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    // ========== COMMENTS TESTS ==========

    @Test
    void testDefineWithSingleLineComment() throws DaxParserException {
        String dax = """
            DEFINE
                // This is a measure for total sales
                MEASURE Sales[Total] = SUM('Sales'[Amount])
            EVALUATE Sales
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).hasSize(1);
    }

    @Test
    void testDefineWithMultiLineComment() throws DaxParserException {
        String dax = """
            DEFINE
                /* This measure calculates
                   the total sales amount
                   for the current context */
                MEASURE Sales[Total] = SUM('Sales'[Amount])
            EVALUATE Sales
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).hasSize(1);
    }

    @Test
    void testDefineWithInlineComment() throws DaxParserException {
        String dax = """
            DEFINE
                MEASURE Sales[Total] = /* sum of amounts */ SUM('Sales'[Amount])
            EVALUATE Sales
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).hasSize(1);
    }

    @Test
    void testDefineWithCommentsOnEachClause() throws DaxParserException {
        String dax = """
            DEFINE
                // Measure for total
                MEASURE Sales[Total] = SUM('Sales'[Amount])
                // Variable for threshold
                VAR Threshold = 1000
                /* Table with filtered data */
                TABLE Filtered = FILTER('Sales', [Total] > Threshold)
            EVALUATE Filtered
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).hasSize(3);
    }

    // ========== CASE INSENSITIVITY TESTS ==========

    @Test
    void testDefineKeywordsLowerCase() throws DaxParserException {
        String dax = "define measure Sales[Total] = 100 evaluate Sales";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).hasSize(1);
        assertThat(stmt.evaluateStatements()).hasSize(1);
    }

    @Test
    void testDefineKeywordsMixedCase() throws DaxParserException {
        String dax = "DeFiNe MeAsUrE Sales[Total] = 100 EvAlUaTe Sales";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).hasSize(1);
        assertThat(stmt.evaluateStatements()).hasSize(1);
    }

    @Test
    void testAllDefineClauseTypesMixedCase() throws DaxParserException {
        String dax = """
            dEfInE
                mEaSuRe Sales[Total] = 100
                vAr MyVar = 200
                tAbLe MyTable = 'Sales'
                cOlUmN Sales[Calc] = [Total]
            eVaLuAtE MyTable
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).hasSize(4);
    }

    // ========== SPECIAL CHARACTERS IN NAMES TESTS ==========

    @Test
    void testMeasureNameWithNumbers() throws DaxParserException {
        String dax = "DEFINE MEASURE Sales[Total2024] = 100 EVALUATE Sales";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineMeasureClause measure = (DefineMeasureClause) stmt.defineClauses().get(0);
        assertThat(measure.measureName()).contains("Total2024");
    }

    @Test
    void testTableNameWithHyphen() throws DaxParserException {
        String dax = "DEFINE TABLE 'Sales-2024' = 'Sales' EVALUATE 'Sales-2024'";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineTableClause table = (DefineTableClause) stmt.defineClauses().get(0);
        assertThat(table.name()).isEqualTo("Sales-2024");
    }

    @Test
    void testColumnNameWithDot() throws DaxParserException {
        String dax = "DEFINE COLUMN Sales[Amount.USD] = [Amount] EVALUATE Sales";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineColumnClause column = (DefineColumnClause) stmt.defineClauses().get(0);
        assertThat(column.columnName()).isEqualTo("Amount.USD");
    }

    @Test
    void testVarNameWithMixedCase() throws DaxParserException {
        String dax = "DEFINE VAR MyVariableName = 100 EVALUATE {MyVariableName}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        assertThat(var.name()).isEqualTo("MyVariableName");
    }

    // ========== ERROR HANDLING TESTS ==========

    @Test
    void testDefineWithoutClauses() {
        String dax = "DEFINE EVALUATE Sales";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    @Test
    void testDefineWithoutEvaluate() {
        String dax = "DEFINE MEASURE Sales[Total] = 100";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    @Test
    void testDefineMeasureWithInvalidName() {
        String dax = "DEFINE MEASURE = 100 EVALUATE Sales";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    @Test
    void testDefineMeasureWithBareBracketedNameIsRejected() {
        // DEFINE MEASURE requires the two-part form Table[Name]
        String dax = "DEFINE MEASURE [X] = 1 EVALUATE Sales";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    @Test
    void testDefineMeasureWithBareNameIsRejected() {
        // DEFINE MEASURE requires the two-part form Table[Name]
        String dax = "DEFINE MEASURE X = 1 EVALUATE Sales";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    @Test
    void testDefineColumnWithBareNameIsRejected() {
        // DEFINE COLUMN requires the two-part form Table[Name]
        String dax = "DEFINE COLUMN [Profit] = 1 EVALUATE Sales";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }
}
