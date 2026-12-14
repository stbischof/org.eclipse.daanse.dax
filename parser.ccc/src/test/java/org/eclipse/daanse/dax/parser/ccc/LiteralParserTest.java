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
import java.time.LocalDateTime;

import org.eclipse.daanse.dax.model.api.DaxStatement;
import org.eclipse.daanse.dax.model.api.EvaluateStatement;
import org.eclipse.daanse.dax.model.api.expression.BooleanLiteral;
import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.model.api.expression.DateTimeLiteral;
import org.eclipse.daanse.dax.model.api.expression.NumericLiteral;
import org.eclipse.daanse.dax.model.api.expression.RowConstructor;
import org.eclipse.daanse.dax.model.api.expression.StringLiteral;
import org.eclipse.daanse.dax.model.api.expression.TableConstructor;
import org.eclipse.daanse.dax.model.api.expression.UnaryExpression;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.junit.jupiter.api.Test;
import org.osgi.service.component.annotations.RequireServiceComponentRuntime;

/**
 * Tests for parsing literals: Numeric, String, Boolean, and DateTime.
 * Tests special characters, edge cases, and various formats.
 */
@RequireServiceComponentRuntime
class LiteralParserTest {

    /**
     * Helper method to extract the first expression from EVALUATE {expression}
     * TableConstructor contains one row, which contains one column expression.
     */
    private DaxExpression getFirstExpression(EvaluateStatement evalStmt) {
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression();
        assertThat(tc.rows()).hasSize(1);
        RowConstructor row = tc.rows().get(0);
        assertThat(row.columns()).hasSize(1);
        return row.columns().get(0);
    }

    // ========== NUMERIC LITERAL TESTS ==========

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
    void testNumericLiteralZero() throws DaxParserException {
        String dax = "EVALUATE {0}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        NumericLiteral literal = (NumericLiteral) expr;
        assertThat(literal.value()).isEqualByComparingTo(BigDecimal.ZERO);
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
    void testNumericLiteralLarge() throws DaxParserException {
        String dax = "EVALUATE {1000000000}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        NumericLiteral literal = (NumericLiteral) expr;
        assertThat(literal.value()).isEqualByComparingTo(new BigDecimal("1000000000"));
    }

    @Test
    void testNumericLiteralSmallDecimal() throws DaxParserException {
        String dax = "EVALUATE {0.0001}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        NumericLiteral literal = (NumericLiteral) expr;
        assertThat(literal.value()).isEqualByComparingTo(new BigDecimal("0.0001"));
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
    void testNumericLiteralNegativeDecimal() throws DaxParserException {
        String dax = "EVALUATE {-3.14}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        assertThat(expr).isInstanceOf(UnaryExpression.class);
    }

    @Test
    void testNumericLiteralWithLeadingZeros() throws DaxParserException {
        String dax = "EVALUATE {007}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        NumericLiteral literal = (NumericLiteral) expr;
        assertThat(literal.value()).isEqualByComparingTo(new BigDecimal("7"));
    }

    @Test
    void testNumericLiteralVeryPrecise() throws DaxParserException {
        String dax = "EVALUATE {3.14159265358979}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        NumericLiteral literal = (NumericLiteral) expr;
        assertThat(literal.value()).isEqualByComparingTo(new BigDecimal("3.14159265358979"));
    }

    // ========== STRING LITERAL TESTS ==========

    @Test
    void testStringLiteralSimple() throws DaxParserException {
        String dax = "EVALUATE {\"Hello World\"}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        assertThat(expr).isInstanceOf(StringLiteral.class);
        StringLiteral literal = (StringLiteral) expr;
        assertThat(literal.value()).isEqualTo("Hello World");
    }

    @Test
    void testStringLiteralEmpty() throws DaxParserException {
        String dax = "EVALUATE {\"\"}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        StringLiteral literal = (StringLiteral) expr;
        assertThat(literal.value()).isEqualTo("");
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
    void testStringLiteralWithNumbers() throws DaxParserException {
        String dax = "EVALUATE {\"Product123\"}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        StringLiteral literal = (StringLiteral) expr;
        assertThat(literal.value()).isEqualTo("Product123");
    }

    @Test
    void testStringLiteralWithSpecialCharacters() throws DaxParserException {
        String dax = "EVALUATE {\"!@#$%^&*()\"}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        StringLiteral literal = (StringLiteral) expr;
        assertThat(literal.value()).isEqualTo("!@#$%^&*()");
    }

    @Test
    void testStringLiteralWithUnderscore() throws DaxParserException {
        String dax = "EVALUATE {\"Total_Amount_USD\"}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        StringLiteral literal = (StringLiteral) expr;
        assertThat(literal.value()).isEqualTo("Total_Amount_USD");
    }

    @Test
    void testStringLiteralWithHyphen() throws DaxParserException {
        String dax = "EVALUATE {\"Sales-2024\"}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        StringLiteral literal = (StringLiteral) expr;
        assertThat(literal.value()).isEqualTo("Sales-2024");
    }

    @Test
    void testStringLiteralWithDot() throws DaxParserException {
        String dax = "EVALUATE {\"Amount.USD\"}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        StringLiteral literal = (StringLiteral) expr;
        assertThat(literal.value()).isEqualTo("Amount.USD");
    }

    @Test
    void testStringLiteralMultipleSpaces() throws DaxParserException {
        String dax = "EVALUATE {\"Hello    World\"}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        StringLiteral literal = (StringLiteral) expr;
        assertThat(literal.value()).isEqualTo("Hello    World");
    }

    @Test
    void testStringLiteralWithNewline() throws DaxParserException {
        String dax = "EVALUATE {\"Line1\nLine2\"}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        StringLiteral literal = (StringLiteral) expr;
        assertThat(literal.value()).contains("Line1");
        assertThat(literal.value()).contains("Line2");
    }

    @Test
    void testStringLiteralWithUnicode() throws DaxParserException {
        String dax = "EVALUATE {\"Café\"}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        StringLiteral literal = (StringLiteral) expr;
        assertThat(literal.value()).isEqualTo("Café");
    }

    // ========== BOOLEAN LITERAL TESTS ==========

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
    void testBooleanLiteralTrueLowerCase() throws DaxParserException {
        String dax = "EVALUATE {true}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        BooleanLiteral literal = (BooleanLiteral) expr;
        assertThat(literal.value()).isTrue();
    }

    @Test
    void testBooleanLiteralFalseMixedCase() throws DaxParserException {
        String dax = "EVALUATE {FaLsE}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        BooleanLiteral literal = (BooleanLiteral) expr;
        assertThat(literal.value()).isFalse();
    }

    // ========== DATETIME LITERAL TESTS ==========

    @Test
    void testDateTimeLiteralDate() throws DaxParserException {
        String dax = "EVALUATE {dt\"2024-12-31\"}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        assertThat(expr).isInstanceOf(DateTimeLiteral.class);
        DateTimeLiteral literal = (DateTimeLiteral) expr;
        assertThat(literal.value()).isEqualTo(LocalDateTime.of(2024, 12, 31, 0, 0, 0));
    }

    @Test
    void testDateTimeLiteralDateTime() throws DaxParserException {
        String dax = "EVALUATE {dt\"2024-12-31 23:59:59\"}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        DateTimeLiteral literal = (DateTimeLiteral) expr;
        assertThat(literal.value()).isEqualTo(LocalDateTime.of(2024, 12, 31, 23, 59, 59));
    }

    @Test
    void testDateTimeLiteralWithTime() throws DaxParserException {
        String dax = "EVALUATE {dt\"2024-01-01 00:00:00\"}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        DateTimeLiteral literal = (DateTimeLiteral) expr;
        assertThat(literal.value()).isEqualTo(LocalDateTime.of(2024, 1, 1, 0, 0, 0));
    }

    @Test
    void testDateTimeLiteralDateAndMinutes() throws DaxParserException {
        String dax = "EVALUATE {dt\"2024-12-31 23:59\"}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        DaxExpression expr = getFirstExpression(evalStmt);
        DateTimeLiteral literal = (DateTimeLiteral) expr;
        assertThat(literal.value()).isEqualTo(LocalDateTime.of(2024, 12, 31, 23, 59, 0));
    }

    /**
     * A DAX datetime literal requires a complete date (yyyy-MM-dd), optionally followed
     * by a time. A year alone is not a valid literal, so it must be reported as a parse
     * error instead of silently becoming January 1st.
     */
    @Test
    void testDateTimeLiteralYearOnly() {
        String dax = "EVALUATE {dt\"2024\"}";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    /**
     * A syntactically well-formed but non-existent date must be rejected by the parser,
     * not by a RuntimeException when the value is accessed later.
     */
    @Test
    void testDateTimeLiteralNonExistingDate() {
        String dax = "EVALUATE {dt\"2024-02-31\"}";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    // ========== COMMENTS WITH LITERALS ==========

    @Test
    void testLiteralsWithComments() throws DaxParserException {
        String dax = """
            EVALUATE {
                // Numeric literal
                42,
                /* String literal */ "Hello",
                TRUE  // Boolean
            }
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        TableConstructor tc = (TableConstructor) evalStmt.tableExpression();
        assertThat(tc.rows()).hasSize(3);  // Three rows in the table constructor
        assertThat(tc.rows().get(0).columns().get(0)).isInstanceOf(NumericLiteral.class);
        assertThat(tc.rows().get(1).columns().get(0)).isInstanceOf(StringLiteral.class);
        assertThat(tc.rows().get(2).columns().get(0)).isInstanceOf(BooleanLiteral.class);
    }

    // ========== ERROR HANDLING TESTS ==========

    @Test
    void testNumericLiteralInvalidFormat() {
        String dax = "EVALUATE {12.34.56}";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    @Test
    void testStringLiteralUnclosed() {
        String dax = "EVALUATE {\"Hello}";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    /**
     * dt"invalid" is not a datetime literal; it must be reported as a parse error
     * rather than being mis-parsed into some other construct.
     */
    @Test
    void testDateTimeLiteralInvalidFormat() {
        String dax = "EVALUATE {dt\"invalid\"}";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }
}
