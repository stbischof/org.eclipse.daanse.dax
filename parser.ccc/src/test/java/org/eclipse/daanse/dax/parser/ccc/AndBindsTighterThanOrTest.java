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

import org.eclipse.daanse.dax.model.api.expression.LogicalExpression;
import org.eclipse.daanse.dax.model.api.expression.LogicalExpression.LogicalOperator;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.junit.jupiter.api.Test;

/** {@code &&} binds tighter than {@code ||}: Analysis Services answers {@code TRUE() || FALSE() && FALSE()} with TRUE. */
class AndBindsTighterThanOrTest {

    @Test
    void anOrOfAnAnd() throws DaxParserException {
        LogicalExpression or = (LogicalExpression) new DaxParserWrapper("TRUE() || FALSE() && FALSE()")
                .parseExpression();

        assertThat(or.operator()).as("the outer operator").isEqualTo(LogicalOperator.OR);
        assertThat(((LogicalExpression) or.right()).operator()).as("the inner operator").isEqualTo(LogicalOperator.AND);
    }

    @Test
    void anAndBeforeAnOrStaysTheLeftOperand() throws DaxParserException {
        LogicalExpression or = (LogicalExpression) new DaxParserWrapper("1 && 0 || 1").parseExpression();

        assertThat(or.operator()).as("the outer operator").isEqualTo(LogicalOperator.OR);
        assertThat(((LogicalExpression) or.left()).operator()).as("the left operand").isEqualTo(LogicalOperator.AND);
    }
}
