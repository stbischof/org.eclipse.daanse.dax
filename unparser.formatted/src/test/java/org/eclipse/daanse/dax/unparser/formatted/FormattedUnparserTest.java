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
package org.eclipse.daanse.dax.unparser.formatted;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.annotation.Annotation;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.eclipse.daanse.dax.model.api.DaxStatement;
import org.eclipse.daanse.dax.model.api.DefineMeasureClause;
import org.eclipse.daanse.dax.model.api.OrderByItem;
import org.eclipse.daanse.dax.model.api.expression.BinaryExpression;
import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.model.record.BinaryExpressionR;
import org.eclipse.daanse.dax.model.record.DaxStatementR;
import org.eclipse.daanse.dax.model.record.DefineMeasureClauseR;
import org.eclipse.daanse.dax.model.record.EvaluateStatementR;
import org.eclipse.daanse.dax.model.record.OrderByClauseR;
import org.eclipse.daanse.dax.model.record.OrderByItemR;
import org.eclipse.daanse.dax.model.record.StartAtClauseR;
import org.eclipse.daanse.dax.model.record.expression.FunctionCallR;
import org.eclipse.daanse.dax.model.record.expression.IdentifierR;
import org.eclipse.daanse.dax.model.record.expression.NumericLiteralR;
import org.eclipse.daanse.dax.model.record.expression.ParameterReferenceR;
import org.eclipse.daanse.dax.model.record.expression.RowConstructorR;
import org.eclipse.daanse.dax.model.record.expression.StringLiteralR;
import org.eclipse.daanse.dax.model.record.expression.TableConstructorR;
import org.junit.jupiter.api.Test;

class FormattedUnparserTest {

    private final FormattedUnparser unparser = new FormattedUnparser();

    /**
     * Creates an unparser that has been activated with the given configuration,
     * exactly as SCR would do it (the configuration is the component property
     * type of the component).
     */
    private static FormattedUnparser configured(boolean includeComments, int indentSize) {
        FormattedUnparser configuredUnparser = new FormattedUnparser();
        configuredUnparser.activate(new FormattedUnparser.Config() {

            @Override
            public Class<? extends Annotation> annotationType() {
                return FormattedUnparser.Config.class;
            }

            @Override
            public boolean includeComments() {
                return includeComments;
            }

            @Override
            public int indentSize() {
                return indentSize;
            }
        });
        return configuredUnparser;
    }

    private static DaxStatement evaluate(DaxExpression expression) {
        return new DaxStatementR(List.of(),
                List.of(new EvaluateStatementR(expression, Optional.empty())));
    }

    @Test
    void testSimpleEvaluateStatement_WithComments() {
        DaxExpression tableRef = IdentifierR.ofColumn("Sales", "Amount");

        String result = unparser.unparseDaxStatement(evaluate(tableRef));

        assertThat(result)
                .isNotNull()
                .contains("// DAX Query")
                .contains("// EVALUATE statement")
                .contains("EVALUATE")
                .contains("'Sales'[Amount]")
                .contains("// Table[Column] reference");
    }

    @Test
    void testFunctionCall_WithComments() {
        DaxExpression columnRef = IdentifierR.ofColumn("Sales", "Amount");
        DaxExpression sumFunc = new FunctionCallR("SUM", List.of(columnRef));

        String result = unparser.unparseDaxStatement(evaluate(sumFunc));

        assertThat(result)
                .contains("// Function: SUM with 1 argument(s)")
                .contains("SUM('Sales'[Amount])");
    }

    @Test
    void testDefineMeasure_WithComments() {
        DaxExpression columnRef = IdentifierR.ofColumn("Sales", "Amount");
        DaxExpression sumFunc = new FunctionCallR("SUM", List.of(columnRef));
        DefineMeasureClause measureClause = new DefineMeasureClauseR("Sales", "Total", sumFunc);

        DaxStatement defStmt = new DaxStatementR(List.of(measureClause),
                List.of(new EvaluateStatementR(IdentifierR.ofTable("Sales"), Optional.empty())));

        String result = unparser.unparseDaxStatement(defStmt);

        assertThat(result)
                .contains("// DEFINE block")
                .contains("// Measure: Sales[Total]")
                .contains("MEASURE 'Sales'[Total] =")
                .contains("// Function: SUM");
    }

    @Test
    void testNumericLiteral_WithComment() {
        DefineMeasureClause measureClause = new DefineMeasureClauseR("Sales", "MyMeasure",
                new NumericLiteralR(new BigDecimal("42")));

        DaxStatement defStmt = new DaxStatementR(List.of(measureClause),
                List.of(new EvaluateStatementR(IdentifierR.ofTable("Sales"), Optional.empty())));

        String result = unparser.unparseDaxStatement(defStmt);

        assertThat(result).contains("42 // Numeric value for measure calculation");
    }

    @Test
    void testNestedExpression_HasNoCommentsInsideTheExpression() {
        // comments must never appear inside an expression, they would swallow the
        // rest of the line and produce invalid DAX
        DaxExpression comparison = new BinaryExpressionR(IdentifierR.ofMeasure("Amount"),
                BinaryExpression.BinaryOperator.GREATER_THAN, new NumericLiteralR(new BigDecimal("100")));
        DaxExpression filterFunc = new FunctionCallR("FILTER",
                List.of(IdentifierR.ofTable("Sales"), comparison));

        String result = unparser.unparseDaxStatement(evaluate(filterFunc));

        assertThat(result)
                .contains("// Function: FILTER with 2 argument(s)")
                .contains("FILTER('Sales', [Amount] > 100)")
                .doesNotContain("[Amount] // ")
                .doesNotContain("100 // ");
    }

    @Test
    void testTableConstructorAndTrailingClauses() {
        DaxExpression table = new TableConstructorR(List.of(
                new RowConstructorR(List.of(new NumericLiteralR(BigDecimal.ONE), new StringLiteralR("a")))));

        String result = unparser.unparseDaxStatement(evaluate(table));

        assertThat(result).contains("{(1, \"a\")}");
    }

    @Test
    void testStartAtClause_WithComment() {
        var orderBy = new OrderByClauseR(
                List.of(new OrderByItemR(IdentifierR.ofMeasure("Year"), Optional.of(OrderByItem.SortDirection.DESC))),
                Optional.of(new StartAtClauseR(List.of(new ParameterReferenceR("StartYear")))));
        DaxStatement stmt = new DaxStatementR(List.of(),
                List.of(new EvaluateStatementR(IdentifierR.ofTable("Sales"), Optional.of(orderBy))));

        String result = unparser.unparseDaxStatement(stmt);

        assertThat(result)
                .contains("ORDER BY [Year] DESC")
                .contains("// Pagination: start at 1 sort key value(s)")
                .contains("START AT @StartYear");
    }

    @Test
    void testConfiguration_CommentsDisabledAndCustomIndent() {
        DaxExpression columnRef = IdentifierR.ofColumn("Sales", "Amount");
        DaxExpression sumFunc = new FunctionCallR("SUM", List.of(columnRef));
        DefineMeasureClause measureClause = new DefineMeasureClauseR("Sales", "Total", sumFunc);
        DaxStatement defStmt = new DaxStatementR(List.of(measureClause),
                List.of(new EvaluateStatementR(IdentifierR.ofTable("Sales"), Optional.empty())));

        String result = configured(false, 2).unparseDaxStatement(defStmt);

        assertThat(result).isEqualTo("""
                DEFINE
                  MEASURE 'Sales'[Total] = SUM('Sales'[Amount])

                EVALUATE
                  'Sales'""");
        assertThat(result).doesNotContain("//");
    }

    @Test
    void testConfiguration_CommentsEnabledWithCustomIndent() {
        DaxExpression tableRef = IdentifierR.ofTable("Sales");

        String result = configured(true, 8).unparseDaxStatement(evaluate(tableRef));

        assertThat(result)
                .contains("// DAX Query")
                .contains("\n        'Sales'");
    }
}
