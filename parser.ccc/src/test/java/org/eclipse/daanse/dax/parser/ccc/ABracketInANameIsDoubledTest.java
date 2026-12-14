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

import org.eclipse.daanse.dax.model.api.expression.Identifier;
import org.eclipse.daanse.dax.model.api.expression.Scalar;
import org.eclipse.daanse.dax.model.api.expression.TableConstructor;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.junit.jupiter.api.Test;

/** A closing bracket in a column name is written twice, {@code [Col]] name]}, as a quote in a table name is. */
class ABracketInANameIsDoubledTest {

    @Test
    void theDoubledBracketIsOneBracketOfTheName() throws DaxParserException {
        TableConstructor table = (TableConstructor) new DaxParserWrapper("EVALUATE {'Sales'[Col]] name]}")
                .parseDaxStatement().evaluateStatements().get(0).tableExpression();
        Identifier column = (Identifier) table.rows().get(0).columns().get(0);

        assertThat(((Scalar) column.parts().get(1)).name()).as("the column's name").isEqualTo("Col] name");
    }
}
