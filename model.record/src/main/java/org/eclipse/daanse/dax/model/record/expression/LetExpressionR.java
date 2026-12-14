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
import org.eclipse.daanse.dax.model.api.expression.LetExpression;
import org.eclipse.daanse.dax.model.api.expression.VariableDeclaration;

/**
 * Record implementation of {@link LetExpression}.
 *
 * @param variableDeclarations the list of variable declarations
 * @param returnExpression the return expression
 */
public record LetExpressionR(
    List<VariableDeclaration> variableDeclarations,
    DaxExpression returnExpression
) implements LetExpression {

    public LetExpressionR {
        Objects.requireNonNull(variableDeclarations, "variableDeclarations must not be null");
        Objects.requireNonNull(returnExpression, "returnExpression must not be null");
        variableDeclarations = List.copyOf(variableDeclarations);
    }
}
