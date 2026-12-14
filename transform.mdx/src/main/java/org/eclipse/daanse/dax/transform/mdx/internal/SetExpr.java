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
package org.eclipse.daanse.dax.transform.mdx.internal;

import java.util.List;

/**
 * A textual MDX set expression with combinators for the nesting the rule
 * catalog needs (Crossjoin, Union, TopCount, Order, Subset, NonEmpty,
 * Filter). Text-based on purpose: the transformation target is MDX text.
 */
public record SetExpr(String text) {

    public static SetExpr of(String text) {
        return new SetExpr(text);
    }

    public static SetExpr empty() {
        return new SetExpr("{}");
    }

    /** All members of a level: {@code <level>.Members}. */
    public static SetExpr members(String levelUniqueName) {
        return new SetExpr(levelUniqueName + ".Members");
    }

    /** Explicit set of members: <code>{ m1, m2 }</code>. */
    public static SetExpr explicit(List<String> memberUniqueNames) {
        if (memberUniqueNames.isEmpty()) {
            return empty();
        }
        return new SetExpr("{ " + String.join(", ", memberUniqueNames) + " }");
    }

    /** Right-folded Crossjoin over the given sets. */
    public static SetExpr crossjoin(List<SetExpr> sets) {
        if (sets.isEmpty()) {
            return empty();
        }
        SetExpr result = sets.get(sets.size() - 1);
        for (int i = sets.size() - 2; i >= 0; i--) {
            result = new SetExpr("Crossjoin(" + sets.get(i).text + ", " + result.text + ")");
        }
        return result;
    }

    public static SetExpr union(SetExpr first, SetExpr second) {
        return new SetExpr("Union(" + first.text + ", " + second.text + ")");
    }

    public SetExpr topCount(long count, String orderExpr) {
        if (orderExpr == null) {
            return new SetExpr("TopCount(" + text + ", " + count + ")");
        }
        return new SetExpr("TopCount(" + text + ", " + count + ", " + orderExpr + ")");
    }

    public SetExpr bottomCount(long count, String orderExpr) {
        if (orderExpr == null) {
            return new SetExpr("BottomCount(" + text + ", " + count + ")");
        }
        return new SetExpr("BottomCount(" + text + ", " + count + ", " + orderExpr + ")");
    }

    /** {@code Order(set, expr, BASC|BDESC)} (breaking hierarchy). */
    public SetExpr order(String criterion, boolean descending) {
        return new SetExpr("Order(" + text + ", " + criterion + ", " + (descending ? "BDESC" : "BASC") + ")");
    }

    public SetExpr subset(long start) {
        return new SetExpr("Subset(" + text + ", " + start + ")");
    }

    /** {@code NonEmpty(set, measureSet)} — the functional form of axis NON EMPTY. */
    public SetExpr nonEmpty(SetExpr measures) {
        return new SetExpr("NonEmpty(" + text + ", " + measures.text + ")");
    }

    public SetExpr filter(String condition) {
        return new SetExpr("Filter(" + text + ", " + condition + ")");
    }
}
