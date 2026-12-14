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
 * A {@code TABLE} definition inside a {@code DEFINE} block, adding a
 * query-scoped table.
 *
 * <pre>
 * Example:
 * DEFINE TABLE FilteredSales = FILTER(Sales, Sales[Amount] &gt; 100)
 * </pre>
 */
public non-sealed interface DefineTableClause extends DefineClause {

    /**
     * @return the name of the defined table
     */
    String name();

    /**
     * @return the table expression
     */
    DaxExpression expression();
}
