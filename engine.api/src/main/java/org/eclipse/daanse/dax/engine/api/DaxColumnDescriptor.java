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
package org.eclipse.daanse.dax.engine.api;

import java.util.Objects;

/**
 * Beschreibt eine Ergebnisspalte.
 *
 * @param name   der DAX-Spaltenname (z. B. {@code Sales[Amount]} oder der
 *               in SUMMARIZECOLUMNS vergebene Name)
 * @param type   der Ergebnistyp
 * @param origin die Herkunft der Spalte
 */
public record DaxColumnDescriptor(String name, ResultType type, ColumnOrigin origin) {

    public DaxColumnDescriptor {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(origin, "origin");
    }

    /** Skalare Ergebnistypen der Engine. */
    public enum ResultType {
        INT64, DOUBLE, DECIMAL, STRING, BOOLEAN, DATE_TIME, VARIANT
    }

    /** Herkunft einer Ergebnisspalte. */
    public sealed interface ColumnOrigin {

        /** Direkte Tabellenspalte. */
        record TableColumn(String table, String column) implements ColumnOrigin {
        }

        /** Referenz auf eine (definierte oder Modell-)Kennzahl. */
        record MeasureRef(String measure) implements ColumnOrigin {
        }

        /** Berechneter Ausdruck (SELECTCOLUMNS/ADDCOLUMNS/Aggregat). */
        record Computed() implements ColumnOrigin {
        }
    }
}
