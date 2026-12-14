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

/**
 * Where a tabular result column takes its values from when mapping the
 * multidimensional result of the generated MDX back to a rowset.
 */
public sealed interface ColumnSource {

    /** Caption/value of the row axis member at the given position ordinal. */
    record RowMember(int ordinal) implements ColumnSource {
    }

    /** Cell value of the column axis position with the given index. */
    record CellRef(int columnPos) implements ColumnSource {
    }

    /**
     * Synthesized boolean subtotal flag: {@code true} when the row axis
     * member at the given position ordinal is an All/parent member.
     */
    record SubtotalFlag(int rowMemberOrdinal) implements ColumnSource {
    }
}
