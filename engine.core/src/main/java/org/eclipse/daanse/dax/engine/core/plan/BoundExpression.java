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

import java.util.List;

import org.eclipse.daanse.dax.engine.api.DaxColumnDescriptor.ResultType;
import org.eclipse.daanse.dax.engine.core.binder.BoundModel.BoundColumn;
import org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator;

/**
 * Gebundener skalarer Ausdruck: Namen sind gegen das {@code BoundModel}
 * aufgeloest, Funktionsaufrufe klassifiziert. Grundlage sowohl der
 * SQL-Uebersetzung als auch der Residual-Auswertung.
 */
public sealed interface BoundExpression {

    /** Direkter Spaltenzugriff (Zeilenkontext). */
    record ColumnRef(BoundColumn column) implements BoundExpression {
    }

    /**
     * Spaltenzugriff ueber eine aktive Beziehung (RELATED): die Spalte liegt
     * auf der One-Seite, der Zeilenkontext auf der Many-Seite; die
     * Beziehungsspalten erlauben dem Compiler, den Join bei Bedarf zu
     * ergaenzen.
     */
    record RelatedColumnRef(BoundColumn column, List<BoundColumn> fromColumns, List<BoundColumn> toColumns)
            implements BoundExpression {
        public RelatedColumnRef {
            fromColumns = List.copyOf(fromColumns);
            toColumns = List.copyOf(toColumns);
        }
    }

    /** Referenz auf eine definierte oder Modell-Kennzahl. */
    record MeasureRef(String measureName) implements BoundExpression {
    }

    /** Literal; {@code null} steht fuer BLANK(). */
    record Lit(Object value, ResultType type) implements BoundExpression {
    }

    /** Binaerer Operator (Arithmetik, Vergleich, Logik, Konkatenation, IN). */
    record Binary(BinaryOperator operator, BoundExpression left, BoundExpression right) implements BoundExpression {
    }

    /** Unaeres Minus / NOT. */
    record Negate(BoundExpression operand) implements BoundExpression {
    }

    record Not(BoundExpression operand) implements BoundExpression {
    }

    /** Werteliste eines IN-Ausdrucks ({@code {1, 2, 3}}). */
    record ValueList(List<BoundExpression> values) implements BoundExpression {
        public ValueList {
            values = List.copyOf(values);
        }
    }

    /**
     * Skalarfunktion aus dem unterstuetzten Katalog (IF, ISBLANK, DIVIDE,
     * BLANK, NOT, ...).
     */
    record Call(String function, List<BoundExpression> arguments) implements BoundExpression {
        public Call {
            arguments = List.copyOf(arguments);
        }
    }

    /** Unterstuetzte Aggregatarten. */
    enum AggKind {
        SUM, MIN, MAX, COUNT, COUNTA, COUNTROWS, DISTINCTCOUNT, AVERAGE
    }

    /**
     * Aggregat ueber eine Spalte bzw. Zeilen ({@code COUNTROWS}: Spalte leer,
     * Tabelle gesetzt).
     *
     * @param kind   die Aggregatart
     * @param column die aggregierte Spalte; {@code null} bei COUNTROWS
     * @param table  die gezaehlte Tabelle bei COUNTROWS; sonst {@code null}
     */
    record Aggregate(AggKind kind, BoundColumn column,
            org.eclipse.daanse.dax.engine.core.binder.BoundModel.BoundTable table) implements BoundExpression {

        public static Aggregate overColumn(AggKind kind, BoundColumn column) {
            return new Aggregate(kind, column, null);
        }

        public static Aggregate countRows(org.eclipse.daanse.dax.engine.core.binder.BoundModel.BoundTable table) {
            return new Aggregate(AggKind.COUNTROWS, null, table);
        }
    }

    /**
     * CALCULATE ueber einem Aggregat oder einer Kennzahl. Filter sind
     * {@link ColumnFilter}, {@link PredicateFilter} oder {@link AllFilter}.
     */
    record Calculate(BoundExpression inner, List<BoundExpression> filters) implements BoundExpression {
        public Calculate {
            filters = List.copyOf(filters);
        }
    }

    /**
     * Einfacher Spaltenfilter eines CALCULATE: Spalte gleich einem der
     * Werte.
     *
     * @param column  die gefilterte Spalte
     * @param allowed die erlaubten Werte (Literale)
     */
    record ColumnFilter(BoundColumn column, List<Object> allowed) implements BoundExpression {
        public ColumnFilter {
            allowed = List.copyOf(allowed);
        }
    }

    /**
     * Vergleichsfilter eines CALCULATE: Spalte op Literal
     * (=, &lt;&gt;, &lt;, &lt;=, &gt;, &gt;=).
     */
    record PredicateFilter(BoundColumn column, BinaryOperator operator, Object value) implements BoundExpression {
    }

    /**
     * ALL/REMOVEFILTERS: hebt den Filterkontext einer Tabelle oder Spalte
     * auf — der Compiler laesst die entsprechende Korrelation weg.
     *
     * @param table  die Tabelle, deren Kontext entfernt wird
     * @param column die konkrete Spalte; {@code null} = ganze Tabelle
     */
    record AllFilter(org.eclipse.daanse.dax.engine.core.binder.BoundModel.BoundTable table, BoundColumn column)
            implements BoundExpression {
    }

    /**
     * Kennzahl-Referenz im Zeilenkontext: Kontexttransition — die Zeile
     * wird zum Filterkontext; der Compiler erzeugt eine korrelierte
     * Skalar-Subquery ueber dem Kennzahl-Rumpf.
     */
    record MeasureCall(String name, BoundExpression body) implements BoundExpression {
    }

    /**
     * Iterator-Aggregat ({@code SUMX/MINX/MAXX/AVERAGEX/COUNTX}) ueber einer
     * Basistabelle oder {@code RELATEDTABLE(...)}; bei {@code COUNTROWS}
     * ueber {@code RELATEDTABLE} ist {@code row} leer.
     *
     * @param kind    die Aggregatart
     * @param table   die iterierte Tabelle
     * @param row     der Zeilenausdruck; {@code null} bei COUNTROWS
     * @param related ob die Tabelle per RELATEDTABLE an den Zeilenkontext
     *                gebunden ist (Kontexttransition der aktuellen Zeile)
     */
    record AggregateX(AggKind kind, org.eclipse.daanse.dax.engine.core.binder.BoundModel.BoundTable table,
            BoundExpression row, boolean related) implements BoundExpression {
    }

    /** Zeitintelligenz-Arten des Erstausbaus. */
    enum TimeKind {
        YTD, SAME_PERIOD_LAST_YEAR
    }

    /**
     * Zeitintelligenz ueber einem Aggregat, korreliert auf eine
     * Datumsspalte des aktuellen (Gruppen-)Kontexts.
     */
    record TimeAggregate(TimeKind kind, BoundExpression inner, BoundColumn dateColumn) implements BoundExpression {
    }
}
