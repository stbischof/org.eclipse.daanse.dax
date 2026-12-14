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
import org.eclipse.daanse.dax.model.api.expression.FunctionCall;
import org.eclipse.daanse.dax.model.api.expression.Identifier;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.junit.jupiter.api.Test;
import org.osgi.service.component.annotations.RequireServiceComponentRuntime;

/**
 * Tests for parsing EVALUATE statements.
 * Tests various table references, expressions, and special characters.
 */
@RequireServiceComponentRuntime
class EvaluateStatementParserTest {

    @Test
    void testSimpleTableReference() throws DaxParserException {
        String dax = "EVALUATE 'Sales'";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.evaluateStatements()).hasSize(1);
        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        assertThat(evalStmt.tableExpression()).isInstanceOf(Identifier.class);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts()).containsExactly("Sales");
    }

    @Test
    void testColumnReference() throws DaxParserException {
        String dax = "EVALUATE 'Sales'[Amount]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.evaluateStatements()).hasSize(1);
        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts()).containsExactly("Sales", "Amount");
    }

    @Test
    void testBracketedColumnOnly() throws DaxParserException {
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

    @Test
    void testEvaluateWithNestedFunction() throws DaxParserException {
        String dax = "EVALUATE CALCULATE(SUM('Sales'[Amount]), FILTER('Date', [Year] = 2024))";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        FunctionCall fc = (FunctionCall) evalStmt.tableExpression();
        assertThat(fc.functionName()).isEqualToIgnoringCase("CALCULATE");
        assertThat(fc.arguments()).hasSize(2);
    }

    // ========== MULTIPLE EVALUATE STATEMENTS ==========

    @Test
    void testMultipleEvaluateStatements() throws DaxParserException {
        String dax = "EVALUATE 'A' EVALUATE 'B'";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).isEmpty();
        assertThat(stmt.evaluateStatements()).hasSize(2);
        Identifier first = (Identifier) stmt.evaluateStatements().get(0).tableExpression();
        Identifier second = (Identifier) stmt.evaluateStatements().get(1).tableExpression();
        assertThat(first.parts()).containsExactly("A");
        assertThat(second.parts()).containsExactly("B");
    }

    @Test
    void testMultipleEvaluateStatementsEachWithOrderBy() throws DaxParserException {
        String dax = "EVALUATE 'A' ORDER BY 'A'[x] EVALUATE 'B' ORDER BY 'B'[y] DESC";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.evaluateStatements()).hasSize(2);

        EvaluateStatement first = stmt.evaluateStatements().get(0);
        assertThat(first.orderByClause()).isPresent();
        assertThat(first.orderByClause().get().orderByItems()).hasSize(1);
        assertThat(first.orderByClause().get().orderByItems().get(0).sortDirection()).isEmpty();

        EvaluateStatement second = stmt.evaluateStatements().get(1);
        assertThat(second.orderByClause()).isPresent();
        assertThat(second.orderByClause().get().orderByItems()).hasSize(1);
        assertThat(second.orderByClause().get().orderByItems().get(0).sortDirection())
            .contains(OrderByItem.SortDirection.DESC);
    }

    // ========== SPECIAL CHARACTERS TESTS ==========

    @Test
    void testTableNameWithSpaces() throws DaxParserException {
        String dax = "EVALUATE 'Sales Data'";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts()).containsExactly("Sales Data");
    }

    @Test
    void testColumnNameWithSpaces() throws DaxParserException {
        String dax = "EVALUATE 'Sales'[Total Amount]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts()).containsExactly("Sales", "Total Amount");
    }

    @Test
    void testTableNameWithNumbers() throws DaxParserException {
        String dax = "EVALUATE 'Sales2024'";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts()).containsExactly("Sales2024");
    }

    @Test
    void testColumnNameWithUnderscores() throws DaxParserException {
        String dax = "EVALUATE 'Sales'[Total_Amount_USD]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts()).containsExactly("Sales", "Total_Amount_USD");
    }

    @Test
    void testTableNameWithSpecialCharactersEscaped() throws DaxParserException {
        String dax = "EVALUATE 'Sales''s Data'[Amount]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts().get(0)).isEqualTo("Sales's Data");
    }

    @Test
    void testColumnNameWithDots() throws DaxParserException {
        String dax = "EVALUATE 'Sales'[Amount.USD]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts()).containsExactly("Sales", "Amount.USD");
    }

    @Test
    void testTableNameWithHyphens() throws DaxParserException {
        String dax = "EVALUATE 'Sales-2024'[Amount]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts()).containsExactly("Sales-2024", "Amount");
    }

    // ========== COMMENTS TESTS ==========

    @Test
    void testEvaluateWithSingleLineComment() throws DaxParserException {
        String dax = """
            // This is a comment
            EVALUATE 'Sales'
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.evaluateStatements()).hasSize(1);
        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts()).containsExactly("Sales");
    }

    @Test
    void testEvaluateWithMultiLineComment() throws DaxParserException {
        String dax = """
            /* This is a
               multi-line comment */
            EVALUATE 'Sales'
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.evaluateStatements()).hasSize(1);
    }

    @Test
    void testEvaluateWithInlineComment() throws DaxParserException {
        String dax = """
            EVALUATE /* inline comment */ 'Sales'
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.evaluateStatements()).hasSize(1);
    }

    @Test
    void testEvaluateWithTrailingComment() throws DaxParserException {
        String dax = """
            EVALUATE 'Sales' // trailing comment
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.evaluateStatements()).hasSize(1);
    }

    // ========== CASE INSENSITIVITY TESTS ==========

    @Test
    void testEvaluateKeywordLowerCase() throws DaxParserException {
        String dax = "evaluate 'Sales'";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.evaluateStatements()).hasSize(1);
    }

    @Test
    void testEvaluateKeywordMixedCase() throws DaxParserException {
        String dax = "EvAlUaTe 'Sales'";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.evaluateStatements()).hasSize(1);
    }

    // ========== ERROR HANDLING TESTS ==========

    @Test
    void testEvaluateWithoutExpression() {
        String dax = "EVALUATE";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    @Test
    void testEvaluateWithInvalidExpression() {
        String dax = "EVALUATE @#$%";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }
}
