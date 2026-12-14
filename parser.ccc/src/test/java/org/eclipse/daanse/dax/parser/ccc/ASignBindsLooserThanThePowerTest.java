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
import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.model.api.expression.NumericLiteral;
import org.eclipse.daanse.dax.model.api.expression.SignExpression;
import org.eclipse.daanse.dax.model.api.expression.SignExpression.SignOperator;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.junit.jupiter.api.Test;

/**
 * A leading {@code -} or {@code +} is the sign of what follows. As the DAX operator table orders them it binds looser
 * than {@code ^} and tighter than {@code *} and {@code /}: {@code -2 ^ 2} is {@code -(2 ^ 2)}, {@code -2 * 3} is
 * {@code (-2) * 3}.
 */
class ASignBindsLooserThanThePowerTest {

    private static DaxExpression parse(String dax) throws DaxParserException {
        return new DaxParserWrapper(dax).parseExpression();
    }

    @Test
    void aNegativeNumberIsTheSignOfTheNumber() throws DaxParserException {
        SignExpression minusOne = (SignExpression) parse("-1");

        assertThat(minusOne.operator()).as("the sign").isEqualTo(SignOperator.MINUS);
        assertThat(((NumericLiteral) minusOne.operand()).value()).as("the number").isEqualTo(BigDecimal.ONE);
    }

    @Test
    void theSignTakesThePower() throws DaxParserException {
        SignExpression sign = (SignExpression) parse("-2 ^ 2");

        assertThat(sign.operand()).as("what the sign stands before").isInstanceOfSatisfying(
                ArithmeticExpression.class, power -> assertThat(power.operator()).isEqualTo(ArithmeticOperator.POWER));
    }

    @Test
    void theProductTakesTheSign() throws DaxParserException {
        ArithmeticExpression product = (ArithmeticExpression) parse("-2 * 3");

        assertThat(product.operator()).as("the operator").isEqualTo(ArithmeticOperator.MULTIPLY);
        assertThat(product.left()).as("the left operand").isInstanceOf(SignExpression.class);
    }

    @Test
    void aPowerTakesASignedExponentAndSignsStack() throws DaxParserException {
        ArithmeticExpression power = (ArithmeticExpression) parse("2 ^ -1");
        SignExpression twice = (SignExpression) parse("- -1");

        assertThat(power.right()).as("the exponent").isInstanceOf(SignExpression.class);
        assertThat(twice.operand()).as("the inner sign").isInstanceOf(SignExpression.class);
        assertThat(((SignExpression) parse("+1")).operator()).as("a plus sign").isEqualTo(SignOperator.PLUS);
    }
}
