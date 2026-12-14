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
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import org.eclipse.daanse.dax.model.api.expression.ArithmeticExpression;
import org.eclipse.daanse.dax.model.api.expression.ArithmeticExpression.ArithmeticOperator;
import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.junit.jupiter.api.Test;

/**
 * Block comments nest: Analysis Services answers
 * {@code 1 /* a /* b *}{@code / c *}{@code / + 1} with 2.
 */
class ABlockCommentMayHoldABlockCommentTest {

    private static DaxExpression parse(String dax) throws DaxParserException {
        return new DaxParserWrapper(dax).parseExpression();
    }

    @Test
    void theCommentEndsWhereItsOwnEndIs() throws DaxParserException {
        assertThat(parse("1 /* outer /* inner */ still outer */ + 1")).isInstanceOfSatisfying(
                ArithmeticExpression.class, sum -> assertThat(sum.operator()).isEqualTo(ArithmeticOperator.ADD));
        assertThat(parse("1 /* a /* b /* c */ */ */ + 1")).as("three deep").isInstanceOf(ArithmeticExpression.class);
        assertThat(parse("1 /**/ + /* * / */ 1")).as("flat ones").isInstanceOf(ArithmeticExpression.class);
    }

    @Test
    void anOpenOuterCommentIsASyntaxError() {
        assertThatExceptionOfType(DaxParserException.class).isThrownBy(() -> parse("1 /* a /* b */ + 1"));
    }

    @Test
    void insideAStringItIsNoComment() throws DaxParserException {
        assertThat(parse("\"/* x\" & \"*/\"")).isNotNull();
    }
}
