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
import org.eclipse.daanse.dax.model.api.DefineVarClause;
import org.eclipse.daanse.dax.model.api.EvaluateStatement;
import org.eclipse.daanse.dax.model.api.expression.BinaryExpression;
import org.eclipse.daanse.dax.model.api.expression.FunctionCall;
import org.eclipse.daanse.dax.model.api.expression.TableConstructor;
import org.eclipse.daanse.dax.model.api.expression.RowConstructor;
import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.junit.jupiter.api.Test;
import org.osgi.service.component.annotations.RequireServiceComponentRuntime;

/**
 * Tests for parsing binary expressions with all operators.
 * Tests operator precedence, associativity, and special characters.
 */
@RequireServiceComponentRuntime
class BinaryExpressionParserTest {

    // ========== ARITHMETIC OPERATORS ==========

    @Test
    void testAddition() throws DaxParserException {
        String dax = "EVALUATE {10 + 20}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression(); DaxExpression expr = tc.rows().get(0).columns().get(0);
        assertThat(expr).isInstanceOf(BinaryExpression.class);
        BinaryExpression binExpr = (BinaryExpression) expr;
        assertThat(binExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.ADD);
    }

    @Test
    void testSubtraction() throws DaxParserException {
        String dax = "EVALUATE {100 - 50}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression(); DaxExpression expr = tc.rows().get(0).columns().get(0);
        BinaryExpression binExpr = (BinaryExpression) expr;
        assertThat(binExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.SUBTRACT);
    }

    @Test
    void testMultiplication() throws DaxParserException {
        String dax = "EVALUATE {5 * 6}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression(); DaxExpression expr = tc.rows().get(0).columns().get(0);
        BinaryExpression binExpr = (BinaryExpression) expr;
        assertThat(binExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.MULTIPLY);
    }

    @Test
    void testDivision() throws DaxParserException {
        String dax = "EVALUATE {100 / 4}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression(); DaxExpression expr = tc.rows().get(0).columns().get(0);
        BinaryExpression binExpr = (BinaryExpression) expr;
        assertThat(binExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.DIVIDE);
    }

    @Test
    void testPower() throws DaxParserException {
        String dax = "EVALUATE {2 ^ 3}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression();
        DaxExpression expr = tc.rows().get(0).columns().get(0);
        BinaryExpression binExpr = (BinaryExpression) expr;
        assertThat(binExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.POWER);
    }

    @Test
    void testPowerBindsTighterThanMultiplication() throws DaxParserException {
        // 2 * 3 ^ 2 == 2 * (3 ^ 2)
        String dax = "EVALUATE {2 * 3 ^ 2}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression();
        BinaryExpression multExpr = (BinaryExpression) tc.rows().get(0).columns().get(0);
        assertThat(multExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.MULTIPLY);
        BinaryExpression powExpr = (BinaryExpression) multExpr.right();
        assertThat(powExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.POWER);
    }

    @Test
    void testPowerIsRightAssociative() throws DaxParserException {
        // 2 ^ 3 ^ 2 == 2 ^ (3 ^ 2)
        String dax = "EVALUATE {2 ^ 3 ^ 2}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression();
        BinaryExpression outer = (BinaryExpression) tc.rows().get(0).columns().get(0);
        assertThat(outer.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.POWER);
        assertThat(outer.right()).isInstanceOf(BinaryExpression.class);
        BinaryExpression inner = (BinaryExpression) outer.right();
        assertThat(inner.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.POWER);
    }

    // ========== CONCATENATION PRECEDENCE ==========

    @Test
    void testConcatenationBindsLooserThanAddition() throws DaxParserException {
        // "x" & 1 + 2 == "x" & (1 + 2)
        String dax = "EVALUATE {\"x\" & 1 + 2}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression();
        BinaryExpression concatExpr = (BinaryExpression) tc.rows().get(0).columns().get(0);
        assertThat(concatExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.CONCATENATE);
        BinaryExpression addExpr = (BinaryExpression) concatExpr.right();
        assertThat(addExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.ADD);
    }

    @Test
    void testConcatenationBindsLooserThanComparison() throws DaxParserException {
        // Comparison is looser than "&": "a" & "b" = "ab"
        String dax = "DEFINE VAR Result = \"a\" & \"b\" = \"ab\" EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        BinaryExpression eqExpr = (BinaryExpression) var.expression();
        assertThat(eqExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.EQUAL);
        BinaryExpression concatExpr = (BinaryExpression) eqExpr.left();
        assertThat(concatExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.CONCATENATE);
    }

    // ========== COMPARISON OPERATORS ==========

    @Test
    void testEqual() throws DaxParserException {
        String dax = "DEFINE VAR Result = [Amount] = 100 EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        BinaryExpression binExpr = (BinaryExpression) var.expression();
        assertThat(binExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.EQUAL);
    }

    @Test
    void testNotEqual() throws DaxParserException {
        String dax = "DEFINE VAR Result = [Amount] <> 100 EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        BinaryExpression binExpr = (BinaryExpression) var.expression();
        assertThat(binExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.NOT_EQUAL);
    }

    @Test
    void testLessThan() throws DaxParserException {
        String dax = "DEFINE VAR Result = [Amount] < 100 EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        BinaryExpression binExpr = (BinaryExpression) var.expression();
        assertThat(binExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.LESS_THAN);
    }

    @Test
    void testGreaterThan() throws DaxParserException {
        String dax = "DEFINE VAR Result = [Amount] > 100 EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        BinaryExpression binExpr = (BinaryExpression) var.expression();
        assertThat(binExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.GREATER_THAN);
    }

    @Test
    void testLessThanOrEqual() throws DaxParserException {
        String dax = "DEFINE VAR Result = [Amount] <= 100 EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        BinaryExpression binExpr = (BinaryExpression) var.expression();
        assertThat(binExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.LESS_THAN_OR_EQUAL);
    }

    @Test
    void testGreaterThanOrEqual() throws DaxParserException {
        String dax = "DEFINE VAR Result = [Amount] >= 100 EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        BinaryExpression binExpr = (BinaryExpression) var.expression();
        assertThat(binExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.GREATER_THAN_OR_EQUAL);
    }

    // ========== LOGICAL OPERATORS ==========

    @Test
    void testAnd() throws DaxParserException {
        String dax = "DEFINE VAR Result = [Amount] > 100 && [Year] = 2024 EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        BinaryExpression binExpr = (BinaryExpression) var.expression();
        assertThat(binExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.AND);
    }

    @Test
    void testOr() throws DaxParserException {
        String dax = "DEFINE VAR Result = [Amount] > 100 || [Year] = 2024 EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        BinaryExpression binExpr = (BinaryExpression) var.expression();
        assertThat(binExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.OR);
    }

    // ========== OPERATOR PRECEDENCE ==========

    @Test
    void testPrecedenceMultiplicationBeforeAddition() throws DaxParserException {
        String dax = "EVALUATE {10 + 20 * 3}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression(); DaxExpression expr = tc.rows().get(0).columns().get(0);
        BinaryExpression addExpr = (BinaryExpression) expr;
        assertThat(addExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.ADD);
        // Right side should be multiplication
        assertThat(addExpr.right()).isInstanceOf(BinaryExpression.class);
        BinaryExpression multExpr = (BinaryExpression) addExpr.right();
        assertThat(multExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.MULTIPLY);
    }

    @Test
    void testParenthesesOverridePrecedence() throws DaxParserException {
        String dax = "EVALUATE {(10 + 20) * 3}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression(); DaxExpression expr = tc.rows().get(0).columns().get(0);
        BinaryExpression multExpr = (BinaryExpression) expr;
        assertThat(multExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.MULTIPLY);
        // Left side should be addition
        assertThat(multExpr.left()).isInstanceOf(BinaryExpression.class);
    }

    @Test
    void testComplexPrecedence() throws DaxParserException {
        String dax = "EVALUATE {10 + 20 * 3 - 5 / 2}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression(); DaxExpression expr = tc.rows().get(0).columns().get(0);
        assertThat(expr).isInstanceOf(BinaryExpression.class);
    }

    // ========== SPECIAL CHARACTERS IN EXPRESSIONS ==========

    @Test
    void testExpressionWithColumnsWithSpaces() throws DaxParserException {
        String dax = "DEFINE VAR Result = [Total Amount] + [Tax Amount] EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        assertThat(var.expression()).isInstanceOf(BinaryExpression.class);
    }

    @Test
    void testExpressionWithColumnsWithUnderscores() throws DaxParserException {
        String dax = "DEFINE VAR Result = [Total_Amount] * [Quantity_Sold] EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses().get(0)).isNotNull();
    }

    // ========== COMMENTS IN EXPRESSIONS ==========

    @Test
    void testExpressionWithComments() throws DaxParserException {
        String dax = """
            DEFINE VAR Result =
                [Revenue] /* total revenue */
                - /* minus */
                [Cost] /* total cost */
            EVALUATE {Result}
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        assertThat(var.expression()).isInstanceOf(BinaryExpression.class);
    }

    @Test
    void testComplexExpressionWithLineComments() throws DaxParserException {
        String dax = """
            DEFINE VAR Margin =
                ([Revenue] - [Cost]) // Calculate profit
                / [Revenue]          // Divide by revenue
                * 100                // Convert to percentage
            EVALUATE {Margin}
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).isNotEmpty();
    }

    // ========== NESTED EXPRESSIONS ==========

    @Test
    void testNestedBinaryExpressions() throws DaxParserException {
        String dax = "EVALUATE {((10 + 20) * (30 - 5)) / 2}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression(); DaxExpression expr = tc.rows().get(0).columns().get(0);
        assertThat(expr).isInstanceOf(BinaryExpression.class);
    }

    @Test
    void testMultipleLogicalOperators() throws DaxParserException {
        String dax = """
            DEFINE VAR Complex =
                [Amount] > 100 &&
                [Year] = 2024 &&
                [Status] = "Active"
            EVALUATE {Complex}
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        assertThat(var.expression()).isInstanceOf(BinaryExpression.class);
    }

    // ========== PARENTHESES CONTROL CALCULATION ORDER TESTS ==========

    @Test
    void testMultiplicationBeforeAdditionWithoutParentheses() throws DaxParserException {
        // 5+2*3 = 11 (multiplication first)
        String dax = "EVALUATE {5+2*3}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression(); DaxExpression expr = tc.rows().get(0).columns().get(0);
        BinaryExpression binExpr = (BinaryExpression) expr;
        // Root should be addition
        assertThat(binExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.ADD);
        // Right operand should be multiplication (2*3)
        assertThat(binExpr.right()).isInstanceOf(BinaryExpression.class);
        BinaryExpression rightExpr = (BinaryExpression) binExpr.right();
        assertThat(rightExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.MULTIPLY);
    }

    @Test
    void testParenthesesChangeAdditionOrder() throws DaxParserException {
        // (5+2)*3 = 21 (addition first due to parentheses)
        String dax = "EVALUATE {(5+2)*3}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression(); DaxExpression expr = tc.rows().get(0).columns().get(0);
        BinaryExpression binExpr = (BinaryExpression) expr;
        // Root should be multiplication
        assertThat(binExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.MULTIPLY);
        // Left operand should be addition (5+2)
        assertThat(binExpr.left()).isInstanceOf(BinaryExpression.class);
        BinaryExpression leftExpr = (BinaryExpression) binExpr.left();
        assertThat(leftExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.ADD);
    }

    @Test
    void testComplexDivisionWithParentheses() throws DaxParserException {
        // (3 + 0.25)/(3 - 0.25)
        String dax = "EVALUATE {(3 + 0.25)/(3 - 0.25)}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression(); DaxExpression expr = tc.rows().get(0).columns().get(0);
        BinaryExpression binExpr = (BinaryExpression) expr;
        // Root should be division
        assertThat(binExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.DIVIDE);
        // Left side should be addition
        assertThat(binExpr.left()).isInstanceOf(BinaryExpression.class);
        BinaryExpression leftExpr = (BinaryExpression) binExpr.left();
        assertThat(leftExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.ADD);
        // Right side should be subtraction
        assertThat(binExpr.right()).isInstanceOf(BinaryExpression.class);
        BinaryExpression rightExpr = (BinaryExpression) binExpr.right();
        assertThat(rightExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.SUBTRACT);
    }

    @Test
    void testMultipleParenthesesLevels() throws DaxParserException {
        // ((10 + 5) * 2) - (3 + 1)
        String dax = "EVALUATE {((10 + 5) * 2) - (3 + 1)}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression(); DaxExpression expr = tc.rows().get(0).columns().get(0);
        BinaryExpression binExpr = (BinaryExpression) expr;
        // Root should be subtraction
        assertThat(binExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.SUBTRACT);
    }

    @Test
    void testNestedParenthesesThreeLevels() throws DaxParserException {
        // (((5 + 3) * 2) / 4) - 1
        String dax = "EVALUATE {(((5 + 3) * 2) / 4) - 1}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression(); DaxExpression expr = tc.rows().get(0).columns().get(0);
        assertThat(expr).isInstanceOf(BinaryExpression.class);
    }

    @Test
    void testParenthesesWithColumns() throws DaxParserException {
        // ([Revenue] - [Cost]) / [Revenue] * 100
        String dax = "DEFINE VAR Margin = ([Revenue] - [Cost]) / [Revenue] * 100 EVALUATE {Margin}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        assertThat(var.expression()).isInstanceOf(BinaryExpression.class);
    }

    @Test
    void testComplexFormulaWithMixedOperators() throws DaxParserException {
        // (10 + 20 * 3) / (5 - 2) + 100
        String dax = "EVALUATE {(10 + 20 * 3) / (5 - 2) + 100}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression(); DaxExpression expr = tc.rows().get(0).columns().get(0);
        assertThat(expr).isInstanceOf(BinaryExpression.class);
    }

    @Test
    void testSpacesAroundOperators() throws DaxParserException {
        // Test that spaces don't affect parsing
        String dax = "EVALUATE { 5  +  2  *  3 }";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression(); DaxExpression expr = tc.rows().get(0).columns().get(0);
        BinaryExpression binExpr = (BinaryExpression) expr;
        assertThat(binExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.ADD);
    }

    @Test
    void testNoSpacesAroundOperators() throws DaxParserException {
        // Test that lack of spaces doesn't affect parsing
        String dax = "EVALUATE {5+2*3}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression(); DaxExpression expr = tc.rows().get(0).columns().get(0);
        assertThat(expr).isInstanceOf(BinaryExpression.class);
    }
}
