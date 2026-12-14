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

import java.util.Optional;

/**
 * Represents a parameter declaration in a lambda expression.
 *
 * <pre>
 * Example:
 * Temperature_c : numeric
 * </pre>
 * <p>
 * This type is deliberately NOT part of the sealed {@link DaxExpression}
 * hierarchy: a parameter declaration is a binding that only occurs in the
 * parameter list of a {@link LambdaExpression} and is not itself evaluable as
 * an expression, so it must not appear where a {@code DaxExpression} is
 * expected.
 * </p>
 */
public interface ParameterDeclaration {

    /**
     * @return the parameter name
     */
    String name();

    /**
     * @return the parameter type name (e.g., "numeric", "table", "string")
     */
    Optional<String> typeName();
}
