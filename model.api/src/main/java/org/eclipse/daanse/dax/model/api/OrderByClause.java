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
import java.util.Optional;

/**
 * The {@code ORDER BY} clause of an {@code EVALUATE} statement, sorting the
 * query result by one or more expressions, optionally positioned by a
 * {@code START AT} sub-clause.
 * <p>
 * Per the DAX specification, {@code START AT} is part of the {@code ORDER BY}
 * clause and cannot occur outside of it.
 * </p>
 *
 * <pre>
 * Example:
 * ORDER BY Sales[Year] DESC, Sales[Region] START AT 2024, "West"
 * </pre>
 */
public interface OrderByClause {

    /**
     * @return the sort items, in source order; never empty
     */
    List<OrderByItem> orderByItems();

    /**
     * @return the optional START AT sub-clause; when present, it carries at
     *         most as many values as there are {@link #orderByItems() sort
     *         items}
     */
    Optional<StartAtClause> startAtClause();
}
