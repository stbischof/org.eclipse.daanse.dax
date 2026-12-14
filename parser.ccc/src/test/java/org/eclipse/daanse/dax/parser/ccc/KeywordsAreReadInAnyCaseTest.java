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

import org.eclipse.daanse.dax.model.api.DaxStatement;
import org.eclipse.daanse.dax.model.api.expression.BooleanLiteral;
import org.eclipse.daanse.dax.model.api.expression.TableConstructor;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.junit.jupiter.api.Test;

/**
 * DAX reads its keywords in any case, as Analysis Services does ({@code evaluate row("x", 1)}); {@code TRUE} and
 * {@code FALSE} are the two truth values with or without parentheses.
 */
class KeywordsAreReadInAnyCaseTest {

    private static DaxStatement parse(String dax) throws DaxParserException {
        return new DaxParserWrapper(dax).parseDaxStatement();
    }

    @Test
    void aStatementInLowerCaseParses() throws DaxParserException {
        assertThat(parse("evaluate row(\"x\", 1)").evaluateStatements()).as("evaluate").hasSize(1);
        assertThat(parse("""
                define measure 'Sales'[Total] = 1 var v = 2
                Evaluate 'Sales' order by 'Sales'[Year] desc start at 2024""").evaluateStatements())
                .as("define, order by, start at").hasSize(1);
    }

    @Test
    void trueAndFalseAreTruthValuesInAnyCaseWithOrWithoutParentheses() throws DaxParserException {
        TableConstructor values = (TableConstructor) parse(
                "EVALUATE {TRUE, true(), True(), FALSE, false, FALSE()}").evaluateStatements().get(0)
                .tableExpression();

        assertThat(values.rows()).as("the truth values")
                .extracting(row -> ((BooleanLiteral) row.columns().get(0)).value())
                .containsExactly(true, true, true, false, false, false);
    }
}
