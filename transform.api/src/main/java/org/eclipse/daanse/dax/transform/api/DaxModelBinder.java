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
package org.eclipse.daanse.dax.transform.api;

import java.util.List;

import org.eclipse.daanse.olap.api.element.Level;
import org.eclipse.daanse.olap.api.element.Member;

/**
 * Resolves tabular DAX names against the OLAP catalog.
 * <p>
 * This is the single place where DAX names ({@code 'Table'[Column]},
 * {@code [Measure]}, {@code 'Table'}) meet the catalog, and therefore the
 * single place where role-based visibility is enforced: implementations
 * must bind against a role-filtered catalog view, so invisible objects are
 * indistinguishable from unknown ones ({@code DAX-BIND-*}, never
 * "forbidden").
 * </p>
 */
public interface DaxModelBinder {

    /**
     * Resolves {@code 'Table'[Column]} to a level.
     *
     * @throws DaxBindException with {@code DAX-BIND-TABLE}, {@code DAX-BIND-COLUMN}
     *     or {@code DAX-BIND-AMBIGUOUS}
     */
    BoundColumn bindColumn(String tableName, String columnName);

    /**
     * Resolves {@code [Measure]} to a member of the measures dimension.
     *
     * @throws DaxBindException with {@code DAX-BIND-MEASURE}
     */
    BoundMeasure bindMeasure(String measureName);

    /**
     * Resolves {@code 'Table'} to the list of its columns in hierarchy and
     * level order.
     *
     * @throws DaxBindException with {@code DAX-BIND-TABLE}
     */
    BoundTable bindTable(String tableName);

    record BoundColumn(Level level, String mdxUniqueName) {
    }

    record BoundMeasure(Member member, String mdxUniqueName) {
    }

    record BoundTable(List<BoundColumn> columns) {
    }
}
