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
package org.eclipse.daanse.dax.transform.mdx.internal;

import java.util.List;

import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.model.api.expression.Literal;
import org.eclipse.daanse.dax.transform.api.DaxModelBinder.BoundColumn;

/**
 * A classified column filter (R-03): equality or IN list with literal
 * values, or a general predicate over the column's members.
 */
public record FilterSpec(String tableName, String columnName, BoundColumn column, Kind kind,
        List<Literal> values, DaxExpression predicate) {

    public enum Kind {
        EQUALITY, IN_LIST, PREDICATE
    }
}
