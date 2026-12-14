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
 * A single DAX {@code EVALUATE} statement inside a {@link DaxStatement query}:
 * evaluates a table expression, optionally sorted by an {@code ORDER BY}
 * clause (which may carry a {@code START AT} sub-clause).
 *
 * <pre>
 * Example:
 * EVALUATE Sales ORDER BY Sales[Amount] DESC
 * </pre>
 */
public interface EvaluateStatement {

    /**
     * @return the table expression to evaluate
     */
    DaxExpression tableExpression();

    /**
     * @return the optional ORDER BY clause
     */
    Optional<OrderByClause> orderByClause();
}
