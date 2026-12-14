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

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.eclipse.daanse.dax.engine.api.DaxEngineErrorCodes;
import org.eclipse.daanse.dax.engine.api.DaxEngineException;
import org.eclipse.daanse.dax.engine.core.binder.BoundModel.BoundColumn;
import org.eclipse.daanse.dax.engine.core.plan.BoundExpression;
import org.eclipse.daanse.dax.engine.core.plan.PlanColumn;

/**
 * Zeilenweise Auswertung gebundener Ausdruecke ueber geholten Zeilen —
 * die Residual-Haelfte der hybriden Engine. BLANK ist {@code null};
 * Koerzionsregeln zentral hier (arithmetisch 0, Vergleich typabhaengig,
 * Verkettung Leerstring) — dieselbe Semantik wie {@code BlankSemantics}
 * auf der SQL-Seite.
 */
public final class ExpressionInterpreter {

    private final List<PlanColumn> columns;

    public ExpressionInterpreter(List<PlanColumn> columns) {
        this.columns = List.copyOf(columns);
    }

    /** Wertet den Ausdruck ueber einer Zeile aus; {@code null} = BLANK. */
    public Object value(BoundExpression expression, List<Object> row) {
        return switch (expression) {
            case BoundExpression.ColumnRef ref -> row.get(ordinalOf(ref.column()));
            case BoundExpression.RelatedColumnRef ref -> row.get(ordinalOf(ref.column()));
            case BoundExpression.Lit lit -> lit.value();
            case BoundExpression.Negate negate -> {
                Object v = value(negate.operand(), row);
                yield v == null ? null : toDecimal(v).negate();
            }
            case BoundExpression.Not not -> {
                Object v = value(not.operand(), row);
                yield v == null ? Boolean.TRUE : !toBoolean(v);
            }
            case BoundExpression.Binary binary -> binaryValue(binary, row);
            case BoundExpression.Call call -> callValue(call, row);
            default -> throw DaxEngineException.unsupportedConstruct(
                    "Residual-Auswertung fuer " + expression.getClass().getSimpleName()
                            + " (z. B. Kennzahl im Zeilenkontext) ist in dieser Ausbaustufe nicht verfuegbar");
        };
    }

    /** Wertet den Ausdruck als Wahrheitswert (BLANK = falsch). */
    public boolean test(BoundExpression expression, List<Object> row) {
        Object v = value(expression, row);
        return v != null && toBoolean(v);
    }

    private Object binaryValue(BoundExpression.Binary binary, List<Object> row) {
        var op = binary.operator();
        return switch (op) {
            case AND -> test(binary.left(), row) && test(binary.right(), row);
            case OR -> test(binary.left(), row) || test(binary.right(), row);
            case IN -> {
                Object needle = value(binary.left(), row);
                if (!(binary.right() instanceof BoundExpression.ValueList list)) {
                    throw DaxEngineException.unsupportedConstruct("IN ohne Werteliste");
                }
                yield list.values().stream().map(v -> value(v, row)).anyMatch(v -> blankAwareEquals(needle, v));
            }
            case EQUAL -> blankAwareEquals(value(binary.left(), row), value(binary.right(), row));
            case NOT_EQUAL -> !blankAwareEquals(value(binary.left(), row), value(binary.right(), row));
            case LESS_THAN -> compare(binary, row) < 0;
            case LESS_THAN_OR_EQUAL -> compare(binary, row) <= 0;
            case GREATER_THAN -> compare(binary, row) > 0;
            case GREATER_THAN_OR_EQUAL -> compare(binary, row) >= 0;
            case ADD, SUBTRACT -> {
                Object left = value(binary.left(), row);
                Object right = value(binary.right(), row);
                if (left == null && right == null) {
                    yield null; // BLANK op BLANK = BLANK
                }
                BigDecimal l = left == null ? BigDecimal.ZERO : toDecimal(left);
                BigDecimal r = right == null ? BigDecimal.ZERO : toDecimal(right);
                yield op == org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.ADD
                        ? l.add(r)
                        : l.subtract(r);
            }
            case MULTIPLY -> {
                Object left = value(binary.left(), row);
                Object right = value(binary.right(), row);
                yield left == null || right == null ? null : toDecimal(left).multiply(toDecimal(right));
            }
            case DIVIDE -> {
                Object left = value(binary.left(), row);
                Object right = value(binary.right(), row);
                if (left == null || right == null || toDecimal(right).signum() == 0) {
                    yield null;
                }
                yield toDecimal(left).divide(toDecimal(right), MathContext.DECIMAL64);
            }
            case CONCATENATE -> {
                Object left = value(binary.left(), row);
                Object right = value(binary.right(), row);
                yield (left == null ? "" : String.valueOf(left)) + (right == null ? "" : String.valueOf(right));
            }
            default -> throw DaxEngineException.unsupportedConstruct("Residual-Operator " + op);
        };
    }

    private Object callValue(BoundExpression.Call call, List<Object> row) {
        return switch (call.function().toUpperCase(Locale.ROOT)) {
            case "ISBLANK" -> value(call.arguments().get(0), row) == null;
            case "NOT" -> !test(call.arguments().get(0), row);
            case "IF" -> test(call.arguments().get(0), row) ? value(call.arguments().get(1), row)
                    : (call.arguments().size() > 2 ? value(call.arguments().get(2), row) : null);
            case "DIVIDE" -> {
                Object numerator = value(call.arguments().get(0), row);
                Object denominator = value(call.arguments().get(1), row);
                Object alternate = call.arguments().size() > 2 ? value(call.arguments().get(2), row) : null;
                if (numerator == null || denominator == null || toDecimal(denominator).signum() == 0) {
                    yield alternate;
                }
                yield toDecimal(numerator).divide(toDecimal(denominator), MathContext.DECIMAL64);
            }
            default -> throw DaxEngineException.unsupportedConstruct("Residual-Funktion " + call.function());
        };
    }

    /** DAX-Vergleich mit BLANK: BLANK == BLANK, BLANK == 0, BLANK == "". */
    static boolean blankAwareEquals(Object left, Object right) {
        if (left == null && right == null) {
            return true;
        }
        if (left == null) {
            return isNeutral(right);
        }
        if (right == null) {
            return isNeutral(left);
        }
        if (left instanceof Number l && right instanceof Number r) {
            return toDecimal(l).compareTo(toDecimal(r)) == 0;
        }
        return Objects.equals(left, right) || String.valueOf(left).equals(String.valueOf(right));
    }

    private static boolean isNeutral(Object value) {
        if (value instanceof Number number) {
            return toDecimal(number).signum() == 0;
        }
        return "".equals(value) || Boolean.FALSE.equals(value);
    }

    private int compare(BoundExpression.Binary binary, List<Object> row) {
        Object left = value(binary.left(), row);
        Object right = value(binary.right(), row);
        return compareValues(left, right);
    }

    /** Nullsicherer Vergleich: BLANK sortiert/vergleicht als kleinster Wert. */
    @SuppressWarnings({ "unchecked", "rawtypes" })
    public static int compareValues(Object left, Object right) {
        if (left == null && right == null) {
            return 0;
        }
        if (left == null) {
            return -1;
        }
        if (right == null) {
            return 1;
        }
        if (left instanceof Number l && right instanceof Number r) {
            return toDecimal(l).compareTo(toDecimal(r));
        }
        if (left instanceof Comparable comparable && left.getClass().isInstance(right)) {
            return comparable.compareTo(right);
        }
        return String.valueOf(left).compareTo(String.valueOf(right));
    }

    private static BigDecimal toDecimal(Object value) {
        return switch (value) {
            case BigDecimal decimal -> decimal;
            case Number number -> new BigDecimal(number.toString());
            case Boolean bool -> bool ? BigDecimal.ONE : BigDecimal.ZERO;
            default -> throw new DaxEngineException(DaxEngineErrorCodes.TYPE,
                    "Kein numerischer Wert: " + value + " (" + value.getClass().getSimpleName() + ")");
        };
    }

    private static boolean toBoolean(Object value) {
        return switch (value) {
            case Boolean bool -> bool;
            case Number number -> number.doubleValue() != 0d;
            default -> throw new DaxEngineException(DaxEngineErrorCodes.TYPE, "Kein Wahrheitswert: " + value);
        };
    }

    private int ordinalOf(BoundColumn column) {
        for (int i = 0; i < columns.size(); i++) {
            if (columns.get(i).source() == column) {
                return i;
            }
        }
        throw new DaxEngineException(DaxEngineErrorCodes.INTERNAL,
                "Spalte nicht im Zeilenschema: " + column.daxName());
    }
}
