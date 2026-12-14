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

import java.math.BigDecimal;

import org.eclipse.daanse.dax.model.api.DaxStatement;
import org.eclipse.daanse.dax.model.api.DefineColumnClause;
import org.eclipse.daanse.dax.model.api.DefineMeasureClause;
import org.eclipse.daanse.dax.model.api.DefineTableClause;
import org.eclipse.daanse.dax.model.api.DefineVarClause;
import org.eclipse.daanse.dax.model.api.EvaluateStatement;
import org.eclipse.daanse.dax.model.api.OrderByItem;
import org.eclipse.daanse.dax.model.api.expression.BinaryExpression;
import org.eclipse.daanse.dax.model.api.expression.BooleanLiteral;
import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.model.api.expression.DateTimeLiteral;
import org.eclipse.daanse.dax.model.api.expression.FunctionCall;
import org.eclipse.daanse.dax.model.api.expression.Identifier;
import org.eclipse.daanse.dax.model.api.expression.NumericLiteral;
import org.eclipse.daanse.dax.model.api.expression.ParameterReference;
import org.eclipse.daanse.dax.model.api.expression.RowConstructor;
import org.eclipse.daanse.dax.model.api.expression.StringLiteral;
import org.eclipse.daanse.dax.model.api.expression.TableConstructor;
import org.eclipse.daanse.dax.model.api.expression.UnaryExpression;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.junit.jupiter.api.Test;
import org.osgi.service.component.annotations.RequireServiceComponentRuntime;

/**
 * Comprehensive test suite for DAX parser covering all statement types,
 * expressions, clauses, and literals.
 */
@RequireServiceComponentRuntime
class DaxParserTest {

    /**
     * Helper method to extract the first expression from a TableConstructor in an EVALUATE statement.
     * Used for tests like "EVALUATE {literal}" where the parser creates a TableConstructor with one row.
     */
    private DaxExpression getFirstExpression(EvaluateStatement evalStmt) {
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression();
        assertThat(tc.rows()).hasSize(1);
        RowConstructor row = tc.rows().get(0);
        assertThat(row.columns()).hasSize(1);
        return row.columns().get(0);
    }

    // ========== EVALUATE STATEMENT TESTS ==========

    @Test
    void testSimpleEvaluateWithTableReference() throws DaxParserException {
        String dax = "EVALUATE 'Sales'";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).isEmpty();
        assertThat(stmt.evaluateStatements()).hasSize(1);
        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        assertThat(evalStmt.tableExpression()).isInstanceOf(Identifier.class);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts()).containsExactly("Sales");
    }

    @Test
    void testEvaluateWithColumnReference() throws DaxParserException {
        String dax = "EVALUATE 'Sales'[Amount]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.evaluateStatements()).hasSize(1);
        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts()).containsExactly("Sales", "Amount");
    }

    @Test
    void testEvaluateWithBracketedColumn() throws DaxParserException {
        String dax = "EVALUATE [Amount]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.evaluateStatements()).hasSize(1);
        Identifier id = (Identifier) stmt.evaluateStatements().get(0).tableExpression();
        assertThat(id.parts()).containsExactly("Amount");
    }

    @Test
    void testEvaluateWithFunction() throws DaxParserException {
        String dax = "EVALUATE SUM('Sales'[Amount])";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.evaluateStatements()).hasSize(1);
        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        assertThat(evalStmt.tableExpression()).isInstanceOf(FunctionCall.class);
        FunctionCall fc = (FunctionCall) evalStmt.tableExpression();
        assertThat(fc.functionName()).isEqualToIgnoringCase("SUM");
        assertThat(fc.arguments()).hasSize(1);
    }

    // ========== MULTI-EVALUATE QUERY TESTS ==========

    @Test
    void testMultipleEvaluateWithoutDefine() throws DaxParserException {
        String dax = "EVALUATE 'Product' EVALUATE 'Markets'";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).isEmpty();
        assertThat(stmt.evaluateStatements()).hasSize(2);
        Identifier first = (Identifier) stmt.evaluateStatements().get(0).tableExpression();
        assertThat(first.parts()).containsExactly("Product");
        Identifier second = (Identifier) stmt.evaluateStatements().get(1).tableExpression();
        assertThat(second.parts()).containsExactly("Markets");
    }

    // ========== ORDER BY CLAUSE TESTS ==========

    @Test
    void testEvaluateWithOrderBy() throws DaxParserException {
        String dax = "EVALUATE 'Sales' ORDER BY [Amount]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.evaluateStatements()).hasSize(1);
        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        assertThat(evalStmt.orderByClause()).isPresent();
        org.eclipse.daanse.dax.model.api.OrderByClause orderBy = evalStmt.orderByClause().get();
        assertThat(orderBy.orderByItems()).hasSize(1);
    }

    @Test
    void testOrderByWithAscending() throws DaxParserException {
        String dax = "EVALUATE 'Sales' ORDER BY [Amount] ASC";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        org.eclipse.daanse.dax.model.api.OrderByClause orderBy = evalStmt.orderByClause().get();
        OrderByItem item = orderBy.orderByItems().get(0);
        assertThat(item.sortDirection()).isPresent();
        assertThat(item.sortDirection().get()).isEqualTo(OrderByItem.SortDirection.ASC);
    }

    @Test
    void testOrderByWithDescending() throws DaxParserException {
        String dax = "EVALUATE 'Sales' ORDER BY [Amount] DESC";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        org.eclipse.daanse.dax.model.api.OrderByClause orderBy = evalStmt.orderByClause().get();
        OrderByItem item = orderBy.orderByItems().get(0);
        assertThat(item.sortDirection()).isPresent();
        assertThat(item.sortDirection().get()).isEqualTo(OrderByItem.SortDirection.DESC);
    }

    @Test
    void testOrderByWithBlanksFirstIsRejected() {
        // BLANKS FIRST is not part of the DAX ORDER BY grammar
        String dax = "EVALUATE 'Sales' ORDER BY [Amount] BLANKS FIRST";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    @Test
    void testOrderByWithBlanksLastIsRejected() {
        // BLANKS LAST is not part of the DAX ORDER BY grammar
        String dax = "EVALUATE 'Sales' ORDER BY [Amount] BLANKS LAST";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    @Test
    void testOrderByMultipleColumns() throws DaxParserException {
        String dax = "EVALUATE 'Sales' ORDER BY [Year] DESC, [Amount] ASC";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        org.eclipse.daanse.dax.model.api.OrderByClause orderBy = evalStmt.orderByClause().get();
        assertThat(orderBy.orderByItems()).hasSize(2);
        assertThat(orderBy.orderByItems().get(0).sortDirection().get()).isEqualTo(OrderByItem.SortDirection.DESC);
        assertThat(orderBy.orderByItems().get(1).sortDirection().get()).isEqualTo(OrderByItem.SortDirection.ASC);
    }

    // ========== START AT CLAUSE TESTS ==========

    @Test
    void testStartAtWithSingleValue() throws DaxParserException {
        String dax = "EVALUATE 'Sales' ORDER BY 'T'[Amount] START AT 100";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        org.eclipse.daanse.dax.model.api.OrderByClause orderBy = evalStmt.orderByClause().get();
        assertThat(orderBy.startAtClause()).isPresent();
        org.eclipse.daanse.dax.model.api.StartAtClause startAt = orderBy.startAtClause().get();
        assertThat(startAt.values()).hasSize(1);
        assertThat(startAt.values().get(0)).isInstanceOf(NumericLiteral.class);
        NumericLiteral value = (NumericLiteral) startAt.values().get(0);
        assertThat(value.value()).isEqualByComparingTo(new BigDecimal("100"));
    }

    @Test
    void testStartAtWithValueList() throws DaxParserException {
        String dax = "EVALUATE 'Sales' ORDER BY 'Sales'[Year] DESC, 'Sales'[Region] START AT 2024, \"West\"";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        org.eclipse.daanse.dax.model.api.OrderByClause orderBy = evalStmt.orderByClause().get();
        assertThat(orderBy.orderByItems()).hasSize(2);
        assertThat(orderBy.startAtClause()).isPresent();
        org.eclipse.daanse.dax.model.api.StartAtClause startAt = orderBy.startAtClause().get();
        assertThat(startAt.values()).hasSize(2);
        assertThat(startAt.values().get(0)).isInstanceOf(NumericLiteral.class);
        NumericLiteral year = (NumericLiteral) startAt.values().get(0);
        assertThat(year.value()).isEqualByComparingTo(new BigDecimal("2024"));
        assertThat(startAt.values().get(1)).isInstanceOf(StringLiteral.class);
        StringLiteral region = (StringLiteral) startAt.values().get(1);
        assertThat(region.value()).isEqualTo("West");
    }

    @Test
    void testStartAtWithParameterReference() throws DaxParserException {
        String dax = "EVALUATE 'Sales' ORDER BY 'Sales'[Year] START AT @StartYear";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        org.eclipse.daanse.dax.model.api.StartAtClause startAt =
            evalStmt.orderByClause().get().startAtClause().get();
        assertThat(startAt.values()).hasSize(1);
        assertThat(startAt.values().get(0)).isInstanceOf(ParameterReference.class);
        ParameterReference param = (ParameterReference) startAt.values().get(0);
        assertThat(param.name()).isEqualTo("StartYear");
    }

    @Test
    void testStartAtWithMoreValuesThanOrderByItemsIsRejected() {
        // Only one sort item, but two START AT values
        String dax = "EVALUATE 'Sales' ORDER BY 'Sales'[Year] START AT 2024, \"West\"";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    @Test
    void testStartAtWithSkipIsRejected() {
        // The old "START AT <position> SKIP <count>" form is not valid DAX
        String dax = "EVALUATE 'Sales' ORDER BY [Amount] START AT 10 SKIP 5";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    @Test
    void testStartAtWithoutOrderByIsRejected() {
        // START AT is a sub-clause of ORDER BY and cannot stand alone
        String dax = "EVALUATE 'Sales' START AT 10";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    // ========== DEFINE STATEMENT TESTS ==========

    @Test
    void testDefineMeasure() throws DaxParserException {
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
    void testDefineTable() throws DaxParserException {
        String dax = "DEFINE TABLE FilteredSales = FILTER('Sales', [Amount] > 100) EVALUATE FilteredSales";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses().get(0)).isInstanceOf(DefineTableClause.class);
        DefineTableClause table = (DefineTableClause) stmt.defineClauses().get(0);
        assertThat(table.name()).isEqualTo("FilteredSales");
    }

    @Test
    void testDefineColumn() throws DaxParserException {
        String dax = "DEFINE COLUMN Sales[Profit] = [Amount] - [Cost] EVALUATE Sales";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses().get(0)).isInstanceOf(DefineColumnClause.class);
        DefineColumnClause column = (DefineColumnClause) stmt.defineClauses().get(0);
        assertThat(column.tableName()).isEqualTo("Sales");
        assertThat(column.columnName()).isEqualTo("Profit");
    }

    @Test
    void testDefineVar() throws DaxParserException {
        String dax = "DEFINE VAR MyVar = 100 EVALUATE {MyVar}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses().get(0)).isInstanceOf(DefineVarClause.class);
        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        assertThat(var.name()).isEqualTo("MyVar");
    }

    @Test
    void testDefineMultipleClauses() throws DaxParserException {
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

    // ========== LITERAL TESTS ==========

    @Test
    void testNumericLiteralInteger() throws DaxParserException {
        String dax = "EVALUATE {42}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        assertThat(expr).isInstanceOf(NumericLiteral.class);
        NumericLiteral literal = (NumericLiteral) expr;
        assertThat(literal.value()).isEqualByComparingTo(new BigDecimal("42"));
    }

    @Test
    void testNumericLiteralDecimal() throws DaxParserException {
        String dax = "EVALUATE {3.14159}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        NumericLiteral literal = (NumericLiteral) expr;
        assertThat(literal.value()).isEqualByComparingTo(new BigDecimal("3.14159"));
    }

    @Test
    void testNumericLiteralNegative() throws DaxParserException {
        String dax = "EVALUATE {-100}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        // Negative number is parsed as unary expression
        assertThat(expr).isInstanceOf(UnaryExpression.class);
    }

    @Test
    void testStringLiteral() throws DaxParserException {
        String dax = "EVALUATE {\"Hello World\"}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        assertThat(expr).isInstanceOf(StringLiteral.class);
        StringLiteral literal = (StringLiteral) expr;
        assertThat(literal.value()).isEqualTo("Hello World");
    }

    @Test
    void testStringLiteralWithEscapedQuotes() throws DaxParserException {
        String dax = "EVALUATE {\"Say \"\"Hello\"\"\"}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        StringLiteral literal = (StringLiteral) expr;
        assertThat(literal.value()).isEqualTo("Say \"Hello\"");
    }

    @Test
    void testBooleanLiteralTrue() throws DaxParserException {
        String dax = "EVALUATE {TRUE}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        assertThat(expr).isInstanceOf(BooleanLiteral.class);
        BooleanLiteral literal = (BooleanLiteral) expr;
        assertThat(literal.value()).isTrue();
    }

    @Test
    void testBooleanLiteralFalse() throws DaxParserException {
        String dax = "EVALUATE {FALSE}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        BooleanLiteral literal = (BooleanLiteral) expr;
        assertThat(literal.value()).isFalse();
    }

    @Test
    void testDateTimeLiteral() throws DaxParserException {
        String dax = "EVALUATE {dt\"2024-12-31\"}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        assertThat(expr).isInstanceOf(DateTimeLiteral.class);
        DateTimeLiteral literal = (DateTimeLiteral) expr;
        assertThat(literal.value()).isEqualTo(java.time.LocalDateTime.of(2024, 12, 31, 0, 0, 0));
    }

    // ========== BINARY EXPRESSION TESTS ==========

    @Test
    void testBinaryExpressionAddition() throws DaxParserException {
        String dax = "EVALUATE {10 + 20}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        assertThat(expr).isInstanceOf(BinaryExpression.class);
        BinaryExpression binExpr = (BinaryExpression) expr;
        assertThat(binExpr.operator()).isEqualTo(BinaryExpression.BinaryOperator.ADD);
    }

    @Test
    void testBinaryExpressionSubtraction() throws DaxParserException {
        String dax = "EVALUATE {100 - 50}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        BinaryExpression binExpr = (BinaryExpression) expr;
        assertThat(binExpr.operator()).isEqualTo(BinaryExpression.BinaryOperator.SUBTRACT);
    }

    @Test
    void testBinaryExpressionMultiplication() throws DaxParserException {
        String dax = "EVALUATE {5 * 6}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        BinaryExpression binExpr = (BinaryExpression) expr;
        assertThat(binExpr.operator()).isEqualTo(BinaryExpression.BinaryOperator.MULTIPLY);
    }

    @Test
    void testBinaryExpressionDivision() throws DaxParserException {
        String dax = "EVALUATE {100 / 4}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        BinaryExpression binExpr = (BinaryExpression) expr;
        assertThat(binExpr.operator()).isEqualTo(BinaryExpression.BinaryOperator.DIVIDE);
    }

    @Test
    void testBinaryExpressionEqual() throws DaxParserException {
        String dax = "DEFINE VAR Result = [Amount] = 100 EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        assertThat(var.expression()).isInstanceOf(BinaryExpression.class);
        BinaryExpression binExpr = (BinaryExpression) var.expression();
        assertThat(binExpr.operator()).isEqualTo(BinaryExpression.BinaryOperator.EQUAL);
    }

    @Test
    void testBinaryExpressionNotEqual() throws DaxParserException {
        String dax = "DEFINE VAR Result = [Amount] <> 100 EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        BinaryExpression binExpr = (BinaryExpression) var.expression();
        assertThat(binExpr.operator()).isEqualTo(BinaryExpression.BinaryOperator.NOT_EQUAL);
    }

    @Test
    void testBinaryExpressionLessThan() throws DaxParserException {
        String dax = "DEFINE VAR Result = [Amount] < 100 EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        BinaryExpression binExpr = (BinaryExpression) var.expression();
        assertThat(binExpr.operator()).isEqualTo(BinaryExpression.BinaryOperator.LESS_THAN);
    }

    @Test
    void testBinaryExpressionGreaterThan() throws DaxParserException {
        String dax = "DEFINE VAR Result = [Amount] > 100 EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        BinaryExpression binExpr = (BinaryExpression) var.expression();
        assertThat(binExpr.operator()).isEqualTo(BinaryExpression.BinaryOperator.GREATER_THAN);
    }

    @Test
    void testBinaryExpressionLessThanOrEqual() throws DaxParserException {
        String dax = "DEFINE VAR Result = [Amount] <= 100 EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        BinaryExpression binExpr = (BinaryExpression) var.expression();
        assertThat(binExpr.operator()).isEqualTo(BinaryExpression.BinaryOperator.LESS_THAN_OR_EQUAL);
    }

    @Test
    void testBinaryExpressionGreaterThanOrEqual() throws DaxParserException {
        String dax = "DEFINE VAR Result = [Amount] >= 100 EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        BinaryExpression binExpr = (BinaryExpression) var.expression();
        assertThat(binExpr.operator()).isEqualTo(BinaryExpression.BinaryOperator.GREATER_THAN_OR_EQUAL);
    }

    @Test
    void testBinaryExpressionAnd() throws DaxParserException {
        String dax = "DEFINE VAR Result = [Amount] > 100 && [Year] = 2024 EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        BinaryExpression binExpr = (BinaryExpression) var.expression();
        assertThat(binExpr.operator()).isEqualTo(BinaryExpression.BinaryOperator.AND);
    }

    @Test
    void testBinaryExpressionOr() throws DaxParserException {
        String dax = "DEFINE VAR Result = [Amount] > 100 || [Year] = 2024 EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        BinaryExpression binExpr = (BinaryExpression) var.expression();
        assertThat(binExpr.operator()).isEqualTo(BinaryExpression.BinaryOperator.OR);
    }

    // ========== UNARY EXPRESSION TESTS ==========

    @Test
    void testUnaryExpressionNegative() throws DaxParserException {
        String dax = "EVALUATE {-100}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        assertThat(expr).isInstanceOf(UnaryExpression.class);
        UnaryExpression unaryExpr = (UnaryExpression) expr;
        assertThat(unaryExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.UnaryExpression.UnaryOperator.MINUS);
    }

    @Test
    void testUnaryExpressionNot() throws DaxParserException {
        String dax = "DEFINE VAR Result = NOT TRUE EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        assertThat(var.expression()).isInstanceOf(UnaryExpression.class);
        UnaryExpression unaryExpr = (UnaryExpression) var.expression();
        assertThat(unaryExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.UnaryExpression.UnaryOperator.NOT);
    }

    // ========== FUNCTION CALL TESTS ==========

    @Test
    void testFunctionCallNoArguments() throws DaxParserException {
        String dax = "EVALUATE NOW()";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        assertThat(evalStmt.tableExpression()).isInstanceOf(FunctionCall.class);
        FunctionCall fc = (FunctionCall) evalStmt.tableExpression();
        assertThat(fc.functionName()).isEqualToIgnoringCase("NOW");
        assertThat(fc.arguments()).isEmpty();
    }

    @Test
    void testFunctionCallSingleArgument() throws DaxParserException {
        String dax = "EVALUATE SUM('Sales'[Amount])";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        FunctionCall fc = (FunctionCall) evalStmt.tableExpression();
        assertThat(fc.functionName()).isEqualToIgnoringCase("SUM");
        assertThat(fc.arguments()).hasSize(1);
    }

    @Test
    void testFunctionCallMultipleArguments() throws DaxParserException {
        String dax = "EVALUATE FILTER('Sales', [Amount] > 100, [Year] = 2024)";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        FunctionCall fc = (FunctionCall) evalStmt.tableExpression();
        assertThat(fc.functionName()).isEqualToIgnoringCase("FILTER");
        assertThat(fc.arguments()).hasSize(3);
    }

    @Test
    void testFunctionCallNested() throws DaxParserException {
        String dax = "EVALUATE CALCULATE(SUM('Sales'[Amount]), FILTER('Date', [Year] = 2024))";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        FunctionCall outerFc = (FunctionCall) evalStmt.tableExpression();
        assertThat(outerFc.functionName()).isEqualToIgnoringCase("CALCULATE");
        assertThat(outerFc.arguments()).hasSize(2);
        assertThat(outerFc.arguments().get(0)).isInstanceOf(FunctionCall.class);
        assertThat(outerFc.arguments().get(1)).isInstanceOf(FunctionCall.class);
    }

    @Test
    void testFunctionCallFlexibleName() throws DaxParserException {
        // Test that any identifier can be a function name (not hardcoded list)
        String dax = "EVALUATE MyCustomFunction('Sales'[Amount])";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        FunctionCall fc = (FunctionCall) evalStmt.tableExpression();
        assertThat(fc.functionName()).isEqualTo("MyCustomFunction");
    }

    // ========== IDENTIFIER TESTS ==========

    @Test
    void testIdentifierSinglePart() throws DaxParserException {
        String dax = "EVALUATE [Amount]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts()).containsExactly("Amount");
    }

    @Test
    void testIdentifierTwoParts() throws DaxParserException {
        String dax = "EVALUATE 'Sales'[Amount]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts()).containsExactly("Sales", "Amount");
    }

    @Test
    void testIdentifierWithSpaces() throws DaxParserException {
        String dax = "EVALUATE 'Sales Data'[Total Amount]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts()).containsExactly("Sales Data", "Total Amount");
    }

    @Test
    void testIdentifierWithEscapedQuotes() throws DaxParserException {
        String dax = "EVALUATE 'Sales''s Data'[Amount]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts().get(0)).isEqualTo("Sales's Data");
    }

    // ========== COMPLEX EXPRESSION TESTS ==========

    @Test
    void testComplexExpressionWithPrecedence() throws DaxParserException {
        String dax = "EVALUATE {10 + 20 * 3}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        BinaryExpression addExpr = (BinaryExpression) expr;
        assertThat(addExpr.operator()).isEqualTo(BinaryExpression.BinaryOperator.ADD);
        // Right side should be multiplication (higher precedence)
        assertThat(addExpr.right()).isInstanceOf(BinaryExpression.class);
        BinaryExpression multExpr = (BinaryExpression) addExpr.right();
        assertThat(multExpr.operator()).isEqualTo(BinaryExpression.BinaryOperator.MULTIPLY);
    }

    @Test
    void testComplexExpressionWithParentheses() throws DaxParserException {
        String dax = "EVALUATE {(10 + 20) * 3}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        BinaryExpression multExpr = (BinaryExpression) expr;
        assertThat(multExpr.operator()).isEqualTo(BinaryExpression.BinaryOperator.MULTIPLY);
        // Left side should be addition (forced by parentheses)
        // Note: Parser currently wraps parenthesized expressions in nodes, so we need to unwrap
        DaxExpression left = multExpr.left();
        if (left instanceof UnaryExpression) {
            // Unwrap if parser created a grouping node
            left = ((UnaryExpression) left).operand();
        }
        assertThat(left).isInstanceOf(BinaryExpression.class);
        BinaryExpression addExpr = (BinaryExpression) left;
        assertThat(addExpr.operator()).isEqualTo(BinaryExpression.BinaryOperator.ADD);
    }

    // ========== CASE INSENSITIVITY TESTS ==========

    @Test
    void testKeywordsCaseInsensitive() throws DaxParserException {
        String dax = "eVaLuAtE 'Sales'";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).isEmpty();
        assertThat(stmt.evaluateStatements()).hasSize(1);
    }

    @Test
    void testDefineKeywordsCaseInsensitive() throws DaxParserException {
        String dax = "DeFiNe MeAsUrE Sales[Total] = 100 EvAlUaTe Sales";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).hasSize(1);
        assertThat(stmt.evaluateStatements()).hasSize(1);
    }

    // ========== FULL QUERY TESTS ==========

    @Test
    void testFullComplexQuery() throws DaxParserException {
        String dax = """
            DEFINE
                MEASURE Sales[TotalAmount] = SUM('Sales'[Amount])
                VAR Threshold = 1000
                TABLE TopSales = FILTER('Sales', [TotalAmount] > Threshold)
            EVALUATE TopSales
            ORDER BY [TotalAmount] DESC
            START AT 1
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).hasSize(3);
        assertThat(stmt.evaluateStatements()).hasSize(1);
        assertThat(stmt.evaluateStatements().get(0).orderByClause()).isPresent();
        assertThat(stmt.evaluateStatements().get(0).orderByClause().get().startAtClause()).isPresent();
    }

    @Test
    void testRealWorldSalesAnalysis() throws DaxParserException {
        String dax = """
            DEFINE
                MEASURE Sales[Total Sales] = SUMX('Sales', [Quantity] * [Price])
                MEASURE Sales[Average Price] = AVERAGE('Sales'[Price])
                VAR MinPrice = 10
            EVALUATE
                FILTER(
                    ADDCOLUMNS(
                        'Product',
                        "Total", [Total Sales],
                        "AvgPrice", [Average Price]
                    ),
                    [AvgPrice] >= MinPrice
                )
            ORDER BY [Total] DESC
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).hasSize(3);
        assertThat(stmt.evaluateStatements().get(0).tableExpression()).isInstanceOf(FunctionCall.class);
    }

    // ========== ERROR HANDLING TESTS ==========

    @Test
    void testInvalidSyntaxThrowsException() {
        String dax = "EVALUATE";  // Missing table expression
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    @Test
    void testUnclosedParenthesisThrowsException() {
        String dax = "EVALUATE FILTER('Sales', [Amount] > 100";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    @Test
    void testUnclosedQuoteThrowsException() {
        String dax = "EVALUATE 'Sales";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    // ========== NESTED VAR / RETURN ==========

    @Test
    void testNestedVarReturn() throws DaxParserException {
        DaxExpression expr = new DaxParserWrapper("VAR x = VAR y = 1 RETURN y RETURN x").parseExpression();
        assertThat(expr).isInstanceOf(org.eclipse.daanse.dax.model.api.expression.LetExpression.class);

        org.eclipse.daanse.dax.model.api.expression.LetExpression let =
            (org.eclipse.daanse.dax.model.api.expression.LetExpression) expr;
        assertThat(let.variableDeclarations()).hasSize(1);
        // The value of x is itself a LET expression
        assertThat(let.variableDeclarations().get(0).expression())
            .isInstanceOf(org.eclipse.daanse.dax.model.api.expression.LetExpression.class);
    }

    @Test
    void testLetExpressionInReturnBody() throws DaxParserException {
        DaxExpression expr = new DaxParserWrapper("VAR x = 1 RETURN VAR y = x RETURN y").parseExpression();

        org.eclipse.daanse.dax.model.api.expression.LetExpression let =
            (org.eclipse.daanse.dax.model.api.expression.LetExpression) expr;
        assertThat(let.returnExpression())
            .isInstanceOf(org.eclipse.daanse.dax.model.api.expression.LetExpression.class);
    }

    // ========== KEYWORDS AS FUNCTION NAMES / ARGUMENTS ==========

    @Test
    void testOrAsFunctionCall() throws DaxParserException {
        DaxExpression expr = new DaxParserWrapper("OR([A] > 1, [B] < 2)").parseExpression();
        assertThat(expr).isInstanceOf(FunctionCall.class);
        assertThat(((FunctionCall) expr).functionName()).isEqualToIgnoringCase("OR");
        assertThat(((FunctionCall) expr).arguments()).hasSize(2);
    }

    @Test
    void testAndAsFunctionCall() throws DaxParserException {
        DaxExpression expr = new DaxParserWrapper("AND([A] > 1, [B] < 2)").parseExpression();
        assertThat(expr).isInstanceOf(FunctionCall.class);
        assertThat(((FunctionCall) expr).functionName()).isEqualToIgnoringCase("AND");
    }

    @Test
    void testAndOperatorStillWorks() throws DaxParserException {
        DaxExpression expr = new DaxParserWrapper("[A] > 1 && [B] < 2").parseExpression();
        BinaryExpression binExpr = (BinaryExpression) expr;
        assertThat(binExpr.operator()).isEqualTo(BinaryExpression.BinaryOperator.AND);
    }

    @Test
    void testBareDescAsArgument() throws DaxParserException {
        DaxExpression expr = new DaxParserWrapper("TOPN(10, 'Sales', [Amount], DESC)").parseExpression();
        FunctionCall fc = (FunctionCall) expr;
        assertThat(fc.arguments()).hasSize(4);
        assertThat(fc.arguments().get(3)).isInstanceOf(Identifier.class);
        assertThat(((Identifier) fc.arguments().get(3)).parts()).containsExactly("DESC");
    }

    @Test
    void testOmittedArgument() throws DaxParserException {
        // RANKX allows skipping the "order" argument
        DaxExpression expr = new DaxParserWrapper("RANKX(ALL('Product'), [Profit], , DESC, DENSE)").parseExpression();
        FunctionCall fc = (FunctionCall) expr;
        assertThat(fc.functionName()).isEqualToIgnoringCase("RANKX");
        // The omitted argument produces no node
        assertThat(fc.arguments()).hasSize(4);
    }

    @Test
    void testHierarchyReference() throws DaxParserException {
        DaxExpression expr = new DaxParserWrapper("factPopulation[Date].[Year]").parseExpression();
        assertThat(expr).isInstanceOf(Identifier.class);
        Identifier id = (Identifier) expr;
        assertThat(id.parts()).containsExactly("factPopulation", "Date", "Year");
        assertThat(id.fullName()).isEqualTo("factPopulation[Date].[Year]");
    }

    @Test
    void testDottedFunctionName() throws DaxParserException {
        DaxExpression expr = new DaxParserWrapper("INFO.PARTITIONS()").parseExpression();
        FunctionCall fc = (FunctionCall) expr;
        assertThat(fc.functionName()).isEqualTo("INFO.PARTITIONS");
    }

    // ========== PARAMETER REFERENCES ==========

    @Test
    void testParameterReferenceAsExpression() throws DaxParserException {
        DaxExpression expr = new DaxParserWrapper("@StartYear").parseExpression();
        assertThat(expr).isInstanceOf(ParameterReference.class);
        ParameterReference param = (ParameterReference) expr;
        assertThat(param.name()).isEqualTo("StartYear");
    }

    // ========== EXPRESSION ENTRY POINT ==========

    @Test
    void testParseExpression() throws DaxParserException {
        DaxExpression expr = new DaxParserWrapper("1 + 2").parseExpression();
        assertThat(expr).isInstanceOf(BinaryExpression.class);
    }

    @Test
    void testParseExpressionRejectsTrailingGarbage() {
        assertThatThrownBy(() -> new DaxParserWrapper("1 + 2 garbage").parseExpression())
            .isInstanceOf(DaxParserException.class);
    }

    @Test
    void testParseExpressionRejectsIncompleteExpression() {
        assertThatThrownBy(() -> new DaxParserWrapper("1 + ").parseExpression())
            .isInstanceOf(DaxParserException.class);
    }

    // ========== ERROR POSITIONS ==========

    @Test
    void testParseErrorReportsPosition() {
        // The offending token "*" sits on line 2, column 9
        String dax = "EVALUATE\n    1 + * 2";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class)
            .satisfies(e -> {
                DaxParserException dpe = (DaxParserException) e;
                assertThat(dpe.line()).isEqualTo(2);
                assertThat(dpe.column()).isEqualTo(9);
            });
    }

    @Test
    void testParseErrorWithoutPositionInfo() {
        assertThatThrownBy(() -> new DaxParserWrapper(""))
            .isInstanceOf(DaxParserException.class)
            .satisfies(e -> {
                DaxParserException dpe = (DaxParserException) e;
                assertThat(dpe.line()).isEqualTo(DaxParserException.UNKNOWN_POSITION);
                assertThat(dpe.column()).isEqualTo(DaxParserException.UNKNOWN_POSITION);
            });
    }
}
