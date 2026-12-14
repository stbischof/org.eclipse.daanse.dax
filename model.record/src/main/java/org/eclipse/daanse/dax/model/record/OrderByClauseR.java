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

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.eclipse.daanse.dax.model.api.OrderByClause;
import org.eclipse.daanse.dax.model.api.OrderByItem;
import org.eclipse.daanse.dax.model.api.StartAtClause;

/**
 * Record implementation of {@link OrderByClause}.
 *
 * @param orderByItems the order-by items; must not be empty, stored as an
 *        immutable copy
 * @param startAtClause the optional START AT sub-clause; when present it must
 *        not carry more values than there are order-by items
 */
public record OrderByClauseR(List<OrderByItem> orderByItems, Optional<StartAtClause> startAtClause)
        implements OrderByClause {

    public OrderByClauseR {
        Objects.requireNonNull(orderByItems, "orderByItems must not be null");
        Objects.requireNonNull(startAtClause, "startAtClause must not be null");
        orderByItems = List.copyOf(orderByItems);
        if (orderByItems.isEmpty()) {
            throw new IllegalArgumentException("orderByItems must not be empty");
        }
        if (startAtClause.isPresent() && startAtClause.get().values().size() > orderByItems.size()) {
            throw new IllegalArgumentException("START AT must not have more values than ORDER BY has items");
        }
    }
}
