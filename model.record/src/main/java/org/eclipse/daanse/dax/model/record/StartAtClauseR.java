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

import java.util.List;
import java.util.Objects;

import org.eclipse.daanse.dax.model.api.StartAtClause;
import org.eclipse.daanse.dax.model.api.expression.StartAtValue;

/**
 * Record implementation of {@link StartAtClause}.
 *
 * @param values the start values, one per leading ORDER BY item; must not be
 *        empty, stored as an immutable copy
 */
public record StartAtClauseR(List<StartAtValue> values) implements StartAtClause {

    public StartAtClauseR {
        Objects.requireNonNull(values, "values must not be null");
        values = List.copyOf(values);
        if (values.isEmpty()) {
            throw new IllegalArgumentException("values must not be empty");
        }
    }
}
