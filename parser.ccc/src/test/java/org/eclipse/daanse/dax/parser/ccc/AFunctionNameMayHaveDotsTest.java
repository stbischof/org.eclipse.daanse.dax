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

import org.eclipse.daanse.dax.model.api.expression.FunctionCall;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.junit.jupiter.api.Test;

/** A function's name may have dots, a part after a dot may start with a digit: {@code INFO.PARTITIONS()}, {@code T.INV.2T}. */
class AFunctionNameMayHaveDotsTest {

    private static FunctionCall call(String dax) throws DaxParserException {
        return (FunctionCall) new DaxParserWrapper(dax).parseExpression();
    }

    @Test
    void theDotsArePartOfTheName() throws DaxParserException {
        assertThat(call("INFO.PARTITIONS()").functionName()).isEqualTo("INFO.PARTITIONS");
        FunctionCall inverse = call("T.INV.2T(0.05, 10)");
        assertThat(inverse.functionName()).isEqualTo("T.INV.2T");
        assertThat(inverse.arguments()).as("its arguments").hasSize(2);
    }
}
