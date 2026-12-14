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
package org.eclipse.daanse.dax.model.api.expression;

import java.util.List;
import java.util.Objects;

/**
 * A reference to a table, column or measure, e.g. {@code 'Table'[Column]} or
 * {@code [Measure]}.
 * <p>
 * Each {@link Part part} carries the written form ({@link PartKind}), so that
 * a bare table reference {@code Sales}, a quoted table reference
 * {@code 'Sales'} and a bracketed member reference {@code [Sales]} stay
 * distinguishable - they are semantically different in DAX.
 * </p>
 */
public non-sealed interface Identifier extends DaxExpression {

    /**
     * The written form of an identifier part.
     */
    enum PartKind {
        /** Quoted table reference, {@code 'Table'}. */
        TABLE,
        /** Bracketed column or measure reference, {@code [Name]}. */
        BRACKETED,
        /** Bare name, {@code Table} or keyword-like arguments ({@code DESC}). */
        BARE
    }

    /**
     * One part of an identifier: its bare name (no quotes or brackets), the
     * written form and whether it was separated from the previous part by a
     * dot (hierarchy/variation references like {@code 'Date'[Date].[Year]}
     * and dotted function names like {@code INFO.PARTITIONS}).
     */
    record Part(String name, PartKind kind, boolean dotSeparated) {

        public Part {
            Objects.requireNonNull(name, "name must not be null");
            Objects.requireNonNull(kind, "kind must not be null");
        }

        public static Part table(String name) {
            return new Part(name, PartKind.TABLE, false);
        }

        public static Part bracketed(String name) {
            return new Part(name, PartKind.BRACKETED, false);
        }

        public static Part bare(String name) {
            return new Part(name, PartKind.BARE, false);
        }
    }

    /**
     * @return the identifier parts with their written form, in source order;
     *         never empty
     */
    List<Part> structuredParts();

    /**
     * @return the bare identifier part names without any quoting or
     *         bracketing, e.g. {@code ["Sales", "Amount"]} for
     *         {@code Sales[Amount]}
     */
    default List<String> parts() {
        return structuredParts().stream().map(Part::name).toList();
    }

    /**
     * Reconstructs the identifier in DAX-like syntax for display and matching
     * purposes: the first part is rendered as its bare name, following parts
     * are bracketed ({@code [x]}) when they were written bracketed, and dot
     * separators are preserved - e.g. {@code Sales[Amount]},
     * {@code Date[Date].[Year]}, {@code INFO.PARTITIONS}.
     * <p>
     * The result is not necessarily valid round-trip DAX (the first part
     * loses its quoting); use an unparser to produce DAX text.
     * </p>
     *
     * @return the reconstructed identifier
     */
    default String fullName() {
        StringBuilder buf = new StringBuilder();
        for (Part part : structuredParts()) {
            if (buf.length() == 0) {
                buf.append(part.name());
                continue;
            }
            if (part.dotSeparated()) {
                buf.append('.');
            }
            if (part.kind() == PartKind.BRACKETED) {
                buf.append('[').append(part.name()).append(']');
            } else {
                buf.append(part.name());
            }
        }
        return buf.toString();
    }
}
