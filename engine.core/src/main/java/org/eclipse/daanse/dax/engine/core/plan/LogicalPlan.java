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
package org.eclipse.daanse.dax.engine.core.plan;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.daanse.dax.engine.core.binder.BoundModel.BoundColumn;
import org.eclipse.daanse.dax.engine.core.binder.BoundModel.BoundTable;

/**
 * Logischer Plan einer DAX-Tabellenanfrage — die sprachneutrale
 * Zwischenschicht zwischen gebundenem DAX-AST und SQL-Erzeugung bzw.
 * Residual-Auswertung.
 */
public sealed interface LogicalPlan {

    /** @return die Ausgabespalten des Knotens in Reihenfolge */
    List<PlanColumn> output();

    /** Tabellenscan ({@code EVALUATE 'T'}, Tabellenargumente). */
    record Scan(BoundTable table) implements LogicalPlan {
        @Override
        public List<PlanColumn> output() {
            return table.columns().stream().map(PlanColumn::ofColumn).toList();
        }
    }

    /** FILTER mit zeilenskalarem Praedikat. */
    record Filter(LogicalPlan input, BoundExpression predicate) implements LogicalPlan {
        @Override
        public List<PlanColumn> output() {
            return input.output();
        }
    }

    /** Benannte Ausdrucksspalte (SELECTCOLUMNS/ADDCOLUMNS/Aggregatpaar). */
    record NamedExpression(String name, BoundExpression expression) {
    }

    /** SELECTCOLUMNS ({@code additive=false}) bzw. ADDCOLUMNS ({@code true}). */
    record Project(LogicalPlan input, List<NamedExpression> columns, boolean additive) implements LogicalPlan {
        public Project {
            columns = List.copyOf(columns);
        }

        @Override
        public List<PlanColumn> output() {
            List<PlanColumn> result = new ArrayList<>();
            if (additive) {
                result.addAll(input.output());
            }
            for (NamedExpression named : columns) {
                result.add(PlanColumn.computed(named.name(), OutputTypes.of(named.expression())));
            }
            return List.copyOf(result);
        }
    }

    /** SUMMARIZE/SUMMARIZECOLUMNS: Gruppierung plus Aggregatpaare. */
    record Aggregate(LogicalPlan input, List<BoundColumn> groupBy, List<NamedExpression> aggregates)
            implements LogicalPlan {
        public Aggregate {
            groupBy = List.copyOf(groupBy);
            aggregates = List.copyOf(aggregates);
        }

        @Override
        public List<PlanColumn> output() {
            List<PlanColumn> result = new ArrayList<>();
            groupBy.forEach(c -> result.add(PlanColumn.ofColumn(c)));
            for (NamedExpression named : aggregates) {
                result.add(PlanColumn.computed(named.name(), OutputTypes.of(named.expression())));
            }
            return List.copyOf(result);
        }
    }

    /**
     * Join entlang einer aktiven Beziehung (implizit, z. B. fuer
     * SUMMARIZECOLUMNS ueber Fakten- und Dimensionstabelle).
     */
    record RelJoin(LogicalPlan left, BoundTable right, List<BoundColumn> fromColumns, List<BoundColumn> toColumns)
            implements LogicalPlan {
        public RelJoin {
            fromColumns = List.copyOf(fromColumns);
            toColumns = List.copyOf(toColumns);
        }

        @Override
        public List<PlanColumn> output() {
            List<PlanColumn> result = new ArrayList<>(left.output());
            right.columns().stream().map(PlanColumn::ofColumn).forEach(result::add);
            return List.copyOf(result);
        }
    }

    /** NATURALINNERJOIN: Join ueber die gleichnamigen Spalten. */
    record NaturalJoin(LogicalPlan left, LogicalPlan right) implements LogicalPlan {
        @Override
        public List<PlanColumn> output() {
            List<PlanColumn> result = new ArrayList<>(left.output());
            List<String> leftNames = left.output().stream().map(PlanColumn::name).map(String::toLowerCase).toList();
            right.output().stream()
                    .filter(c -> !leftNames.contains(shortName(c).toLowerCase()))
                    .forEach(result::add);
            return List.copyOf(result);
        }

        static String shortName(PlanColumn column) {
            return column.source() != null ? column.source().name() : column.name();
        }
    }

    /** CROSSJOIN. */
    record CrossJoin(List<LogicalPlan> inputs) implements LogicalPlan {
        public CrossJoin {
            inputs = List.copyOf(inputs);
        }

        @Override
        public List<PlanColumn> output() {
            return inputs.stream().flatMap(p -> p.output().stream()).toList();
        }
    }

    /** Mengensemantik der DAX-Set-Funktionen. */
    enum SetKind {
        /** DAX UNION behaelt Duplikate → SQL {@code UNION ALL}. */
        UNION_ALL,
        /** SQL-Semantik (dedupliziert) — dokumentierte Abweichung von DAX. */
        INTERSECT, EXCEPT
    }

    /** UNION/EXCEPT/INTERSECT. */
    record SetOp(SetKind kind, LogicalPlan left, LogicalPlan right) implements LogicalPlan {
        @Override
        public List<PlanColumn> output() {
            return left.output();
        }
    }

    /** Sortierschluessel ueber einem Zeilenausdruck (TOPN). */
    record SortKey(BoundExpression expression, boolean descending) {
    }

    /** Sortierschluessel ueber einer Ausgabespalte (EVALUATE ORDER BY). */
    record OutputSortKey(int ordinal, boolean descending) {
    }

    /** TOPN mit DAX-Ties-Semantik (Ties werden mitgenommen). */
    record TopN(LogicalPlan input, long n, List<SortKey> orderBy) implements LogicalPlan {
        public TopN {
            orderBy = List.copyOf(orderBy);
        }

        @Override
        public List<PlanColumn> output() {
            return input.output();
        }
    }

    /** EVALUATE ... ORDER BY. */
    record Sort(LogicalPlan input, List<OutputSortKey> keys) implements LogicalPlan {
        public Sort {
            keys = List.copyOf(keys);
        }

        @Override
        public List<PlanColumn> output() {
            return input.output();
        }
    }

    /**
     * Startwert eines {@code START AT}: Ausgabespalten-Ordinal und Richtung
     * des zugehoerigen Sortierschluessels plus der aufgeloeste Wert
     * (Literal oder gebundener {@code @Parameter}).
     */
    record StartAtKey(int ordinal, boolean descending, Object value) {
    }

    /**
     * ORDER BY ... START AT: Zeilen erscheinen erst ab der Stelle, an der
     * das Sortierschluessel-Tupel die Startwerte erreicht (lexikografisches
     * {@code >=} in Sortierrichtung ueber die fuehrenden Schluessel).
     */
    record StartAt(LogicalPlan input, List<StartAtKey> keys) implements LogicalPlan {
        public StartAt {
            keys = List.copyOf(keys);
        }

        @Override
        public List<PlanColumn> output() {
            return input.output();
        }
    }

    /** VALUES/DISTINCT ueber genau einer Spalte. */
    record Values(BoundColumn column) implements LogicalPlan {
        @Override
        public List<PlanColumn> output() {
            return List.of(PlanColumn.ofColumn(column));
        }
    }
}
