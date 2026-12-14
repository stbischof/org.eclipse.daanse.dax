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

import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.model.api.expression.NotExpression;
import org.junit.jupiter.api.Test;

class NotExpressionRTest {

    @Test
    void exposesTheOperandAndEqualsByIt() {
        DaxExpression done = new BooleanLiteralR(true);

        NotExpressionR not = new NotExpressionR(done);

        assertThat(not).isInstanceOf(NotExpression.class).isInstanceOf(DaxExpression.class);
        assertThat(not.operand()).isSameAs(done);
        assertThat(not).isEqualTo(new NotExpressionR(new BooleanLiteralR(true)))
                .hasSameHashCodeAs(new NotExpressionR(new BooleanLiteralR(true)))
                .isNotEqualTo(new NotExpressionR(new BooleanLiteralR(false)));
    }

    @Test
    void rejectsANullOperand() {
        assertThatNullPointerException().isThrownBy(() -> new NotExpressionR(null));
    }
}
