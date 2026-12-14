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
package org.eclipse.daanse.dax.model.record.expression;

import java.util.Objects;

import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.model.api.expression.SignExpression;
import org.eclipse.daanse.dax.model.api.expression.SignExpression.SignOperator;

/**
 * Record implementation of {@link SignExpression}.
 *
 * @param operator
 *            the sign
 * @param operand
 *            the expression the sign stands before
 */
public record SignExpressionR(SignOperator operator, DaxExpression operand) implements SignExpression {

    public SignExpressionR {
        Objects.requireNonNull(operator, "operator must not be null");
        Objects.requireNonNull(operand, "operand must not be null");
    }
}
