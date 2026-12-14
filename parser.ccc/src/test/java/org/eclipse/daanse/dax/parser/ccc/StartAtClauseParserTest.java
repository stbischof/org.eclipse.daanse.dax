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
import org.eclipse.daanse.dax.model.api.StartAtClause;
import org.eclipse.daanse.dax.model.api.expression.DateTimeLiteral;
import org.eclipse.daanse.dax.model.api.expression.NumericLiteral;
import org.eclipse.daanse.dax.model.api.expression.ParameterReference;
import org.eclipse.daanse.dax.model.api.expression.StringLiteral;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.junit.jupiter.api.Test;
import org.osgi.service.component.annotations.RequireServiceComponentRuntime;

/**
 * Tests for parsing START AT sub-clauses of ORDER BY.
 * START AT takes a list of literal values or XMLA parameter references
 * (one per leading ORDER BY item), never more values than ORDER BY items.
 */
@RequireServiceComponentRuntime
class StartAtClauseParserTest {

    private static StartAtClause startAtOf(DaxStatement stmt) {
        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        assertThat(evalStmt.orderByClause()).isPresent();
        assertThat(evalStmt.orderByClause().get().startAtClause()).isPresent();
        return evalStmt.orderByClause().get().startAtClause().get();
    }

    @Test
    void testStartAtSingleNumericValue() throws DaxParserException {
        String dax = "EVALUATE 'Sales' ORDER BY [Year] START AT 2024";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        StartAtClause startAt = startAtOf(stmt);
        assertThat(startAt.values()).hasSize(1);
        assertThat(startAt.values().get(0)).isInstanceOf(NumericLiteral.class);
        NumericLiteral value = (NumericLiteral) startAt.values().get(0);
        assertThat(value.value()).isEqualByComparingTo("2024");
    }

    @Test
    void testStartAtSingleStringValue() throws DaxParserException {
        String dax = "EVALUATE 'Sales' ORDER BY [OrderNumber] START AT \"SO43661\"";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        StartAtClause startAt = startAtOf(stmt);
        assertThat(startAt.values()).hasSize(1);
        assertThat(startAt.values().get(0)).isInstanceOf(StringLiteral.class);
        StringLiteral value = (StringLiteral) startAt.values().get(0);
        assertThat(value.value()).isEqualTo("SO43661");
    }

    @Test
    void testStartAtMultipleValuesMixedTypes() throws DaxParserException {
        String dax = "EVALUATE 'Sales' ORDER BY [Year], [Date], [OrderNumber] "
                + "START AT 2024, dt\"2024-01-15\", \"SO43661\"";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        StartAtClause startAt = startAtOf(stmt);
        // Values appear in values() in source order.
        assertThat(startAt.values()).hasSize(3);
        assertThat(startAt.values().get(0)).isInstanceOf(NumericLiteral.class);
        assertThat(startAt.values().get(1)).isInstanceOf(DateTimeLiteral.class);
        assertThat(startAt.values().get(2)).isInstanceOf(StringLiteral.class);
        assertThat(((NumericLiteral) startAt.values().get(0)).value()).isEqualByComparingTo("2024");
        assertThat(((StringLiteral) startAt.values().get(2)).value()).isEqualTo("SO43661");
    }

    @Test
    void testStartAtParameterReference() throws DaxParserException {
        String dax = "EVALUATE 'Sales' ORDER BY [Year] START AT @StartYear";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        StartAtClause startAt = startAtOf(stmt);
        assertThat(startAt.values()).hasSize(1);
        assertThat(startAt.values().get(0)).isInstanceOf(ParameterReference.class);
        ParameterReference param = (ParameterReference) startAt.values().get(0);
        assertThat(param.name()).isEqualTo("StartYear");
    }

    @Test
    void testStartAtParameterMixedWithLiterals() throws DaxParserException {
        String dax = "EVALUATE 'Sales' ORDER BY [Year], [OrderNumber] START AT @StartYear, \"SO43661\"";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        StartAtClause startAt = startAtOf(stmt);
        assertThat(startAt.values()).hasSize(2);
        assertThat(startAt.values().get(0)).isInstanceOf(ParameterReference.class);
        assertThat(startAt.values().get(1)).isInstanceOf(StringLiteral.class);
    }

    @Test
    void testStartAtFewerValuesThanOrderByItems() throws DaxParserException {
        // Fewer START AT values than ORDER BY items is allowed.
        String dax = "EVALUATE 'Sales' ORDER BY [Year] DESC, [Month] ASC, [Amount] START AT 2024";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        org.eclipse.daanse.dax.model.api.OrderByClause orderBy = evalStmt.orderByClause().get();
        assertThat(orderBy.orderByItems()).hasSize(3);
        assertThat(orderBy.startAtClause()).isPresent();
        assertThat(orderBy.startAtClause().get().values()).hasSize(1);
    }

    @Test
    void testStartAtBooleanValue() throws DaxParserException {
        String dax = "EVALUATE 'Sales' ORDER BY [IsActive] START AT TRUE";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        StartAtClause startAt = startAtOf(stmt);
        assertThat(startAt.values()).hasSize(1);
    }

    // ========== COMMENTS TESTS ==========

    @Test
    void testStartAtWithSingleLineComment() throws DaxParserException {
        String dax = """
            EVALUATE 'Sales'
            ORDER BY [Year]
            // Start at year 2024
            START AT 2024
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        StartAtClause startAt = startAtOf(stmt);
        assertThat(startAt.values()).hasSize(1);
    }

    @Test
    void testStartAtWithMultiLineComment() throws DaxParserException {
        String dax = """
            EVALUATE 'Sales'
            ORDER BY [Year], [OrderNumber]
            /* Restart point:
               year 2024,
               order SO43661 */
            START AT 2024, "SO43661"
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        StartAtClause startAt = startAtOf(stmt);
        assertThat(startAt.values()).hasSize(2);
    }

    @Test
    void testStartAtWithInlineComment() throws DaxParserException {
        String dax = """
            EVALUATE 'Sales'
            ORDER BY [Year], [OrderNumber]
            START AT /* year */ 2024, /* order */ "SO43661"
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        StartAtClause startAt = startAtOf(stmt);
        assertThat(startAt.values()).hasSize(2);
    }

    @Test
    void testStartAtWithTrailingComment() throws DaxParserException {
        String dax = """
            EVALUATE 'Sales'
            ORDER BY [Year]
            START AT 2024 // resume at 2024
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        StartAtClause startAt = startAtOf(stmt);
        assertThat(startAt.values()).hasSize(1);
    }

    // ========== CASE INSENSITIVITY TESTS ==========

    @Test
    void testStartAtKeywordsLowerCase() throws DaxParserException {
        String dax = "EVALUATE 'Sales' order by [Year] start at 2024";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        StartAtClause startAt = startAtOf(stmt);
        assertThat(startAt.values()).hasSize(1);
    }

    @Test
    void testStartAtKeywordsMixedCase() throws DaxParserException {
        String dax = "EVALUATE 'Sales' ORDER BY [Year] StArT aT 2024";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        StartAtClause startAt = startAtOf(stmt);
        assertThat(startAt.values()).hasSize(1);
    }

    // ========== MULTILINE FORMATTING TESTS ==========

    @Test
    void testStartAtMultiline() throws DaxParserException {
        String dax = """
            EVALUATE 'Sales'
            ORDER BY [Amount] DESC
            START AT 10
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        StartAtClause startAt = startAtOf(stmt);
        assertThat(startAt.values()).hasSize(1);
    }

    @Test
    void testStartAtValuesOnSeparateLines() throws DaxParserException {
        String dax = """
            EVALUATE 'Sales'
            ORDER BY [Year] DESC, [OrderNumber]
            START AT
                2024,
                "SO43661"
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        StartAtClause startAt = startAtOf(stmt);
        assertThat(startAt.values()).hasSize(2);
        assertThat(startAt.values().get(0)).isInstanceOf(NumericLiteral.class);
        assertThat(startAt.values().get(1)).isInstanceOf(StringLiteral.class);
    }

    @Test
    void testCompleteQueryWithAllClauses() throws DaxParserException {
        String dax = """
            EVALUATE 'Sales'
            ORDER BY
                [Year] DESC,
                [Amount] ASC
            START AT 2024, 100
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        assertThat(evalStmt.orderByClause()).isPresent();
        org.eclipse.daanse.dax.model.api.OrderByClause orderBy = evalStmt.orderByClause().get();
        assertThat(orderBy.orderByItems()).hasSize(2);
        assertThat(orderBy.startAtClause()).isPresent();
        StartAtClause startAt = orderBy.startAtClause().get();
        assertThat(startAt.values()).hasSize(2);
        assertThat(((NumericLiteral) startAt.values().get(0)).value()).isEqualByComparingTo("2024");
        assertThat(((NumericLiteral) startAt.values().get(1)).value()).isEqualByComparingTo("100");
    }

    // ========== ERROR HANDLING TESTS ==========

    @Test
    void testStartAtWithoutValue() {
        String dax = "EVALUATE 'Sales' ORDER BY [Amount] START AT";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    @Test
    void testStartAtMoreValuesThanOrderByItems() {
        String dax = "EVALUATE 'Sales' ORDER BY [Year] START AT 2024, \"SO43661\"";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class)
            .hasMessageContaining("more values")
            .satisfies(e -> assertThat(((DaxParserException) e).line()).isPositive());
    }

    @Test
    void testStartAtWithSkipIsRejected() {
        // The old START AT <position> SKIP <count> syntax no longer exists.
        String dax = "EVALUATE 'Sales' ORDER BY [Amount] START AT 10 SKIP 5";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    @Test
    void testStartAtWithoutOrderByIsRejected() {
        // START AT is a sub-clause of ORDER BY and cannot stand alone.
        String dax = "EVALUATE 'T' START AT 1";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    @Test
    void testStartAtBeforeOrderByIsRejected() {
        String dax = "EVALUATE 'Sales' START AT 1 ORDER BY [Amount]";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }
}
