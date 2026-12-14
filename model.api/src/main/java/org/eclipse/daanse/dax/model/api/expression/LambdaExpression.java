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

import java.util.List;

/**
 * Represents a lambda expression (anonymous function).
 *
 * <pre>
 * Examples:
 * (x : numeric) => x * 2
 * (date_table: table) => CALCULATETABLE(date_table)
 * </pre>
 */
public non-sealed interface LambdaExpression extends DaxExpression {

    /**
     * @return the list of parameters
     */
    List<ParameterDeclaration> parameters();

    /**
     * @return the body expression
     */
    DaxExpression body();
}
