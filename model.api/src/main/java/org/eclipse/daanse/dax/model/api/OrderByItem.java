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

import java.util.Optional;

import org.eclipse.daanse.dax.model.api.expression.DaxExpression;

/**
 * A single sort item of an {@link OrderByClause}: a sort expression with an
 * optional direction.
 */
public interface OrderByItem {

    /**
     * @return the sort expression
     */
    DaxExpression expression();

    /**
     * @return the optional sort direction; when absent, DAX defaults to
     *         ascending
     */
    Optional<SortDirection> sortDirection();

    /**
     * Sort direction of an ORDER BY item.
     */
    enum SortDirection {
        ASC, DESC
    }
}
