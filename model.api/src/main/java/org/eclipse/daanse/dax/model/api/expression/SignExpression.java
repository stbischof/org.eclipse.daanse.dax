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
package org.eclipse.daanse.dax.model.api.expression;

/**
 * The sign of an expression, e.g. {@code -1} or {@code -[Amount]}. It binds looser than {@code ^} and tighter than
 * {@code *} and {@code /}: {@code -2 ^ 2} is {@code -(2 ^ 2)}.
 */
public non-sealed interface SignExpression extends DaxExpression {

    /** The two signs. */
    enum SignOperator {
        PLUS, MINUS
    }

    /** @return the sign */
    SignOperator operator();

    /** @return the expression the sign stands before */
    DaxExpression operand();
}
