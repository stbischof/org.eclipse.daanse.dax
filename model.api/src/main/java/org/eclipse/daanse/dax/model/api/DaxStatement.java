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

/**
 * A complete DAX query statement, following the DAX query grammar:
 *
 * <pre>
 * [DEFINE
 *     (MEASURE 'table'[name] = expression
 *      | VAR name = expression
 *      | TABLE name = expression
 *      | COLUMN 'table'[name] = expression)+]
 * (EVALUATE table-expression
 *     [ORDER BY expression [ASC | DESC] [, ...]
 *      [START AT value-or-parameter [, ...]]])+
 * </pre>
 * <p>
 * At most one {@code DEFINE} block is allowed; it precedes the first
 * {@code EVALUATE} and its definitions are scoped to all {@code EVALUATE}
 * statements of the query. DAX allows several {@code EVALUATE} statements per
 * query, each producing its own result table; Power BI matrix visuals rely on
 * this.
 * </p>
 */
public interface DaxStatement {

    /**
     * @return the definitions of the DEFINE block, in source order; empty when
     *         the query has no DEFINE block
     */
    List<DefineClause> defineClauses();

    /**
     * @return the EVALUATE statements of the query, in source order; never
     *         empty
     */
    List<EvaluateStatement> evaluateStatements();
}
