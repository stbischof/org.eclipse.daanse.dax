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
import org.eclipse.daanse.dax.model.api.expression.FunctionCall;
import org.eclipse.daanse.dax.model.api.expression.TableConstructor;
import org.eclipse.daanse.dax.model.api.expression.RowConstructor;
import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.model.api.expression.UnaryExpression;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.junit.jupiter.api.Test;
import org.osgi.service.component.annotations.RequireServiceComponentRuntime;

/**
 * Tests for parsing unary expressions: NOT, MINUS, PLUS.
 */
@RequireServiceComponentRuntime
class UnaryExpressionParserTest {

    @Test
    void testUnaryMinus() throws DaxParserException {
        String dax = "EVALUATE {-100}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression(); DaxExpression expr = tc.rows().get(0).columns().get(0);
        assertThat(expr).isInstanceOf(UnaryExpression.class);
        UnaryExpression unaryExpr = (UnaryExpression) expr;
        assertThat(unaryExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.UnaryExpression.UnaryOperator.MINUS);
    }

    @Test
    void testUnaryMinusWithDecimal() throws DaxParserException {
        String dax = "EVALUATE {-3.14}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression(); DaxExpression expr = tc.rows().get(0).columns().get(0);
        assertThat(expr).isInstanceOf(UnaryExpression.class);
    }

    @Test
    void testUnaryNot() throws DaxParserException {
        String dax = "DEFINE VAR Result = NOT TRUE EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        assertThat(var.expression()).isInstanceOf(UnaryExpression.class);
        UnaryExpression unaryExpr = (UnaryExpression) var.expression();
        assertThat(unaryExpr.operator()).isEqualTo(org.eclipse.daanse.dax.model.api.expression.UnaryExpression.UnaryOperator.NOT);
    }

    @Test
    void testUnaryNotWithExpression() throws DaxParserException {
        String dax = "DEFINE VAR Result = NOT ([Amount] > 100) EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        assertThat(var.expression()).isInstanceOf(UnaryExpression.class);
    }

    @Test
    void testNotKeywordLowerCase() throws DaxParserException {
        String dax = "DEFINE VAR Result = not TRUE EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        assertThat(var.expression()).isInstanceOf(UnaryExpression.class);
    }

    @Test
    void testUnaryMinusWithColumn() throws DaxParserException {
        String dax = "DEFINE VAR Result = -[Amount] EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        assertThat(var.expression()).isInstanceOf(UnaryExpression.class);
    }

    @Test
    void testUnaryWithComments() throws DaxParserException {
        String dax = """
            DEFINE VAR Result =
                NOT /* negate */ TRUE
            EVALUATE {Result}
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).isNotEmpty();
    }

    /**
     * A double negation has to be written with a separating space or parentheses,
     * because "--" starts a single line comment in DAX.
     */
    @Test
    void testDoubleNegative() throws DaxParserException {
        String dax = "EVALUATE {- -100}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression(); DaxExpression expr = tc.rows().get(0).columns().get(0);
        UnaryExpression outer = (UnaryExpression) expr;
        assertThat(outer.operand()).isInstanceOf(UnaryExpression.class);
    }

    @Test
    void testDoubleNegativeWithParentheses() throws DaxParserException {
        String dax = "EVALUATE {-(-100)}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression(); DaxExpression expr = tc.rows().get(0).columns().get(0);
        UnaryExpression outer = (UnaryExpression) expr;
        assertThat(outer.operand()).isInstanceOf(UnaryExpression.class);
    }

    /**
     * DAX supports "--" as a single line comment, like SQL.
     */
    @Test
    void testDashDashIsAComment() throws DaxParserException {
        String dax = """
            DEFINE VAR Result =
                -- negate the flag
                NOT TRUE
            EVALUATE {Result}
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        assertThat(var.expression()).isInstanceOf(UnaryExpression.class);
    }
}
