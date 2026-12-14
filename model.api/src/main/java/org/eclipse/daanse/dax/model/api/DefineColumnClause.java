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
 * A {@code COLUMN} definition inside a {@code DEFINE} block, adding a
 * query-scoped calculated column to an existing table.
 *
 * <pre>
 * Example:
 * DEFINE COLUMN Sales[Margin] = Sales[Amount] - Sales[Cost]
 * </pre>
 */
public non-sealed interface DefineColumnClause extends DefineClause {

    /**
     * @return the name of the table the calculated column is added to
     */
    String tableName();

    /**
     * @return the name of the calculated column
     */
    String columnName();

    /**
     * @return the column expression, evaluated in row context
     */
    DaxExpression expression();
}
