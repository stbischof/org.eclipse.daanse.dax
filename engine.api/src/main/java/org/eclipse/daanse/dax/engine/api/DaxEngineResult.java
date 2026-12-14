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

import java.util.List;
import java.util.Objects;

/**
 * Ergebnis einer DAX-Anfrage: Spalten-Deskriptoren plus Zeilen. Die Form ist
 * bewusst so geschnitten, dass eine spaetere Konvertierung in ein
 * XMLA-RowSet trivial ist.
 *
 * @param columns die Spalten in Ausgabereihenfolge
 * @param rows    die Zeilen; jede Zeile hat genau {@code columns.size()}
 *                Werte, {@code null} steht fuer BLANK
 */
public record DaxEngineResult(List<DaxColumnDescriptor> columns, List<List<Object>> rows) {

    public DaxEngineResult {
        columns = List.copyOf(columns);
        rows = List.copyOf(rows);
        for (List<Object> row : rows) {
            if (row.size() != columns.size()) {
                throw new IllegalArgumentException(
                        "Zeilenbreite " + row.size() + " != Spaltenzahl " + columns.size());
            }
        }
    }

    /** @return Anzahl der Zeilen */
    public int rowCount() {
        return rows.size();
    }

    public static DaxEngineResult of(List<DaxColumnDescriptor> columns, List<List<Object>> rows) {
        return new DaxEngineResult(Objects.requireNonNull(columns), Objects.requireNonNull(rows));
    }
}
