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

import org.eclipse.daanse.olap.api.element.Dimension;
import org.eclipse.daanse.olap.api.element.Level;
import org.eclipse.daanse.olap.api.element.Member;

/**
 * Projects the multidimensional catalog onto the tabular namespace that DAX
 * clients see: dimension to table name, level to column name, measure member
 * to measure name.
 * <p>
 * Invariant: this projection must be identical to the one used when
 * publishing the model as CSDL, otherwise names that a client reads from the
 * published model would not bind. Matching is a concern of the projection
 * (including its case policy), not of the binder.
 * </p>
 */
public interface TabularNameProjection {

    /** The tabular table name of a dimension. */
    String tableNameOf(Dimension dimension);

    /** The tabular column name of a level. */
    String columnNameOf(Level level);

    /** The tabular measure name of a measure member. */
    String measureNameOf(Member measure);

    /** Whether a projected name matches a name written in DAX (case policy lives here). */
    boolean matches(String projectedName, String daxName);
}
