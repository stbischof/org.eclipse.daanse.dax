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

import java.util.List;

import org.eclipse.daanse.dax.engine.core.plan.BoundExpression;
import org.eclipse.daanse.dax.engine.core.plan.LogicalPlan.OutputSortKey;
import org.eclipse.daanse.dax.engine.core.plan.LogicalPlan.StartAtKey;
import org.eclipse.daanse.dax.engine.core.plan.PlanColumn;

/**
 * Nach der SQL-Ausfuehrung ueber den geholten Zeilen auszufuehrende
 * Operation (Residual-Schicht der hybriden Engine), in Reihenfolge
 * anzuwenden.
 */
public sealed interface ResidualOp {

    /** Zeilenweises Praedikat, das SQL nicht abbilden konnte. */
    record RowPredicate(BoundExpression predicate, List<PlanColumn> columns) implements ResidualOp {
        public RowPredicate {
            columns = List.copyOf(columns);
        }
    }

    /** Sortierung nach Ausgabespalten (EVALUATE ORDER BY). */
    record Sort(List<OutputSortKey> keys) implements ResidualOp {
        public Sort {
            keys = List.copyOf(keys);
        }
    }

    /**
     * TOPN mit Ties-Semantik: nach den Schluesseln sortieren, n Zeilen
     * nehmen und solange verlaengern, wie die Schluesselwerte der n-ten
     * Zeile gleich bleiben. Die urspruengliche Reihenfolge der Eingabe
     * bleibt fuer die Ausgabe erhalten (DAX garantiert keine Ordnung).
     */
    record TiesTrim(long n, List<OutputSortKey> keys) implements ResidualOp {
        public TiesTrim {
            keys = List.copyOf(keys);
        }
    }

    /**
     * ORDER BY ... START AT: behaelt die Zeilen, deren Sortierschluessel-
     * Tupel die Startwerte erreicht — lexikografisches {@code >=} in
     * Sortierrichtung ueber die fuehrenden Schluessel. Das Praedikat ist
     * reihenfolgeunabhaengig und laeuft daher als Filter.
     */
    record StartAtFilter(List<StartAtKey> keys) implements ResidualOp {
        public StartAtFilter {
            keys = List.copyOf(keys);
        }
    }
}
