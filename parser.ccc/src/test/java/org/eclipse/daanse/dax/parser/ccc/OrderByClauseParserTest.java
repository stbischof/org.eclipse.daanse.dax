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
import org.eclipse.daanse.dax.model.api.OrderByItem;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.junit.jupiter.api.Test;
import org.osgi.service.component.annotations.RequireServiceComponentRuntime;

/**
 * Tests for parsing ORDER BY clauses with sort directions.
 * Tests special characters, comments, and various configurations.
 */
@RequireServiceComponentRuntime
class OrderByClauseParserTest {

    @Test
    void testSimpleOrderBy() throws DaxParserException {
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

    // ========== MULTIPLE COLUMNS TESTS ==========

    @Test
    void testOrderByTwoColumns() throws DaxParserException {
        String dax = "EVALUATE 'Sales' ORDER BY [Year] DESC, [Amount] ASC";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        org.eclipse.daanse.dax.model.api.OrderByClause orderBy = evalStmt.orderByClause().get();
        assertThat(orderBy.orderByItems()).hasSize(2);
        assertThat(orderBy.orderByItems().get(0).sortDirection().get()).isEqualTo(OrderByItem.SortDirection.DESC);
        assertThat(orderBy.orderByItems().get(1).sortDirection().get()).isEqualTo(OrderByItem.SortDirection.ASC);
    }

    @Test
    void testOrderByThreeColumns() throws DaxParserException {
        String dax = "EVALUATE 'Sales' ORDER BY [Year] DESC, [Month] ASC, [Amount] DESC";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        org.eclipse.daanse.dax.model.api.OrderByClause orderBy = evalStmt.orderByClause().get();
        assertThat(orderBy.orderByItems()).hasSize(3);
    }

    // ========== SPECIAL CHARACTERS IN COLUMN NAMES ==========

    @Test
    void testOrderByColumnWithSpaces() throws DaxParserException {
        String dax = "EVALUATE 'Sales' ORDER BY [Total Amount] DESC";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        assertThat(evalStmt.orderByClause()).isPresent();
    }

    @Test
    void testOrderByColumnWithUnderscores() throws DaxParserException {
        String dax = "EVALUATE 'Sales' ORDER BY [Total_Amount_USD] DESC";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        assertThat(evalStmt.orderByClause()).isPresent();
    }

    @Test
    void testOrderByColumnWithNumbers() throws DaxParserException {
        String dax = "EVALUATE 'Sales' ORDER BY [Amount2024] DESC";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        assertThat(evalStmt.orderByClause()).isPresent();
    }

    @Test
    void testOrderByColumnWithDot() throws DaxParserException {
        String dax = "EVALUATE 'Sales' ORDER BY [Amount.USD] DESC";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        assertThat(evalStmt.orderByClause()).isPresent();
    }

    @Test
    void testOrderByTableAndColumn() throws DaxParserException {
        String dax = "EVALUATE 'Sales' ORDER BY 'Sales'[Amount] DESC";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        org.eclipse.daanse.dax.model.api.OrderByClause orderBy = evalStmt.orderByClause().get();
        assertThat(orderBy.orderByItems()).hasSize(1);
    }

    @Test
    void testOrderByWithComplexExpression() throws DaxParserException {
        String dax = "EVALUATE 'Sales' ORDER BY [Amount] * [Quantity] DESC";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        assertThat(evalStmt.orderByClause()).isPresent();
    }

    // ========== COMMENTS TESTS ==========

    @Test
    void testOrderByWithSingleLineComment() throws DaxParserException {
        String dax = """
            EVALUATE 'Sales'
            // Sort by amount descending
            ORDER BY [Amount] DESC
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        assertThat(evalStmt.orderByClause()).isPresent();
    }

    @Test
    void testOrderByWithMultiLineComment() throws DaxParserException {
        String dax = """
            EVALUATE 'Sales'
            /* Sort by amount in descending order
               across all rows */
            ORDER BY [Amount] DESC
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        assertThat(evalStmt.orderByClause()).isPresent();
    }

    @Test
    void testOrderByWithInlineComment() throws DaxParserException {
        String dax = """
            EVALUATE 'Sales'
            ORDER BY [Amount] /* descending */ DESC
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        assertThat(evalStmt.orderByClause()).isPresent();
    }

    @Test
    void testOrderByMultipleColumnsWithComments() throws DaxParserException {
        String dax = """
            EVALUATE 'Sales'
            ORDER BY
                [Year] DESC,  // Primary sort by year
                [Month] ASC,  // Then by month
                [Amount] DESC // Finally by amount
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        org.eclipse.daanse.dax.model.api.OrderByClause orderBy = evalStmt.orderByClause().get();
        assertThat(orderBy.orderByItems()).hasSize(3);
    }

    // ========== CASE INSENSITIVITY TESTS ==========

    @Test
    void testOrderByKeywordsLowerCase() throws DaxParserException {
        String dax = "EVALUATE 'Sales' order by [Amount] asc";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        assertThat(evalStmt.orderByClause()).isPresent();
    }

    @Test
    void testOrderByKeywordsMixedCase() throws DaxParserException {
        String dax = "EVALUATE 'Sales' OrDeR bY [Amount] DeSc";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        assertThat(evalStmt.orderByClause()).isPresent();
    }

    // ========== MULTILINE FORMATTING TESTS ==========

    @Test
    void testOrderByMultiline() throws DaxParserException {
        String dax = """
            EVALUATE 'Sales'
            ORDER BY
                [Year] DESC,
                [Amount] ASC
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        org.eclipse.daanse.dax.model.api.OrderByClause orderBy = evalStmt.orderByClause().get();
        assertThat(orderBy.orderByItems()).hasSize(2);
    }

    @Test
    void testOrderByMultilineWithIndentation() throws DaxParserException {
        String dax = """
            EVALUATE 'Sales'
            ORDER BY
                [Year] DESC,
                [Quarter] ASC,
                [Month] ASC,
                [Amount] DESC
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        org.eclipse.daanse.dax.model.api.OrderByClause orderBy = evalStmt.orderByClause().get();
        assertThat(orderBy.orderByItems()).hasSize(4);
    }

    // ========== ERROR HANDLING TESTS ==========

    @Test
    void testOrderByWithoutColumn() {
        String dax = "EVALUATE 'Sales' ORDER BY";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    @Test
    void testOrderByWithInvalidDirection() {
        String dax = "EVALUATE 'Sales' ORDER BY [Amount] UP";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    @Test
    void testOrderByBlanksFirstIsRejected() {
        // BLANKS FIRST/LAST is not part of the DAX language; after a complete
        // ORDER BY item a following BLANKS identifier cannot be consumed.
        String dax = "EVALUATE 'Sales' ORDER BY [Amount] BLANKS FIRST";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    @Test
    void testOrderByBlanksLastIsRejected() {
        String dax = "EVALUATE 'Sales' ORDER BY [Amount] DESC BLANKS LAST";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    @Test
    void testOrderByMissingComma() {
        String dax = "EVALUATE 'Sales' ORDER BY [Year] DESC [Amount] ASC";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }
}
