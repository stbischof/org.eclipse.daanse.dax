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
package org.eclipse.daanse.dax.engine.core.eval;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.eclipse.daanse.dax.engine.core.plan.LogicalPlan.OutputSortKey;
import org.eclipse.daanse.dax.engine.core.plan.LogicalPlan.StartAtKey;

/**
 * Wendet die Residual-Operationen in Reihenfolge auf die geholten Zeilen
 * an: zeilenweise Praedikate, Sortierung, TOPN-Ties-Beschnitt, START AT.
 */
public final class ResidualEvaluator {

    public List<List<Object>> apply(List<ResidualOp> ops, List<List<Object>> rows) {
        List<List<Object>> current = rows;
        for (ResidualOp op : ops) {
            current = switch (op) {
                case ResidualOp.RowPredicate predicate -> {
                    ExpressionInterpreter interpreter = new ExpressionInterpreter(predicate.columns());
                    yield current.stream().filter(row -> interpreter.test(predicate.predicate(), row)).toList();
                }
                case ResidualOp.Sort sort -> {
                    List<List<Object>> sorted = new ArrayList<>(current);
                    sorted.sort(comparatorOf(sort.keys()));
                    yield sorted;
                }
                case ResidualOp.TiesTrim trim -> tiesTrim(current, trim);
                case ResidualOp.StartAtFilter startAt ->
                    current.stream().filter(row -> reachesStart(row, startAt.keys())).toList();
            };
        }
        return current;
    }

    /**
     * DAX START AT: die Zeile gehoert zum Ergebnis, wenn ihr Sortier-
     * schluessel-Tupel die Startwerte erreicht — der n-te Wert ist der
     * Startwert in der n-ten Sortierspalte, geschachtelt innerhalb der
     * vorangehenden Spalten (lexikografisches {@code >=} in
     * Sortierrichtung).
     */
    private static boolean reachesStart(List<Object> row, List<StartAtKey> keys) {
        for (StartAtKey key : keys) {
            int comparison = ExpressionInterpreter.compareValues(row.get(key.ordinal()), key.value());
            if (key.descending()) {
                comparison = -comparison;
            }
            if (comparison != 0) {
                return comparison > 0;
            }
        }
        return true;
    }

    private static Comparator<List<Object>> comparatorOf(List<OutputSortKey> keys) {
        Comparator<List<Object>> comparator = null;
        for (OutputSortKey key : keys) {
            Comparator<List<Object>> next = (a, b) -> ExpressionInterpreter.compareValues(a.get(key.ordinal()),
                    b.get(key.ordinal()));
            if (key.descending()) {
                next = next.reversed();
            }
            comparator = comparator == null ? next : comparator.thenComparing(next);
        }
        return comparator == null ? (a, b) -> 0 : comparator;
    }

    /**
     * DAX-TOPN: n Zeilen nach Sortierschluessel, Gleichstaende der n-ten
     * Zeile werden mitgenommen; die Eingabereihenfolge bleibt erhalten.
     */
    private static List<List<Object>> tiesTrim(List<List<Object>> rows, ResidualOp.TiesTrim trim) {
        if (rows.size() <= trim.n()) {
            return rows;
        }
        List<List<Object>> sorted = new ArrayList<>(rows);
        sorted.sort(comparatorOf(trim.keys()));
        List<Object> boundary = sorted.get((int) trim.n() - 1);

        // Alle Zeilen behalten, die strikt besser oder gleich der Grenzzeile sind
        Comparator<List<Object>> comparator = comparatorOf(trim.keys());
        return rows.stream().filter(row -> comparator.compare(row, boundary) <= 0).toList();
    }
}
