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
package org.eclipse.daanse.dax.model.record.expression;

import java.util.List;
import java.util.Objects;

import org.eclipse.daanse.dax.model.api.expression.Identifier;

/**
 * Record implementation of {@link Identifier}.
 *
 * @param structuredParts the identifier parts with their written form; must
 *                        not be empty, stored as an immutable copy
 */
public record IdentifierR(List<Identifier.Part> structuredParts) implements Identifier {

    public IdentifierR {
        Objects.requireNonNull(structuredParts, "structuredParts must not be null");
        structuredParts = List.copyOf(structuredParts);
        if (structuredParts.isEmpty()) {
            throw new IllegalArgumentException("structuredParts must not be empty");
        }
    }

    /**
     * @param tableName the table name
     * @return an identifier for a quoted table reference, {@code 'Table'}
     */
    public static IdentifierR ofTable(String tableName) {
        return new IdentifierR(List.of(Identifier.Part.table(tableName)));
    }

    /**
     * @param tableName the table name
     * @param columnName the column name
     * @return an identifier for a column reference, {@code 'Table'[Column]}
     */
    public static IdentifierR ofColumn(String tableName, String columnName) {
        return new IdentifierR(List.of(Identifier.Part.table(tableName), Identifier.Part.bracketed(columnName)));
    }

    /**
     * @param measureName the measure name
     * @return an identifier for a bracketed measure reference, {@code [Measure]}
     */
    public static IdentifierR ofMeasure(String measureName) {
        return new IdentifierR(List.of(Identifier.Part.bracketed(measureName)));
    }

    /**
     * @param name the bare name
     * @return an identifier for a bare reference, {@code Table}
     */
    public static IdentifierR ofBare(String name) {
        return new IdentifierR(List.of(Identifier.Part.bare(name)));
    }
}
