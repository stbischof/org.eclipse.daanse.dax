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
package org.eclipse.daanse.dax.engine.core.sql;

import java.util.List;
import java.util.Optional;

import org.eclipse.daanse.sql.model.type.Datatype;
import org.eclipse.daanse.sql.statement.api.Expressions;
import org.eclipse.daanse.sql.statement.api.Predicates;
import org.eclipse.daanse.sql.statement.api.expression.Predicate;
import org.eclipse.daanse.sql.statement.api.expression.SqlExpression;

/**
 * BLANK-Semantik der SQL-Seite — die eine Wahrheitsquelle fuer die
 * Uebersetzung (Referenz: DAX-Referenz-PDF im Repository-Wurzelverzeichnis):
 * <ul>
 * <li>Addition/Subtraktion: BLANK verhaelt sich wie 0, aber BLANK op BLANK
 * bleibt BLANK;</li>
 * <li>Multiplikation/Division: BLANK propagiert (SQL-NULL-Semantik);</li>
 * <li>Vergleich {@code x = BLANK()}: wahr fuer NULL sowie fuer 0 bzw. den
 * Leerstring (typabhaengig);</li>
 * <li>{@code ISBLANK} entspricht {@code IS NULL}.</li>
 * </ul>
 */
public final class BlankSemantics {

    private BlankSemantics() {
    }

    /** Addition/Subtraktion mit BLANK-als-0, aber BLANK+BLANK=BLANK. */
    public static SqlExpression addOrSubtract(SqlExpression left, SqlExpression right, boolean subtract) {
        Predicate bothNull = Predicates.and(Predicates.isNull(left), Predicates.isNull(right));
        SqlExpression coalescedLeft = Expressions.coalesce(left, zero());
        SqlExpression coalescedRight = Expressions.coalesce(right, zero());
        SqlExpression sum = subtract ? Expressions.subtract(coalescedLeft, coalescedRight)
                : Expressions.add(coalescedLeft, coalescedRight);
        return new SqlExpression.Case(List.of(new SqlExpression.Case.WhenClause(bothNull, nullLiteral())),
                Optional.of(sum));
    }

    /** Vergleich gegen BLANK: NULL oder neutraler Wert des Typs. */
    public static Predicate equalsBlank(SqlExpression expression, boolean stringTyped) {
        SqlExpression neutral = stringTyped ? Expressions.literal("", Datatype.VARCHAR) : zero();
        return Predicates.or(Predicates.isNull(expression), Predicates.eq(expression, neutral));
    }

    /** ISBLANK(x). */
    public static Predicate isBlank(SqlExpression expression) {
        return Predicates.isNull(expression);
    }

    private static SqlExpression zero() {
        return Expressions.literal(0, Datatype.INTEGER);
    }

    private static SqlExpression nullLiteral() {
        return Expressions.literal(null, Datatype.INTEGER);
    }
}
