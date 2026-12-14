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
import org.eclipse.daanse.dax.model.api.DefineVarClause;
import org.eclipse.daanse.dax.model.api.EvaluateStatement;
import org.eclipse.daanse.dax.model.api.expression.BinaryExpression;
import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.model.api.expression.Identifier;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.junit.jupiter.api.Test;
import org.osgi.service.component.annotations.RequireServiceComponentRuntime;

/**
 * Tests for parsing identifiers (table and column references).
 * Tests special characters, escaping, spaces, and various naming conventions.
 */
@RequireServiceComponentRuntime
class IdentifierParserTest {

    @Test
    void testSinglePartIdentifier() throws DaxParserException {
        String dax = "EVALUATE [Amount]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts()).containsExactly("Amount");
    }

    @Test
    void testTwoPartIdentifier() throws DaxParserException {
        String dax = "EVALUATE 'Sales'[Amount]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts()).containsExactly("Sales", "Amount");
    }

    // ========== SPECIAL CHARACTERS ==========

    @Test
    void testIdentifierWithSpaces() throws DaxParserException {
        String dax = "EVALUATE 'Sales Data'[Total Amount]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts()).containsExactly("Sales Data", "Total Amount");
    }

    @Test
    void testIdentifierWithUnderscores() throws DaxParserException {
        String dax = "EVALUATE 'Sales_Data'[Total_Amount_USD]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts()).containsExactly("Sales_Data", "Total_Amount_USD");
    }

    @Test
    void testIdentifierWithNumbers() throws DaxParserException {
        String dax = "EVALUATE 'Sales2024'[Amount123]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts()).containsExactly("Sales2024", "Amount123");
    }

    @Test
    void testIdentifierWithDot() throws DaxParserException {
        String dax = "EVALUATE 'Sales'[Amount.USD]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts()).containsExactly("Sales", "Amount.USD");
    }

    @Test
    void testIdentifierWithHyphen() throws DaxParserException {
        String dax = "EVALUATE 'Sales-2024'[Amount]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts()).containsExactly("Sales-2024", "Amount");
    }

    @Test
    void testIdentifierWithEscapedQuotes() throws DaxParserException {
        String dax = "EVALUATE 'Sales''s Data'[Amount]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts().get(0)).isEqualTo("Sales's Data");
    }

    @Test
    void testColumnOnlyNoTable() throws DaxParserException {
        String dax = "EVALUATE [Sales Amount]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts()).containsExactly("Sales Amount");
    }

    @Test
    void testTableNameWithMultipleWords() throws DaxParserException {
        String dax = "EVALUATE 'Sales Data 2024 Summary'[Amount]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts().get(0)).isEqualTo("Sales Data 2024 Summary");
    }

    @Test
    void testColumnNameWithSpecialChars() throws DaxParserException {
        String dax = "EVALUATE 'Sales'[Amount (USD) - 2024]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts().get(1)).contains("(USD)");
    }

    // ========== IDENTIFIERS IN EXPRESSIONS ==========

    @Test
    void testIdentifierInBinaryExpression() throws DaxParserException {
        String dax = "DEFINE VAR Result = [Amount] + [Tax] EVALUATE {Result}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(0);
        BinaryExpression binExpr = (BinaryExpression) var.expression();
        assertThat(binExpr.left()).isInstanceOf(Identifier.class);
        assertThat(binExpr.right()).isInstanceOf(Identifier.class);
    }

    @Test
    void testMultipleIdentifiersInExpression() throws DaxParserException {
        String dax = "DEFINE VAR Profit = [Revenue] - [Cost] - [Tax] EVALUATE {Profit}";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).isNotEmpty();
    }

    // ========== COMMENTS WITH IDENTIFIERS ==========

    @Test
    void testIdentifierWithComment() throws DaxParserException {
        String dax = """
            EVALUATE
                // Sales table
                'Sales'[Amount] // Amount column
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        assertThat(evalStmt.tableExpression()).isInstanceOf(Identifier.class);
    }

    @Test
    void testIdentifierInMultilineWithComments() throws DaxParserException {
        String dax = """
            DEFINE VAR Result =
                /* Table reference */ 'Sales'[Amount] /* Column */
                +
                'Customers'[Total]
            EVALUATE {Result}
            """;
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        assertThat(stmt.defineClauses()).isNotEmpty();
    }

    // ========== UNICODE AND INTERNATIONAL CHARACTERS ==========

    @Test
    void testIdentifierWithUnicode() throws DaxParserException {
        String dax = "EVALUATE 'Café'[Montant]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts()).containsExactly("Café", "Montant");
    }

    @Test
    void testIdentifierWithGermanUmlaut() throws DaxParserException {
        String dax = "EVALUATE 'Geschäft'[Betrag]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.parts().get(0)).isEqualTo("Geschäft");
    }

    // ========== STRUCTURED PARTS ==========

    @Test
    void testStructuredPartsQuotedTable() throws DaxParserException {
        String dax = "EVALUATE 'Sales'";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.structuredParts()).hasSize(1);
        Identifier.Part part = id.structuredParts().get(0);
        assertThat(part.name()).isEqualTo("Sales");
        assertThat(part.kind()).isEqualTo(Identifier.PartKind.TABLE);
        assertThat(id.fullName()).isEqualTo("Sales");
    }

    @Test
    void testStructuredPartsBareTable() throws DaxParserException {
        String dax = "EVALUATE Sales";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.structuredParts()).hasSize(1);
        Identifier.Part part = id.structuredParts().get(0);
        assertThat(part.name()).isEqualTo("Sales");
        assertThat(part.kind()).isEqualTo(Identifier.PartKind.BARE);
        assertThat(id.fullName()).isEqualTo("Sales");
    }

    @Test
    void testStructuredPartsBracketedMeasure() throws DaxParserException {
        DaxExpression expr = new DaxParserWrapper("[Total]").parseExpression();

        assertThat(expr).isInstanceOf(Identifier.class);
        Identifier id = (Identifier) expr;
        assertThat(id.structuredParts()).hasSize(1);
        Identifier.Part part = id.structuredParts().get(0);
        assertThat(part.name()).isEqualTo("Total");
        assertThat(part.kind()).isEqualTo(Identifier.PartKind.BRACKETED);
        assertThat(id.fullName()).isEqualTo("Total");
    }

    @Test
    void testStructuredPartsTableAndColumn() throws DaxParserException {
        String dax = "EVALUATE 'Sales'[Amount]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.structuredParts()).hasSize(2);
        Identifier.Part tablePart = id.structuredParts().get(0);
        assertThat(tablePart.name()).isEqualTo("Sales");
        assertThat(tablePart.kind()).isEqualTo(Identifier.PartKind.TABLE);
        Identifier.Part columnPart = id.structuredParts().get(1);
        assertThat(columnPart.name()).isEqualTo("Amount");
        assertThat(columnPart.kind()).isEqualTo(Identifier.PartKind.BRACKETED);
        assertThat(columnPart.dotSeparated()).isFalse();
        assertThat(id.fullName()).isEqualTo("Sales[Amount]");
    }

    @Test
    void testStructuredPartsHierarchyLevel() throws DaxParserException {
        String dax = "EVALUATE 'Date'[Date].[Year]";
        DaxStatement stmt = new DaxParserWrapper(dax).parseDaxStatement();

        EvaluateStatement evalStmt = stmt.evaluateStatements().get(0);
        Identifier id = (Identifier) evalStmt.tableExpression();
        assertThat(id.structuredParts()).hasSize(3);
        Identifier.Part levelPart = id.structuredParts().get(2);
        assertThat(levelPart.name()).isEqualTo("Year");
        assertThat(levelPart.kind()).isEqualTo(Identifier.PartKind.BRACKETED);
        assertThat(levelPart.dotSeparated()).isTrue();
        assertThat(id.fullName()).isEqualTo("Date[Date].[Year]");
    }

    // ========== ERROR HANDLING ==========

    @Test
    void testUnclosedBracket() {
        String dax = "EVALUATE [Amount";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    @Test
    void testUnclosedQuote() {
        String dax = "EVALUATE 'Sales[Amount]";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }

    @Test
    void testEmptyIdentifier() {
        String dax = "EVALUATE []";
        assertThatThrownBy(() -> new DaxParserWrapper(dax).parseDaxStatement())
            .isInstanceOf(DaxParserException.class);
    }
}
