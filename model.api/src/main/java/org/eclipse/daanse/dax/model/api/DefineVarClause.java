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
package org.eclipse.daanse.dax.model.api;

import org.eclipse.daanse.dax.model.api.expression.DaxExpression;

/**
 * A {@code VAR} definition inside a {@code DEFINE} block, binding a name to a
 * value for the whole query.
 *
 * <pre>
 * Example:
 * DEFINE VAR MinDate = MIN(Sales[Date])
 * </pre>
 */
public non-sealed interface DefineVarClause extends DefineClause {

    /**
     * @return the variable name
     */
    String name();

    /**
     * @return the variable value expression
     */
    DaxExpression expression();
}
