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

import org.eclipse.daanse.dax.model.api.expression.Entity;
import org.eclipse.daanse.dax.model.api.expression.Identifier;
import org.eclipse.daanse.dax.model.api.expression.Scalar;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.junit.jupiter.api.Test;

/** A table whose name needs no quotes may stand without them before a column: {@code Sales[Amount]}. */
class ATableNamedWithoutQuotesTest {

    @Test
    void theColumnOfATableWithoutQuotesIsTheSameAsWithThem() throws DaxParserException {
        Identifier column = (Identifier) new DaxParserWrapper("Sales[Amount]").parseExpression();

        assertThat(((Entity) column.parts().get(0)).name()).as("the table").isEqualTo("Sales");
        assertThat(((Scalar) column.parts().get(1)).name()).as("the column").isEqualTo("Amount");
        assertThat(new DaxParserWrapper("EVALUATE FILTER(Sales, Sales[Amount] > 1)").parseDaxStatement()
                .evaluateStatements()).as("in a statement").hasSize(1);
    }
}
