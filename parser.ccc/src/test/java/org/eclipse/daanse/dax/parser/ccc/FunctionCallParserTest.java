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
import org.eclipse.daanse.dax.model.api.EvaluateStatement;
import org.eclipse.daanse.dax.model.api.expression.BinaryExpression;
import org.eclipse.daanse.dax.model.api.expression.BooleanLiteral;
import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.model.api.expression.FunctionCall;
import org.eclipse.daanse.dax.model.api.expression.NumericLiteral;
import org.eclipse.daanse.dax.model.api.expression.ParameterReference;
import org.eclipse.daanse.dax.model.api.expression.StringLiteral;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.junit.jupiter.api.Test;
import org.osgi.service.component.annotations.RequireServiceComponentRuntime;

/**
 * Tests for parsing function calls with various argument counts and types.
 * Tests flexible function names, special characters, and comments.
 */
@RequireServiceComponentRuntime
class FunctionCallParserTest {

    @Test
    void testFunctionNoArguments() throws DaxParserException {
        String dax = "EVALUATE NOW()";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        assertThat(evalStmt.tableExpression()).isInstanceOf(FunctionCall.class);
        FunctionCall fc = (FunctionCall) evalStmt.tableExpression();
        assertThat(fc.functionName()).isEqualToIgnoringCase("NOW");
        assertThat(fc.arguments()).isEmpty();
    }

    @Test
    void testFunctionSingleArgument() throws DaxParserException {
        String dax = "EVALUATE SUM('Sales'[Amount])";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        FunctionCall fc = (FunctionCall) evalStmt.tableExpression();
        assertThat(fc.functionName()).isEqualToIgnoringCase("SUM");
        assertThat(fc.arguments()).hasSize(1);
    }

    @Test
    void testFunctionMultipleArguments() throws DaxParserException {
        String dax = "EVALUATE FILTER('Sales', [Amount] > 100, [Year] = 2024)";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        FunctionCall fc = (FunctionCall) evalStmt.tableExpression();
        assertThat(fc.functionName()).isEqualToIgnoringCase("FILTER");
        assertThat(fc.arguments()).hasSize(3);
    }

    @Test
    void testNestedFunctionCalls() throws DaxParserException {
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
    void testDeeplyNestedFunctions() throws DaxParserException {
        String dax = "EVALUATE IF(OR(AND([A] > 0, [B] < 10), [C] = 5), 100, 200)";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        FunctionCall fc = (FunctionCall) evalStmt.tableExpression();
        assertThat(fc.functionName()).isEqualToIgnoringCase("IF");
        assertThat(fc.arguments()).hasSize(3);
    }

    // ========== FLEXIBLE FUNCTION NAMES ==========

    @Test
    void testCustomFunctionName() throws DaxParserException {
        String dax = "EVALUATE MyCustomFunction('Sales'[Amount])";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        FunctionCall fc = (FunctionCall) evalStmt.tableExpression();
        assertThat(fc.functionName()).isEqualTo("MyCustomFunction");
    }

    @Test
    void testFunctionNameWithUnderscores() throws DaxParserException {
        String dax = "EVALUATE My_Custom_Function([Amount])";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        FunctionCall fc = (FunctionCall) evalStmt.tableExpression();
        assertThat(fc.functionName()).isEqualTo("My_Custom_Function");
    }

    @Test
    void testFunctionNameWithNumbers() throws DaxParserException {
        String dax = "EVALUATE Function2024([Amount])";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        FunctionCall fc = (FunctionCall) evalStmt.tableExpression();
        assertThat(fc.functionName()).isEqualTo("Function2024");
    }

    @Test
    void testFunctionNameMixedCase() throws DaxParserException {
        String dax = "EVALUATE MyFunctionName([Amount])";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        FunctionCall fc = (FunctionCall) evalStmt.tableExpression();
        assertThat(fc.functionName()).isEqualTo("MyFunctionName");
    }

    // ========== VARIOUS ARGUMENT TYPES ==========

    @Test
    void testFunctionWithLiteralArguments() throws DaxParserException {
        String dax = "EVALUATE MyFunc(100, \"text\", TRUE)";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        FunctionCall fc = (FunctionCall) evalStmt.tableExpression();
        assertThat(fc.arguments()).hasSize(3);
        assertThat(fc.arguments().get(0)).isInstanceOf(NumericLiteral.class);
        assertThat(fc.arguments().get(1)).isInstanceOf(StringLiteral.class);
        assertThat(fc.arguments().get(2)).isInstanceOf(BooleanLiteral.class);
    }

    @Test
    void testFunctionWithExpressionArguments() throws DaxParserException {
        String dax = "EVALUATE MyFunc([A] + [B], [C] * 2)";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        FunctionCall fc = (FunctionCall) evalStmt.tableExpression();
        assertThat(fc.arguments()).hasSize(2);
        assertThat(fc.arguments().get(0)).isInstanceOf(BinaryExpression.class);
        assertThat(fc.arguments().get(1)).isInstanceOf(BinaryExpression.class);
    }

    // ========== COMMENTS IN FUNCTION CALLS ==========

    @Test
    void testFunctionWithComments() throws DaxParserException {
        String dax = """
            EVALUATE
                // Calculate sum
                SUM('Sales'[Amount])
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        assertThat(evalStmt.tableExpression()).isInstanceOf(FunctionCall.class);
    }

    @Test
    void testFunctionWithInlineComments() throws DaxParserException {
        String dax = """
            EVALUATE FILTER(
                'Sales', /* table */
                [Amount] > 100 /* condition */
            )
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        FunctionCall fc = (FunctionCall) evalStmt.tableExpression();
        assertThat(fc.arguments()).hasSize(2);
    }

    // ========== MULTILINE FUNCTION CALLS ==========

    @Test
    void testMultilineFunction() throws DaxParserException {
        String dax = """
            EVALUATE CALCULATE(
                SUM('Sales'[Amount]),
                FILTER(
                    'Date',
                    [Year] = 2024
                )
            )
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        FunctionCall fc = (FunctionCall) evalStmt.tableExpression();
        assertThat(fc.functionName()).isEqualToIgnoringCase("CALCULATE");
        assertThat(fc.arguments()).hasSize(2);
    }

    // ========== CASE INSENSITIVITY ==========

    @Test
    void testFunctionNameLowerCase() throws DaxParserException {
        String dax = "EVALUATE sum('Sales'[Amount])";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        FunctionCall fc = (FunctionCall) evalStmt.tableExpression();
        assertThat(fc.functionName()).isEqualToIgnoringCase("SUM");
    }

    // ========== PARAMETER REFERENCES ==========

    @Test
    void testParameterReferenceAsExpression() throws DaxParserException {
        DaxExpression expr = new DaxParserWrapper("@Year").parseExpression();

        assertThat(expr).isInstanceOf(ParameterReference.class);
        ParameterReference param = (ParameterReference) expr;
        assertThat(param.name()).isEqualTo("Year");
    }

    @Test
    void testParameterReferenceAsFunctionArgument() throws DaxParserException {
        String dax = "EVALUATE FILTER('Sales', 'Sales'[Year] = @Year)";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        FunctionCall fc = (FunctionCall) evalStmt.tableExpression();
        assertThat(fc.functionName()).isEqualToIgnoringCase("FILTER");
        assertThat(fc.arguments()).hasSize(2);
        BinaryExpression condition = (BinaryExpression) fc.arguments().get(1);
        assertThat(condition.right()).isInstanceOf(ParameterReference.class);
        ParameterReference param = (ParameterReference) condition.right();
        assertThat(param.name()).isEqualTo("Year");
    }

    @Test
    void testParameterReferenceWithoutName() {
        // "@" alone is not a parameter reference; the name is mandatory
        assertThatThrownBy(() -> new DaxParserWrapper("@").parseExpression())
            .isInstanceOf(DaxParserException.class);
    }

    @Test
    void testParameterReferenceWithoutNameInTableConstructor() {
        String dax = "EVALUATE {@}";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    // ========== ERROR HANDLING ==========

    @Test
    void testFunctionUnclosedParenthesis() {
        String dax = "EVALUATE SUM('Sales'[Amount]";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    /**
     * {@code 'Sales' [Amount]} is a valid (fully qualified) column reference in DAX,
     * whitespace between table and column is allowed. So this is not a syntax error:
     * FILTER receives a single argument, the comparison {@code 'Sales'[Amount] > 100}.
     */
    @Test
    void testWhitespaceBetweenTableAndColumn() throws DaxParserException {
        String dax = "EVALUATE FILTER('Sales' [Amount] > 100)";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        FunctionCall fc = (FunctionCall) evalStmt.tableExpression();
        assertThat(fc.functionName()).isEqualToIgnoringCase("FILTER");
        assertThat(fc.arguments()).hasSize(1);
        assertThat(fc.arguments().get(0)).isInstanceOf(BinaryExpression.class);
    }

    @Test
    void testFunctionMissingComma() {
        // Two arguments without a separating comma is a syntax error
        String dax = "EVALUATE FILTER('Sales' [Amount] 100)";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }
}
