/*
 * Copyright (c) 2025 Contributors to the Eclipse Foundation.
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

import java.util.List;
import java.util.Objects;

import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.model.api.expression.LambdaExpression;
import org.eclipse.daanse.dax.model.api.expression.ParameterDeclaration;

/**
 * Record implementation of {@link LambdaExpression}.
 *
 * @param parameters the list of parameters
 * @param body the body expression
 */
public record LambdaExpressionR(
    List<ParameterDeclaration> parameters,
    DaxExpression body
) implements LambdaExpression {

    public LambdaExpressionR {
        Objects.requireNonNull(parameters, "parameters must not be null");
        Objects.requireNonNull(body, "body must not be null");
        parameters = List.copyOf(parameters);
    }
}
