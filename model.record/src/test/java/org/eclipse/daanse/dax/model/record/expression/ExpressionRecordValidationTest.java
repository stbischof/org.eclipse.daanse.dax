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
package org.eclipse.daanse.dax.model.record.expression;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.model.api.expression.Identifier;
import org.eclipse.daanse.dax.model.api.expression.ParameterDeclaration;
import org.eclipse.daanse.dax.model.api.expression.RowConstructor;
import org.eclipse.daanse.dax.model.api.expression.UnaryExpression.UnaryOperator;
import org.eclipse.daanse.dax.model.api.expression.VariableDeclaration;
import org.junit.jupiter.api.Test;

/**
 * Validation tests for the expression records: null rejection, empty-list
 * rejection and list immutability.
 */
class ExpressionRecordValidationTest {

    private static final DaxExpression EXPR = new StringLiteralR("x");

    @Test
    void literalsRejectNullValues() {
        assertThatNullPointerException().isThrownBy(() -> new StringLiteralR(null));
        assertThatNullPointerException().isThrownBy(() -> new NumericLiteralR(null));
        assertThatNullPointerException().isThrownBy(() -> new DateTimeLiteralR(null));
    }

    @Test
    void identifierRejectsNullAndEmptyParts() {
        assertThatNullPointerException().isThrownBy(() -> new IdentifierR(null));
        assertThatIllegalArgumentException().isThrownBy(() -> new IdentifierR(List.of()));
    }

    @Test
    void identifierCopiesPartsAndIsImmutable() {
        List<Identifier.Part> parts = new ArrayList<>();
        parts.add(Identifier.Part.table("Sales"));
        parts.add(Identifier.Part.bracketed("Amount"));

        IdentifierR identifier = new IdentifierR(parts);
        parts.add(Identifier.Part.bracketed("Extra"));

        assertThat(identifier.parts()).containsExactly("Sales", "Amount");
        assertThatThrownBy(() -> identifier.structuredParts().add(Identifier.Part.bare("More")))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void identifierFactoriesCarryTheWrittenForm() {
        assertThat(IdentifierR.ofTable("Sales").structuredParts())
                .containsExactly(Identifier.Part.table("Sales"));
        assertThat(IdentifierR.ofColumn("Sales", "Amount").structuredParts())
                .containsExactly(Identifier.Part.table("Sales"), Identifier.Part.bracketed("Amount"));
        assertThat(IdentifierR.ofMeasure("Total").structuredParts())
                .containsExactly(Identifier.Part.bracketed("Total"));
        assertThat(IdentifierR.ofBare("Sales").structuredParts())
                .containsExactly(Identifier.Part.bare("Sales"));
        assertThat(IdentifierR.ofColumn("Sales", "Amount").fullName()).isEqualTo("Sales[Amount]");
    }

    @Test
    void parameterReferenceRejectsBlankAndAtPrefixedNames() {
        assertThatNullPointerException().isThrownBy(() -> new ParameterReferenceR(null));
        assertThatIllegalArgumentException().isThrownBy(() -> new ParameterReferenceR(" "));
        assertThatIllegalArgumentException().isThrownBy(() -> new ParameterReferenceR("@p"));
        assertThat(new ParameterReferenceR("p").name()).isEqualTo("p");
    }

    @Test
    void functionCallCopiesArgumentsAndIsImmutable() {
        List<DaxExpression> arguments = new ArrayList<>();
        arguments.add(EXPR);

        FunctionCallR call = new FunctionCallR("SUM", arguments);
        arguments.add(EXPR);

        assertThat(call.arguments()).hasSize(1);
        assertThatThrownBy(() -> call.arguments().add(EXPR))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatNullPointerException().isThrownBy(() -> new FunctionCallR(null, List.of()));
        assertThatNullPointerException().isThrownBy(() -> new FunctionCallR("SUM", null));
    }

    @Test
    void unaryExpressionRejectsNulls() {
        assertThatNullPointerException().isThrownBy(() -> new UnaryExpressionR(null, EXPR));
        assertThatNullPointerException().isThrownBy(() -> new UnaryExpressionR(UnaryOperator.MINUS, null));
    }

    @Test
    void letExpressionCopiesDeclarationsAndIsImmutable() {
        List<VariableDeclaration> declarations = new ArrayList<>();
        declarations.add(new VariableDeclarationR("v", EXPR));

        LetExpressionR let = new LetExpressionR(declarations, EXPR);
        declarations.add(new VariableDeclarationR("w", EXPR));

        assertThat(let.variableDeclarations()).hasSize(1);
        assertThatThrownBy(() -> let.variableDeclarations().clear())
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatNullPointerException().isThrownBy(() -> new LetExpressionR(null, EXPR));
        assertThatNullPointerException().isThrownBy(() -> new LetExpressionR(declarations, null));
    }

    @Test
    void lambdaExpressionCopiesParametersAndIsImmutable() {
        List<ParameterDeclaration> parameters = new ArrayList<>();
        parameters.add(new ParameterDeclarationR("p", Optional.empty()));

        LambdaExpressionR lambda = new LambdaExpressionR(parameters, EXPR);
        parameters.add(new ParameterDeclarationR("q", Optional.empty()));

        assertThat(lambda.parameters()).hasSize(1);
        assertThatThrownBy(() -> lambda.parameters().clear())
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatNullPointerException().isThrownBy(() -> new LambdaExpressionR(null, EXPR));
        assertThatNullPointerException().isThrownBy(() -> new LambdaExpressionR(parameters, null));
    }

    @Test
    void tableAndRowConstructorCopyListsAndAreImmutable() {
        List<DaxExpression> columns = new ArrayList<>();
        columns.add(EXPR);
        RowConstructorR row = new RowConstructorR(columns);
        columns.add(EXPR);

        assertThat(row.columns()).hasSize(1);
        assertThatThrownBy(() -> row.columns().add(EXPR))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatNullPointerException().isThrownBy(() -> new RowConstructorR(null));

        List<RowConstructor> rows = new ArrayList<>();
        rows.add(row);
        TableConstructorR table = new TableConstructorR(rows);
        rows.add(row);

        assertThat(table.rows()).hasSize(1);
        assertThatThrownBy(() -> table.rows().add(row))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatNullPointerException().isThrownBy(() -> new TableConstructorR(null));
    }

    @Test
    void declarationsRejectNulls() {
        assertThatNullPointerException().isThrownBy(() -> new VariableDeclarationR(null, EXPR));
        assertThatNullPointerException().isThrownBy(() -> new VariableDeclarationR("v", null));
        assertThatNullPointerException().isThrownBy(() -> new ParameterDeclarationR(null, Optional.empty()));
        assertThatNullPointerException().isThrownBy(() -> new ParameterDeclarationR("p", null));
    }
}
