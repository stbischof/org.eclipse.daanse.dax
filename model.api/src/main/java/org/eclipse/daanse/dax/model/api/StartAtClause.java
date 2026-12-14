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

import java.util.List;

import org.eclipse.daanse.dax.model.api.expression.StartAtValue;

/**
 * The {@code START AT} sub-clause of an {@link OrderByClause}, defining the
 * sort-key values at which the query result begins.
 * <p>
 * Per the DAX specification the values correspond one-to-one to the
 * {@code ORDER BY} expressions: the n-th value is the starting value in the
 * n-th sort column (nested within the preceding columns). There may be fewer
 * values than sort items, but never more. Each value is a constant
 * {@link org.eclipse.daanse.dax.model.api.expression.Literal literal} or an
 * XMLA {@link org.eclipse.daanse.dax.model.api.expression.ParameterReference
 * parameter reference} ({@code @Name}) - never a computed expression.
 * </p>
 *
 * <pre>
 * Example:
 * ORDER BY Sales[Year], Sales[Region] START AT 2024, "West"
 * </pre>
 */
public interface StartAtClause {

    /**
     * @return the start values, in source order; never empty
     */
    List<StartAtValue> values();
}
