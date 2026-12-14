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
package org.eclipse.daanse.dax.unparser.simple;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.eclipse.daanse.dax.model.api.DaxStatement;
import org.eclipse.daanse.dax.model.api.DefineMeasureClause;
import org.eclipse.daanse.dax.model.api.EvaluateStatement;
import org.eclipse.daanse.dax.model.api.OrderByClause;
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
import org.eclipse.daanse.dax.model.record.expression.DateTimeLiteralR;
import org.eclipse.daanse.dax.model.record.expression.FunctionCallR;
import org.eclipse.daanse.dax.model.record.expression.IdentifierR;
import org.eclipse.daanse.dax.model.record.expression.LambdaExpressionR;
import org.eclipse.daanse.dax.model.record.expression.LetExpressionR;
import org.eclipse.daanse.dax.model.record.expression.NumericLiteralR;
import org.eclipse.daanse.dax.model.record.expression.ParameterDeclarationR;
import org.eclipse.daanse.dax.model.record.expression.ParameterReferenceR;
import org.eclipse.daanse.dax.model.record.expression.RowConstructorR;
import org.eclipse.daanse.dax.model.record.expression.StringLiteralR;
import org.eclipse.daanse.dax.model.record.expression.TableConstructorR;
import org.eclipse.daanse.dax.model.record.expression.VariableDeclarationR;
import org.junit.jupiter.api.Test;

class SimpleUnparserTest {

    private final SimpleUnparser unparser = new SimpleUnparser();

    private static DaxStatement evaluate(DaxExpression expression) {
        return new DaxStatementR(List.of(),
                List.of(new EvaluateStatementR(expression, Optional.empty())));
    }

    @Test
    void testSimpleEvaluateStatement() {
        // CREATE: EVALUATE 'Sales'[Amount]
        DaxExpression tableRef = IdentifierR.ofColumn("Sales", "Amount");

        String result = unparser.unparseDaxStatement(evaluate(tableRef));

        assertThat(result).isEqualTo("EVALUATE 'Sales'[Amount]");
    }

    @Test
    void testEvaluateWithFunction() {
        // CREATE: EVALUATE SUM('Sales'[Amount])
        DaxExpression columnRef = IdentifierR.ofColumn("Sales", "Amount");
        DaxExpression sumFunc = new FunctionCallR("SUM", List.of(columnRef));

        String result = unparser.unparseDaxStatement(evaluate(sumFunc));

        assertThat(result).isEqualTo("EVALUATE SUM('Sales'[Amount])");
    }

    @Test
    void testDefineMeasure() {
        // CREATE: DEFINE MEASURE 'Sales'[Total] = SUM('Sales'[Amount]) EVALUATE 'Sales'
        DaxExpression columnRef = IdentifierR.ofColumn("Sales", "Amount");
        DaxExpression sumFunc = new FunctionCallR("SUM", List.of(columnRef));
        DefineMeasureClause measureClause = new DefineMeasureClauseR("Sales", "Total", sumFunc);

        DaxStatement defStmt = new DaxStatementR(List.of(measureClause),
                List.of(new EvaluateStatementR(IdentifierR.ofTable("Sales"), Optional.empty())));

        String result = unparser.unparseDaxStatement(defStmt);

        assertThat(result).isEqualTo("""
                DEFINE
                    MEASURE 'Sales'[Total] = SUM('Sales'[Amount])
                EVALUATE 'Sales'""");
    }

    @Test
    void testSeveralEvaluateStatements() {
        // CREATE: EVALUATE 'Sales' EVALUATE 'Product'
        DaxStatement stmt = new DaxStatementR(List.of(),
                List.of(new EvaluateStatementR(IdentifierR.ofTable("Sales"), Optional.empty()),
                        new EvaluateStatementR(IdentifierR.ofTable("Product"), Optional.empty())));

        String result = unparser.unparseDaxStatement(stmt);

        assertThat(result).isEqualTo("""
                EVALUATE 'Sales'
                EVALUATE 'Product'""");
    }

    @Test
    void testNumericLiteral() {
        String result = unparser.unparseDaxStatement(evaluate(new NumericLiteralR(new BigDecimal("42"))));

        assertThat(result).isEqualTo("EVALUATE 42");
    }

    @Test
    void testStringLiteralEscapesEmbeddedQuotes() {
        String result = unparser.unparseDaxStatement(evaluate(new StringLiteralR("He said \"hi\"")));

        assertThat(result).isEqualTo("EVALUATE \"He said \"\"hi\"\"\"");
    }

    @Test
    void testBinaryExpressionWithoutRedundantParentheses() {
        // CREATE: EVALUATE 10 + 20
        DaxExpression binExpr = new BinaryExpressionR(new NumericLiteralR(new BigDecimal("10")),
                BinaryExpression.BinaryOperator.ADD, new NumericLiteralR(new BigDecimal("20")));

        String result = unparser.unparseDaxStatement(evaluate(binExpr));

        assertThat(result).isEqualTo("EVALUATE 10 + 20");
    }

    @Test
    void testBinaryExpressionParenthesizesLowerPrecedenceOperand() {
        // CREATE: EVALUATE (1 + 2) * 3
        DaxExpression sum = new BinaryExpressionR(new NumericLiteralR(BigDecimal.ONE),
                BinaryExpression.BinaryOperator.ADD, new NumericLiteralR(new BigDecimal("2")));
        DaxExpression product = new BinaryExpressionR(sum, BinaryExpression.BinaryOperator.MULTIPLY,
                new NumericLiteralR(new BigDecimal("3")));

        String result = unparser.unparseDaxStatement(evaluate(product));

        assertThat(result).isEqualTo("EVALUATE (1 + 2) * 3");
    }

    @Test
    void testOrderByClause() {
        DaxExpression tableRef = IdentifierR.ofTable("Sales");
        OrderByItem orderItem = new OrderByItemR(IdentifierR.ofMeasure("Amount"),
                Optional.of(OrderByItem.SortDirection.DESC));
        OrderByClause orderBy = new OrderByClauseR(List.of(orderItem), Optional.empty());
        DaxStatement stmt = new DaxStatementR(List.of(),
                List.of(new EvaluateStatementR(tableRef, Optional.of(orderBy))));

        String result = unparser.unparseDaxStatement(stmt);

        assertThat(result).isEqualTo("""
                EVALUATE 'Sales'
                ORDER BY [Amount] DESC""");
    }

    @Test
    void testOrderByWithStartAtValues() {
        // CREATE: EVALUATE 'Sales' ORDER BY [Year] DESC, [Region] START AT 2024, @Region
        OrderByClause orderBy = new OrderByClauseR(
                List.of(new OrderByItemR(IdentifierR.ofMeasure("Year"), Optional.of(OrderByItem.SortDirection.DESC)),
                        new OrderByItemR(IdentifierR.ofMeasure("Region"), Optional.empty())),
                Optional.of(new StartAtClauseR(
                        List.of(new NumericLiteralR(new BigDecimal("2024")), new ParameterReferenceR("Region")))));
        DaxStatement stmt = new DaxStatementR(List.of(),
                List.of(new EvaluateStatementR(IdentifierR.ofTable("Sales"), Optional.of(orderBy))));

        String result = unparser.unparseDaxStatement(stmt);

        assertThat(result).isEqualTo("""
                EVALUATE 'Sales'
                ORDER BY [Year] DESC, [Region]
                START AT 2024, @Region""");
    }

    @Test
    void testParameterReferenceInExpression() {
        // CREATE: EVALUATE FILTER('Sales', 'Sales'[Year] = @Year)
        DaxExpression predicate = new BinaryExpressionR(IdentifierR.ofColumn("Sales", "Year"),
                BinaryExpression.BinaryOperator.EQUAL, new ParameterReferenceR("Year"));
        DaxExpression filter = new FunctionCallR("FILTER", List.of(IdentifierR.ofTable("Sales"), predicate));

        String result = unparser.unparseDaxStatement(evaluate(filter));

        assertThat(result).isEqualTo("EVALUATE FILTER('Sales', 'Sales'[Year] = @Year)");
    }

    @Test
    void testIdentifierQuotingIsEscaped() {
        // table name containing ', column name containing ]
        DaxExpression id = IdentifierR.ofColumn("My 'quoted' Table", "Col] name");

        String result = unparser.unparseDaxStatement(evaluate(id));

        assertThat(result).isEqualTo("EVALUATE 'My ''quoted'' Table'[Col]] name]");
    }

    @Test
    void testBareIdentifierStaysBare() {
        String result = unparser.unparseDaxStatement(evaluate(IdentifierR.ofBare("Sales")));

        assertThat(result).isEqualTo("EVALUATE Sales");
    }

    @Test
    void testDateTimeLiteralRendersDeterministicDaxLiteral() {
        String dateOnly = unparser
                .unparseDaxStatement(evaluate(new DateTimeLiteralR(LocalDateTime.of(2024, 1, 15, 0, 0))));
        String dateTime = unparser
                .unparseDaxStatement(evaluate(new DateTimeLiteralR(LocalDateTime.of(2024, 1, 15, 10, 30, 5))));

        assertThat(dateOnly).isEqualTo("EVALUATE dt\"2024-01-15\"");
        assertThat(dateTime).isEqualTo("EVALUATE dt\"2024-01-15 10:30:05\"");
    }

    @Test
    void testLetExpressionIsNotDropped() {
        // CREATE: EVALUATE VAR x = 1 VAR y = 2 RETURN [x] + [y]
        DaxExpression let = new LetExpressionR(
                List.of(new VariableDeclarationR("x", new NumericLiteralR(BigDecimal.ONE)),
                        new VariableDeclarationR("y", new NumericLiteralR(new BigDecimal("2")))),
                new BinaryExpressionR(IdentifierR.ofMeasure("x"), BinaryExpression.BinaryOperator.ADD,
                        IdentifierR.ofMeasure("y")));

        String result = unparser.unparseDaxStatement(evaluate(let));

        assertThat(result).isEqualTo("""
                EVALUATE VAR x = 1
                VAR y = 2
                RETURN [x] + [y]""");
    }

    @Test
    void testLambdaExpressionIsNotDropped() {
        DaxExpression lambda = new LambdaExpressionR(
                List.of(new ParameterDeclarationR("p", Optional.empty()),
                        new ParameterDeclarationR("q", Optional.of("TABLE"))),
                IdentifierR.ofMeasure("p"));

        String result = unparser.unparseDaxStatement(evaluate(lambda));

        assertThat(result).isEqualTo("EVALUATE (p, q : TABLE) => [p]");
    }

    @Test
    void testTableConstructorIsNotDropped() {
        // single-column rows are bare values, multi-column rows are (a, b)
        DaxExpression singleColumn = new TableConstructorR(
                List.of(new RowConstructorR(List.of(new NumericLiteralR(BigDecimal.ONE))),
                        new RowConstructorR(List.of(new NumericLiteralR(new BigDecimal("2"))))));
        DaxExpression multiColumn = new TableConstructorR(List.of(
                new RowConstructorR(List.of(new NumericLiteralR(BigDecimal.ONE), new StringLiteralR("a"))),
                new RowConstructorR(List.of(new NumericLiteralR(new BigDecimal("2")), new StringLiteralR("b")))));

        assertThat(unparser.unparseDaxStatement(evaluate(singleColumn))).isEqualTo("EVALUATE {1, 2}");
        assertThat(unparser.unparseDaxStatement(evaluate(multiColumn)))
                .isEqualTo("EVALUATE {(1, \"a\"), (2, \"b\")}");
    }
}
