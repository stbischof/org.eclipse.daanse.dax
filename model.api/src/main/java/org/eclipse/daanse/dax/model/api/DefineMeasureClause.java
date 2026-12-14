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
 * A {@code MEASURE} definition inside a {@code DEFINE} block, adding a
 * query-scoped measure. DAX requires the two-part {@code 'Table'[Name]} form:
 * the home table is mandatory.
 *
 * <pre>
 * Example:
 * DEFINE MEASURE Sales[Total] = SUM(Sales[Amount])
 * </pre>
 */
public non-sealed interface DefineMeasureClause extends DefineClause {

    /**
     * @return the home table of the measure ({@code Sales} in the example);
     *         never {@code null} - DAX mandates the {@code 'Table'[Name]} form
     */
    String tableName();

    /**
     * @return the bare measure name ({@code Total} in the example), without
     *         brackets and without the table prefix
     */
    String measureName();

    /**
     * @return the measure expression
     */
    DaxExpression expression();
}
