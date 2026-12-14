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
package org.eclipse.daanse.dax.model.api.expression;

/**
 * Represents a variable declaration within a LET expression.
 *
 * <pre>
 * Example:
 * VAR myVariable = 42
 * </pre>
 * <p>
 * This type is deliberately NOT part of the sealed {@link DaxExpression}
 * hierarchy: a {@code VAR} declaration is a binding that only occurs inside a
 * {@link LetExpression} and is not itself evaluable as an expression, so it
 * must not appear where a {@code DaxExpression} is expected.
 * </p>
 */
public interface VariableDeclaration {

    /**
     * @return the variable name
     */
    String name();

    /**
     * @return the variable value expression
     */
    DaxExpression expression();
}
