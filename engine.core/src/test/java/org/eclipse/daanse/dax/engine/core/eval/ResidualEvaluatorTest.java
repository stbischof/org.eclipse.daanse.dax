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

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.eclipse.daanse.dax.engine.core.plan.LogicalPlan.OutputSortKey;
import org.eclipse.daanse.dax.engine.core.plan.LogicalPlan.StartAtKey;
import org.junit.jupiter.api.Test;

class ResidualEvaluatorTest {

    private final ResidualEvaluator evaluator = new ResidualEvaluator();

    private static List<Object> row(Object... values) {
        List<Object> row = new ArrayList<>();
        for (Object value : values) {
            row.add(value);
        }
        return row;
    }

    @Test
    void sortsAscendingWithBlankFirst() {
        List<List<Object>> rows = List.of(row(2), row((Object) null), row(1));
        List<List<Object>> sorted = evaluator.apply(
                List.of(new ResidualOp.Sort(List.of(new OutputSortKey(0, false)))), rows);
        assertThat(sorted).extracting(r -> r.get(0)).containsExactly(null, 1, 2);
    }

    @Test
    void sortsDescendingAndStartsAtValue() {
        // DESC 3,2,1 mit START AT 2: erst ab dem Schluesselwert 2 (erreicht = <= 2)
        List<List<Object>> rows = List.of(row(1), row(3), row(2));
        List<List<Object>> result = evaluator.apply(
                List.of(new ResidualOp.Sort(List.of(new OutputSortKey(0, true))),
                        new ResidualOp.StartAtFilter(List.of(new StartAtKey(0, true, 2)))),
                rows);
        assertThat(result).extracting(r -> r.get(0)).containsExactly(2, 1);
    }

    @Test
    void startAtIsLexicographicOverLeadingKeys() {
        // ORDER BY a ASC, b ASC START AT ("b", 2): a > "b" ODER (a = "b" UND b >= 2)
        List<List<Object>> rows = List.of(row("a", 9), row("b", 1), row("b", 2), row("b", 3), row("c", 0));
        List<List<Object>> result = evaluator.apply(
                List.of(new ResidualOp.StartAtFilter(
                        List.of(new StartAtKey(0, false, "b"), new StartAtKey(1, false, 2)))),
                rows);
        assertThat(result).extracting(r -> r.get(0) + "/" + r.get(1)).containsExactly("b/2", "b/3", "c/0");
    }

    @Test
    void startAtWithFewerValuesThanKeysIgnoresTheRest() {
        // Nur der fuehrende Schluessel traegt einen Startwert
        List<List<Object>> rows = List.of(row(1, "x"), row(2, "y"), row(3, "z"));
        List<List<Object>> result = evaluator.apply(
                List.of(new ResidualOp.StartAtFilter(List.of(new StartAtKey(0, false, 2)))), rows);
        assertThat(result).extracting(r -> r.get(0)).containsExactly(2, 3);
    }

    @Test
    void tiesTrimKeepsTies() {
        List<List<Object>> rows = List.of(row("a", 3), row("b", 2), row("c", 2), row("d", 1));
        List<List<Object>> result = evaluator.apply(
                List.of(new ResidualOp.TiesTrim(2, List.of(new OutputSortKey(1, true)))), rows);
        // Grenze bei Wert 2: beide 2er bleiben (Ties), Reihenfolge erhalten
        assertThat(result).extracting(r -> r.get(0)).containsExactly("a", "b", "c");
    }

    @Test
    void tiesTrimComparesNumbersAcrossTypes() {
        List<List<Object>> rows = List.of(row("a", new BigDecimal("3.0")), row("b", 3), row("c", 1));
        List<List<Object>> result = evaluator.apply(
                List.of(new ResidualOp.TiesTrim(1, List.of(new OutputSortKey(1, true)))), rows);
        assertThat(result).extracting(r -> r.get(0)).containsExactly("a", "b");
    }

    @Test
    void startAtBeyondAllValuesYieldsEmpty() {
        assertThat(evaluator.apply(
                List.of(new ResidualOp.StartAtFilter(List.of(new StartAtKey(0, false, 5)))),
                List.of(row(1)))).isEmpty();
    }
}
