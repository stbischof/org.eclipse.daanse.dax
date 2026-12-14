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
import org.eclipse.daanse.dax.model.api.expression.NotExpression;

/**
 * Record implementation of {@link NotExpression}.
 *
 * @param operand
 *            the expression negated
 */
public record NotExpressionR(DaxExpression operand) implements NotExpression {

    public NotExpressionR {
        Objects.requireNonNull(operand, "operand must not be null");
    }
}
