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
package org.eclipse.daanse.dax.model.record;

import java.util.Objects;

import org.eclipse.daanse.dax.model.api.DefineMeasureClause;
import org.eclipse.daanse.dax.model.api.expression.DaxExpression;

/**
 * Record implementation of {@link DefineMeasureClause}.
 *
 * @param tableName the home table of the measure; DAX mandates the
 *        {@code 'Table'[Name]} form
 * @param measureName the bare measure name, without brackets or table prefix
 * @param expression the measure expression
 */
public record DefineMeasureClauseR(String tableName, String measureName, DaxExpression expression)
    implements DefineMeasureClause {

    public DefineMeasureClauseR {
        Objects.requireNonNull(tableName, "tableName must not be null");
        Objects.requireNonNull(measureName, "measureName must not be null");
        Objects.requireNonNull(expression, "expression must not be null");
    }
}
