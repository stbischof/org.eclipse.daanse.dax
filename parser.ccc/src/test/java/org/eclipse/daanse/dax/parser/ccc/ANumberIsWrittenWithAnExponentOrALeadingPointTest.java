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

import org.eclipse.daanse.dax.model.api.expression.NumericLiteral;
import org.eclipse.daanse.dax.model.api.expression.TableConstructor;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.junit.jupiter.api.Test;

/** A number may carry an exponent, {@code 1.5e-3} or {@code 2E3}, and may start with its point, {@code .5}. */
class ANumberIsWrittenWithAnExponentOrALeadingPointTest {

    @Test
    void theNumbersHaveTheirValues() throws DaxParserException {
        TableConstructor table = (TableConstructor) new DaxParserWrapper("EVALUATE {1.5e-3, 2E3, .5, 7E+1}")
                .parseDaxStatement().evaluateStatements().get(0).tableExpression();

        assertThat(table.rows()).as("the values").extracting(row -> ((NumericLiteral) row.columns().get(0)).value())
                .usingElementComparator(BigDecimal::compareTo).containsExactly(new BigDecimal("0.0015"),
                        new BigDecimal("2000"), new BigDecimal("0.5"), new BigDecimal("70"));
    }
}
