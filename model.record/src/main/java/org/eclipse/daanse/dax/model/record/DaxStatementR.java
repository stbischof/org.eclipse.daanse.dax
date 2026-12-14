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

import org.eclipse.daanse.dax.model.api.DaxStatement;
import org.eclipse.daanse.dax.model.api.DefineClause;
import org.eclipse.daanse.dax.model.api.EvaluateStatement;

/**
 * Record implementation of {@link DaxStatement}.
 *
 * @param defineClauses the DEFINE clauses; empty when the query has no
 *        DEFINE block, stored as an immutable copy
 * @param evaluateStatements the EVALUATE statements of the query; stored as
 *        an immutable copy, must not be empty
 */
public record DaxStatementR(
    List<DefineClause> defineClauses,
    List<EvaluateStatement> evaluateStatements) implements DaxStatement {

    public DaxStatementR {
        Objects.requireNonNull(defineClauses, "defineClauses must not be null");
        Objects.requireNonNull(evaluateStatements, "evaluateStatements must not be null");
        if (evaluateStatements.isEmpty()) {
            throw new IllegalArgumentException("evaluateStatements must not be empty");
        }
        defineClauses = List.copyOf(defineClauses);
        evaluateStatements = List.copyOf(evaluateStatements);
    }
}
