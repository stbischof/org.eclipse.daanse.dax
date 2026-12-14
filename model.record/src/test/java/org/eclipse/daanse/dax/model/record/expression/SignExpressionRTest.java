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
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.math.BigDecimal;

import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.model.api.expression.SignExpression;
import org.eclipse.daanse.dax.model.api.expression.SignExpression.SignOperator;
import org.junit.jupiter.api.Test;

class SignExpressionRTest {

    @Test
    void exposesTheSignAndTheOperand() {
        DaxExpression one = new NumericLiteralR(BigDecimal.ONE);

        SignExpressionR minusOne = new SignExpressionR(SignOperator.MINUS, one);

        assertThat(minusOne).isInstanceOf(SignExpression.class).isInstanceOf(DaxExpression.class);
        assertThat(minusOne.operator()).isEqualTo(SignOperator.MINUS);
        assertThat(minusOne.operand()).isSameAs(one);
    }

    @Test
    void rejectsANullSignOrOperand() {
        assertThatNullPointerException().isThrownBy(() -> new SignExpressionR(null, new NumericLiteralR(BigDecimal.ONE)));
        assertThatNullPointerException().isThrownBy(() -> new SignExpressionR(SignOperator.MINUS, null));
    }

    @Test
    void signsOfEqualOperandsAreEqualAndOfOtherSignsNot() {
        SignExpressionR a = new SignExpressionR(SignOperator.MINUS, new NumericLiteralR(BigDecimal.TEN));

        assertThat(a).isEqualTo(new SignExpressionR(SignOperator.MINUS, new NumericLiteralR(BigDecimal.TEN)))
                .hasSameHashCodeAs(new SignExpressionR(SignOperator.MINUS, new NumericLiteralR(BigDecimal.TEN)))
                .isNotEqualTo(new SignExpressionR(SignOperator.PLUS, new NumericLiteralR(BigDecimal.TEN)));
    }
}
