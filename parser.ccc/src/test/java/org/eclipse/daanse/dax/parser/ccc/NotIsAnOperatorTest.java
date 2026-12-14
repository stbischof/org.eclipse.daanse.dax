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

import org.eclipse.daanse.dax.model.api.expression.BooleanExpression;
import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.model.api.expression.LogicalExpression;
import org.eclipse.daanse.dax.model.api.expression.NotExpression;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.junit.jupiter.api.Test;

/**
 * {@code NOT} is an operator, as Analysis Services answers {@code NOT TRUE()}: it binds looser than a comparison and
 * tighter than {@code &&}; written as a function, {@code NOT(x)}, it is the same operator before a parenthesized value.
 */
class NotIsAnOperatorTest {

    private static DaxExpression parse(String dax) throws DaxParserException {
        return new DaxParserWrapper(dax).parseExpression();
    }

    @Test
    void notBeforeAValue() throws DaxParserException {
        assertThat(parse("NOT TRUE()")).isInstanceOf(NotExpression.class);
        assertThat(parse("not(TRUE())")).as("the function form").isInstanceOf(NotExpression.class);
    }

    @Test
    void notTakesTheComparisonAndTheAndTakesTheNot() throws DaxParserException {
        NotExpression not = (NotExpression) parse("NOT 'Sales'[Region] IN {\"North\"}");
        LogicalExpression and = (LogicalExpression) parse("TRUE() && NOT FALSE()");

        assertThat(not.operand()).as("what NOT stands before").isInstanceOf(BooleanExpression.class);
        assertThat(and.right()).as("the right operand of &&").isInstanceOf(NotExpression.class);
    }

    @Test
    void notWithoutAValueOrWithTwoIsASyntaxError() {
        assertThatExceptionOfType(DaxParserException.class).as("NOT()").isThrownBy(() -> parse("NOT()"));
        assertThatExceptionOfType(DaxParserException.class).as("NOT(TRUE, FALSE)")
                .isThrownBy(() -> parse("NOT(TRUE, FALSE)"));
    }
}
