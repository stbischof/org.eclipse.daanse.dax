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

/**
 * A single definition inside a DAX {@code DEFINE} block.
 * <p>
 * DAX supports four kinds of query-scoped definitions: {@code MEASURE}
 * ({@link DefineMeasureClause}), {@code TABLE} ({@link DefineTableClause}),
 * {@code COLUMN} ({@link DefineColumnClause}) and {@code VAR}
 * ({@link DefineVarClause}). The interface is sealed so consumers can
 * exhaustively switch over the clause kinds.
 * </p>
 */
public sealed interface DefineClause permits DefineMeasureClause, DefineTableClause, DefineColumnClause, DefineVarClause {

}
