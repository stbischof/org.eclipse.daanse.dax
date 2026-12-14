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
import java.util.Optional;

import org.eclipse.daanse.dax.model.api.OrderByItem;
import org.eclipse.daanse.dax.model.api.expression.DaxExpression;

/**
 * Record implementation of {@link OrderByItem}.
 *
 * @param expression the sort expression
 * @param sortDirection the optional sort direction
 */
public record OrderByItemR(DaxExpression expression, Optional<SortDirection> sortDirection) implements OrderByItem {

    public OrderByItemR {
        Objects.requireNonNull(expression, "expression must not be null");
        Objects.requireNonNull(sortDirection, "sortDirection must not be null");
    }
}
