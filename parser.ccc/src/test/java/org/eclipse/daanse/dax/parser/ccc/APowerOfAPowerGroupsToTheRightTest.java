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
package org.eclipse.daanse.dax.parser.ccc;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.eclipse.daanse.dax.model.api.expression.ArithmeticExpression;
import org.eclipse.daanse.dax.model.api.expression.ArithmeticExpression.ArithmeticOperator;
import org.eclipse.daanse.dax.model.api.expression.NumericLiteral;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.junit.jupiter.api.Test;

/** {@code ^} groups to the right: Analysis Services answers {@code 2 ^ 3 ^ 2} with 512, {@code 2 ^ (3 ^ 2)}. */
class APowerOfAPowerGroupsToTheRightTest {

    @Test
    void theExponentIsThePowerOnItsRight() throws DaxParserException {
        ArithmeticExpression power = (ArithmeticExpression) new DaxParserWrapper("2 ^ 3 ^ 2").parseExpression();

        assertThat(((NumericLiteral) power.left()).value()).as("the base").isEqualTo(new BigDecimal("2"));
        assertThat(power.right()).as("the exponent").isInstanceOfSatisfying(ArithmeticExpression.class,
                exponent -> assertThat(exponent.operator()).isEqualTo(ArithmeticOperator.POWER));
    }
}
