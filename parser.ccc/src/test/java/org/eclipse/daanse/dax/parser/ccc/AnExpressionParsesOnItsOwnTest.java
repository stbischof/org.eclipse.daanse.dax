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

import org.eclipse.daanse.dax.model.api.expression.ArithmeticExpression;
import org.eclipse.daanse.dax.model.api.expression.Identifier;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.junit.jupiter.api.Test;

/** {@code parseExpression} gives the expression the whole input is, not the end of the input after it. */
class AnExpressionParsesOnItsOwnTest {

    @Test
    void aSumIsAnArithmeticExpression() throws DaxParserException {
        assertThat(new DaxParserWrapper("1 + 2").parseExpression()).as("1 + 2")
                .isInstanceOf(ArithmeticExpression.class);
    }

    @Test
    void aColumnIsAnIdentifier() throws DaxParserException {
        assertThat(new DaxParserWrapper("'Sales'[Status]").parseExpression()).as("'Sales'[Status]")
                .isInstanceOf(Identifier.class);
    }
}
