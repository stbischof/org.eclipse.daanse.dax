/*
 * Copyright (c) 2026 Contributors to the Eclipse Foundation.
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
package org.eclipse.daanse.dax.parser.ccc.corpus;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.eclipse.daanse.dax.model.api.DaxStatement;
import org.eclipse.daanse.dax.model.api.DefineColumnClause;
import org.eclipse.daanse.dax.model.api.DefineMeasureClause;
import org.eclipse.daanse.dax.model.api.DefineTableClause;
import org.eclipse.daanse.dax.model.api.DefineVarClause;
import org.eclipse.daanse.dax.model.api.EvaluateStatement;
import org.eclipse.daanse.dax.model.api.OrderByClause;
import org.eclipse.daanse.dax.model.api.OrderByItem;
import org.eclipse.daanse.dax.model.api.StartAtClause;
import org.eclipse.daanse.dax.model.api.expression.BinaryExpression;
import org.eclipse.daanse.dax.model.api.expression.FunctionCall;
import org.eclipse.daanse.dax.model.api.expression.Identifier;
import org.eclipse.daanse.dax.model.api.expression.LetExpression;
import org.eclipse.daanse.dax.model.api.expression.NumericLiteral;
import org.eclipse.daanse.dax.model.api.expression.ParameterReference;
import org.eclipse.daanse.dax.model.api.expression.StringLiteral;
import org.eclipse.daanse.dax.model.api.expression.TableConstructor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Tier 1 of the committed DAX corpus: constructs that downstream consumers
 * (transform.mdx, engine.core) rely on. Every file gets full structural AST
 * assertions plus the unparse fixpoint check (unparse -&gt; re-parse -&gt;
 * unparse must reproduce the first unparse exactly).
 * <p>
 * A guard test keeps the assertion registry and the corpus directory in
 * sync, so files cannot silently rot.
 * </p>
 */
class Tier1CorpusTest {

    private static final Map<String, Consumer<DaxStatement>> ASSERTIONS = Map.ofEntries(
            Map.entry("01-evaluate-table.dax", stmt -> {
                assertThat(stmt.defineClauses()).isEmpty();
                Identifier table = (Identifier) soleEvaluate(stmt).tableExpression();
                assertThat(table.structuredParts())
                        .containsExactly(Identifier.Part.table("Sales"));
            }),
            Map.entry("02-evaluate-bare-table.dax", stmt -> {
                Identifier table = (Identifier) soleEvaluate(stmt).tableExpression();
                assertThat(table.structuredParts())
                        .containsExactly(Identifier.Part.bare("Sales"));
            }),
            Map.entry("03-filter-comparison.dax", stmt -> {
                FunctionCall filter = (FunctionCall) soleEvaluate(stmt).tableExpression();
                assertThat(filter.functionName()).isEqualTo("FILTER");
                assertThat(filter.arguments()).hasSize(2);
                BinaryExpression and = (BinaryExpression) filter.arguments().get(1);
                assertThat(and.operator()).isEqualTo(BinaryExpression.BinaryOperator.AND);
                BinaryExpression greater = (BinaryExpression) and.left();
                assertThat(greater.operator()).isEqualTo(BinaryExpression.BinaryOperator.GREATER_THAN);
                BinaryExpression notEqual = (BinaryExpression) and.right();
                assertThat(notEqual.operator()).isEqualTo(BinaryExpression.BinaryOperator.NOT_EQUAL);
                assertThat(((StringLiteral) notEqual.right()).value()).isEqualTo("North");
            }),
            Map.entry("04-define-measure-summarizecolumns.dax", stmt -> {
                assertThat(stmt.defineClauses()).hasSize(1);
                DefineMeasureClause measure = (DefineMeasureClause) stmt.defineClauses().get(0);
                assertThat(measure.tableName()).isEqualTo("Sales");
                assertThat(measure.measureName()).isEqualTo("Total");
                FunctionCall summarize = (FunctionCall) soleEvaluate(stmt).tableExpression();
                assertThat(summarize.functionName()).isEqualTo("SUMMARIZECOLUMNS");
                assertThat(summarize.arguments()).hasSize(3);
                Identifier measureRef = (Identifier) summarize.arguments().get(2);
                assertThat(measureRef.structuredParts())
                        .containsExactly(Identifier.Part.bracketed("Total"));
            }),
            Map.entry("05-addcolumns.dax", stmt -> {
                FunctionCall addColumns = (FunctionCall) soleEvaluate(stmt).tableExpression();
                assertThat(addColumns.functionName()).isEqualTo("ADDCOLUMNS");
                assertThat(addColumns.arguments()).hasSize(3);
                assertThat(((FunctionCall) addColumns.arguments().get(2)).functionName()).isEqualTo("CALCULATE");
            }),
            Map.entry("06-selectcolumns-related.dax", stmt -> {
                FunctionCall selectColumns = (FunctionCall) soleEvaluate(stmt).tableExpression();
                assertThat(selectColumns.functionName()).isEqualTo("SELECTCOLUMNS");
                assertThat(selectColumns.arguments()).hasSize(5);
                assertThat(((FunctionCall) selectColumns.arguments().get(2)).functionName()).isEqualTo("RELATED");
            }),
            Map.entry("07-topn-desc.dax", stmt -> {
                FunctionCall topN = (FunctionCall) soleEvaluate(stmt).tableExpression();
                assertThat(topN.functionName()).isEqualTo("TOPN");
                assertThat(topN.arguments()).hasSize(4);
                Identifier order = (Identifier) topN.arguments().get(3);
                assertThat(order.structuredParts()).containsExactly(Identifier.Part.bare("DESC"));
            }),
            Map.entry("08-order-by-multi.dax", stmt -> {
                OrderByClause orderBy = soleEvaluate(stmt).orderByClause().orElseThrow();
                assertThat(orderBy.orderByItems()).hasSize(2);
                assertThat(orderBy.orderByItems().get(0).sortDirection())
                        .contains(OrderByItem.SortDirection.DESC);
                assertThat(orderBy.orderByItems().get(1).sortDirection())
                        .contains(OrderByItem.SortDirection.ASC);
                assertThat(orderBy.startAtClause()).isEmpty();
            }),
            Map.entry("09-start-at-values.dax", stmt -> {
                OrderByClause orderBy = soleEvaluate(stmt).orderByClause().orElseThrow();
                assertThat(orderBy.orderByItems()).hasSize(2);
                StartAtClause startAt = orderBy.startAtClause().orElseThrow();
                assertThat(startAt.values()).hasSize(2);
                assertThat(((NumericLiteral) startAt.values().get(0)).value())
                        .isEqualByComparingTo(new BigDecimal("2024"));
                assertThat(((StringLiteral) startAt.values().get(1)).value()).isEqualTo("West");
            }),
            Map.entry("10-start-at-parameter.dax", stmt -> {
                StartAtClause startAt = soleEvaluate(stmt).orderByClause().orElseThrow()
                        .startAtClause().orElseThrow();
                assertThat(startAt.values()).hasSize(1);
                assertThat(((ParameterReference) startAt.values().get(0)).name()).isEqualTo("StartYear");
            }),
            Map.entry("11-define-all-clauses.dax", stmt -> {
                assertThat(stmt.defineClauses()).hasSize(4);
                assertThat(stmt.defineClauses().get(0)).isInstanceOf(DefineMeasureClause.class);
                DefineVarClause var = (DefineVarClause) stmt.defineClauses().get(1);
                assertThat(var.name()).isEqualTo("Threshold");
                DefineTableClause table = (DefineTableClause) stmt.defineClauses().get(2);
                assertThat(table.name()).isEqualTo("FilteredSales");
                DefineColumnClause column = (DefineColumnClause) stmt.defineClauses().get(3);
                assertThat(column.tableName()).isEqualTo("Sales");
                assertThat(column.columnName()).isEqualTo("Profit");
                Identifier evaluated = (Identifier) soleEvaluate(stmt).tableExpression();
                assertThat(evaluated.structuredParts())
                        .containsExactly(Identifier.Part.bare("FilteredSales"));
            }),
            Map.entry("12-calculate-datesytd.dax", stmt -> {
                DefineMeasureClause measure = (DefineMeasureClause) stmt.defineClauses().get(0);
                assertThat(measure.measureName()).isEqualTo("YTD");
                FunctionCall calculate = (FunctionCall) measure.expression();
                assertThat(calculate.functionName()).isEqualTo("CALCULATE");
                FunctionCall datesYtd = (FunctionCall) calculate.arguments().get(1);
                assertThat(datesYtd.functionName()).isEqualTo("DATESYTD");
                assertThat(((Identifier) datesYtd.arguments().get(0)).parts())
                        .containsExactly("Date", "Date");
            }),
            Map.entry("13-in-list.dax", stmt -> {
                FunctionCall filter = (FunctionCall) soleEvaluate(stmt).tableExpression();
                BinaryExpression in = (BinaryExpression) filter.arguments().get(1);
                assertThat(in.operator()).isEqualTo(BinaryExpression.BinaryOperator.IN);
                TableConstructor list = (TableConstructor) in.right();
                assertThat(list.rows()).hasSize(2);
            }),
            Map.entry("14-var-return.dax", stmt -> {
                LetExpression let = (LetExpression) soleEvaluate(stmt).tableExpression();
                assertThat(let.variableDeclarations()).hasSize(1);
                assertThat(let.variableDeclarations().get(0).name()).isEqualTo("t");
                Identifier result = (Identifier) let.returnExpression();
                assertThat(result.structuredParts()).containsExactly(Identifier.Part.bare("t"));
            }),
            Map.entry("15-multi-evaluate-define.dax", stmt -> {
                assertThat(stmt.defineClauses()).hasSize(1);
                assertThat(stmt.evaluateStatements()).hasSize(2);
                for (EvaluateStatement evaluate : stmt.evaluateStatements()) {
                    assertThat(((FunctionCall) evaluate.tableExpression()).functionName())
                            .isEqualTo("SUMMARIZECOLUMNS");
                }
            }));

    static Stream<Path> corpusFiles() {
        return CorpusSupport.corpusFiles("tier1");
    }

    @ParameterizedTest
    @MethodSource("corpusFiles")
    void parsesWithExpectedAstAndUnparseFixpoint(Path file) throws Exception {
        Consumer<DaxStatement> assertion = ASSERTIONS.get(file.getFileName().toString());
        assertThat(assertion).as("registered assertion for %s", file).isNotNull();

        DaxStatement statement = CorpusSupport.parse(CorpusSupport.read(file));
        assertion.accept(statement);

        String firstUnparsed = CorpusSupport.UNPARSER.unparseDaxStatement(statement);
        DaxStatement reparsed = CorpusSupport.parse(firstUnparsed);
        assertion.accept(reparsed);
        String secondUnparsed = CorpusSupport.UNPARSER.unparseDaxStatement(reparsed);

        assertThat(secondUnparsed)
                .as("unparse fixpoint for %s", file)
                .isEqualTo(firstUnparsed);
    }

    @Test
    void everyRegisteredAssertionHasACorpusFile() {
        assertThat(corpusFiles().map(path -> path.getFileName().toString()))
                .containsExactlyInAnyOrderElementsOf(ASSERTIONS.keySet());
    }

    private static EvaluateStatement soleEvaluate(DaxStatement statement) {
        assertThat(statement.evaluateStatements()).hasSize(1);
        return statement.evaluateStatements().get(0);
    }
}
