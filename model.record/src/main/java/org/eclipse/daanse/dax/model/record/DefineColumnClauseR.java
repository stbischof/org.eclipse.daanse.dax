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
package org.eclipse.daanse.dax.model.record;

import java.util.Objects;

import org.eclipse.daanse.dax.model.api.DefineColumnClause;
import org.eclipse.daanse.dax.model.api.expression.DaxExpression;

/**
 * Record implementation of {@link DefineColumnClause}.
 *
 * @param tableName the name of the table the calculated column belongs to
 * @param columnName the name of the calculated column
 * @param expression the column expression
 */
public record DefineColumnClauseR(String tableName, String columnName, DaxExpression expression)
        implements DefineColumnClause {

    public DefineColumnClauseR {
        Objects.requireNonNull(tableName, "tableName must not be null");
        Objects.requireNonNull(columnName, "columnName must not be null");
        Objects.requireNonNull(expression, "expression must not be null");
    }
}
