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
package org.eclipse.daanse.dax.model.record;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.eclipse.daanse.dax.model.api.DefineClause;
import org.eclipse.daanse.dax.model.api.OrderByItem;
import org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator;
import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.model.record.expression.ParameterReferenceR;
import org.eclipse.daanse.dax.model.record.expression.StringLiteralR;
import org.junit.jupiter.api.Test;

/**
 * Validation tests for the statement and clause records: null rejection and
 * list immutability.
 */
class RecordValidationTest {

    private static final DaxExpression EXPR = new StringLiteralR("x");

    @Test
    void defineMeasureClauseRejectsNulls() {
        assertThatNullPointerException().isThrownBy(() -> new DefineMeasureClauseR(null, "m", EXPR));
        assertThatNullPointerException().isThrownBy(() -> new DefineMeasureClauseR("t", null, EXPR));
        assertThatNullPointerException().isThrownBy(() -> new DefineMeasureClauseR("t", "m", null));
    }

    @Test
    void defineColumnClauseRejectsNulls() {
        assertThatNullPointerException().isThrownBy(() -> new DefineColumnClauseR(null, "c", EXPR));
        assertThatNullPointerException().isThrownBy(() -> new DefineColumnClauseR("t", null, EXPR));
        assertThatNullPointerException().isThrownBy(() -> new DefineColumnClauseR("t", "c", null));
    }

    @Test
    void defineTableClauseRejectsNulls() {
        assertThatNullPointerException().isThrownBy(() -> new DefineTableClauseR(null, EXPR));
        assertThatNullPointerException().isThrownBy(() -> new DefineTableClauseR("t", null));
    }

    @Test
    void defineVarClauseRejectsNulls() {
        assertThatNullPointerException().isThrownBy(() -> new DefineVarClauseR(null, EXPR));
        assertThatNullPointerException().isThrownBy(() -> new DefineVarClauseR("v", null));
    }

    @Test
    void binaryExpressionRejectsNulls() {
        assertThatNullPointerException().isThrownBy(() -> new BinaryExpressionR(null, BinaryOperator.ADD, EXPR));
        assertThatNullPointerException().isThrownBy(() -> new BinaryExpressionR(EXPR, null, EXPR));
        assertThatNullPointerException().isThrownBy(() -> new BinaryExpressionR(EXPR, BinaryOperator.ADD, null));
    }

    @Test
    void evaluateStatementRejectsNulls() {
        assertThatNullPointerException().isThrownBy(() -> new EvaluateStatementR(null, Optional.empty()));
        assertThatNullPointerException().isThrownBy(() -> new EvaluateStatementR(EXPR, null));
    }

    @Test
    void daxStatementCopiesClauseListAndIsImmutable() {
        List<DefineClause> clauses = new ArrayList<>();
        clauses.add(new DefineMeasureClauseR("t", "m", EXPR));
        EvaluateStatementR evaluate = new EvaluateStatementR(EXPR, Optional.empty());

        DaxStatementR statement = new DaxStatementR(clauses, List.of(evaluate));
        clauses.add(new DefineMeasureClauseR("t", "m2", EXPR));

        assertThat(statement.defineClauses()).hasSize(1);
        assertThat(statement.evaluateStatements()).hasSize(1);
        assertThatThrownBy(() -> statement.defineClauses().add(new DefineMeasureClauseR("t", "m3", EXPR)))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatNullPointerException().isThrownBy(() -> new DaxStatementR(null, List.of(evaluate)));
        assertThatNullPointerException().isThrownBy(() -> new DaxStatementR(clauses, null));
        assertThatThrownBy(() -> new DaxStatementR(clauses, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void daxStatementCarriesSeveralEvaluateStatementsWithoutDefine() {
        EvaluateStatementR first = new EvaluateStatementR(EXPR, Optional.empty());
        EvaluateStatementR second = new EvaluateStatementR(EXPR, Optional.empty());

        DaxStatementR statement = new DaxStatementR(List.of(), List.of(first, second));

        assertThat(statement.defineClauses()).isEmpty();
        assertThat(statement.evaluateStatements()).containsExactly(first, second);
    }

    @Test
    void orderByClauseCopiesItemListAndIsImmutable() {
        List<OrderByItem> items = new ArrayList<>();
        items.add(new OrderByItemR(EXPR, Optional.empty()));

        OrderByClauseR clause = new OrderByClauseR(items, Optional.empty());
        items.add(new OrderByItemR(EXPR, Optional.empty()));

        assertThat(clause.orderByItems()).hasSize(1);
        assertThatThrownBy(() -> clause.orderByItems().clear())
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatNullPointerException().isThrownBy(() -> new OrderByClauseR(null, Optional.empty()));
        assertThatNullPointerException().isThrownBy(() -> new OrderByClauseR(items, null));
        assertThatThrownBy(() -> new OrderByClauseR(List.of(), Optional.empty()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void orderByClauseRejectsMoreStartAtValuesThanItems() {
        List<OrderByItem> oneItem = List.of(new OrderByItemR(EXPR, Optional.empty()));
        StartAtClauseR oneValue = new StartAtClauseR(List.of(new StringLiteralR("a")));
        StartAtClauseR twoValues = new StartAtClauseR(
                List.of(new StringLiteralR("a"), new ParameterReferenceR("p")));

        assertThat(new OrderByClauseR(oneItem, Optional.of(oneValue)).startAtClause()).contains(oneValue);
        assertThatThrownBy(() -> new OrderByClauseR(oneItem, Optional.of(twoValues)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("more values");
    }

    @Test
    void startAtClauseCopiesValuesAndRejectsEmpty() {
        var values = new ArrayList<org.eclipse.daanse.dax.model.api.expression.StartAtValue>();
        values.add(new StringLiteralR("a"));

        StartAtClauseR clause = new StartAtClauseR(values);
        values.add(new ParameterReferenceR("p"));

        assertThat(clause.values()).hasSize(1);
        assertThatNullPointerException().isThrownBy(() -> new StartAtClauseR(null));
        assertThatThrownBy(() -> new StartAtClauseR(List.of())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void orderByItemRejectsNulls() {
        assertThatNullPointerException().isThrownBy(() -> new OrderByItemR(null, Optional.empty()));
        assertThatNullPointerException().isThrownBy(() -> new OrderByItemR(EXPR, null));
    }
}
