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

import java.util.ArrayList;
import java.util.List;

import org.eclipse.daanse.dax.model.api.expression.BinaryExpression;
import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.model.api.expression.FunctionCall;
import org.eclipse.daanse.dax.model.api.expression.Identifier;
import org.eclipse.daanse.dax.model.api.expression.Literal;
import org.eclipse.daanse.dax.model.api.expression.RowConstructor;
import org.eclipse.daanse.dax.model.api.expression.TableConstructor;
import org.eclipse.daanse.dax.transform.api.DaxErrorCodes;
import org.eclipse.daanse.dax.transform.api.DaxModelBinder.BoundColumn;
import org.eclipse.daanse.dax.transform.api.DaxTypeException;
import org.eclipse.daanse.dax.transform.api.DaxUnsupportedException;

/**
 * Classifies SUMMARIZECOLUMNS filter arguments (R-03): the canonical PBI
 * shapes {@code TREATAS({...}, col)}, {@code FILTER(VALUES(col), pred)},
 * bare {@code col = value} / {@code col IN {...}}, each optionally wrapped
 * in {@code KEEPFILTERS(...)} (which is stripped without semantic change in
 * exactly this position).
 */
public class FilterClassifier {

    private final TransformContext ctx;

    public FilterClassifier(TransformContext ctx) {
        this.ctx = ctx;
    }

    public FilterSpec classify(DaxExpression argument) {
        DaxExpression arg = argument;
        while (arg instanceof FunctionCall call && "KEEPFILTERS".equalsIgnoreCase(call.functionName())
                && call.arguments().size() == 1) {
            arg = call.arguments().get(0);
        }
        if (arg instanceof FunctionCall call) {
            String name = call.functionName().toUpperCase(java.util.Locale.ROOT);
            return switch (name) {
                case "TREATAS" -> classifyTreatAs(call);
                case "FILTER" -> classifyFilter(call);
                default -> throw DaxUnsupportedException.function(call.functionName());
            };
        }
        if (arg instanceof BinaryExpression binary) {
            return classifyBinary(binary);
        }
        throw DaxTypeException.of(DaxErrorCodes.TYPE_FILTER, DaxConstructs.describe(arg),
                "filter argument shape not recognized");
    }

    /** {@code TREATAS({"EMEA", ...}, 'Table'[Column])} — constant list only. */
    private FilterSpec classifyTreatAs(FunctionCall call) {
        if (call.arguments().size() == 2
                && call.arguments().get(0) instanceof TableConstructor values
                && call.arguments().get(1) instanceof Identifier column && column.parts().size() == 2) {
            return valueList(column, literalRows(values));
        }
        throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_TREATAS, DaxConstructs.describe(call), "L3");
    }

    /** {@code FILTER(VALUES(col)|ALL(col), pred)}. */
    private FilterSpec classifyFilter(FunctionCall call) {
        if (call.arguments().size() != 2) {
            throw DaxTypeException.of(DaxErrorCodes.TYPE_ARGCOUNT, DaxConstructs.describe(call),
                    "FILTER expects two arguments");
        }
        Identifier column = columnSetFormer(call.arguments().get(0));
        if (column == null) {
            throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_ROWITERATION, DaxConstructs.describe(call), "L3");
        }
        DaxExpression predicate = call.arguments().get(1);
        if (predicate instanceof BinaryExpression binary && matchesColumn(binary.left(), column)) {
            if (binary.operator() == BinaryExpression.BinaryOperator.EQUAL
                    && binary.right() instanceof Literal literal) {
                return valueList(column, List.of(literal));
            }
            if (binary.operator() == BinaryExpression.BinaryOperator.IN
                    && binary.right() instanceof TableConstructor values) {
                return valueList(column, literalRows(values));
            }
        }
        BoundColumn bound = bind(column);
        return new FilterSpec(tableOf(column), columnOf(column), bound, FilterSpec.Kind.PREDICATE, List.of(),
                predicate);
    }

    /** Bare {@code col = literal} or {@code col IN {literals}}. */
    private FilterSpec classifyBinary(BinaryExpression binary) {
        if (binary.left() instanceof Identifier column && column.parts().size() == 2) {
            if (binary.operator() == BinaryExpression.BinaryOperator.EQUAL
                    && binary.right() instanceof Literal literal) {
                return valueList(column, List.of(literal));
            }
            if (binary.operator() == BinaryExpression.BinaryOperator.IN
                    && binary.right() instanceof TableConstructor values) {
                return valueList(column, literalRows(values));
            }
            BoundColumn bound = bind(column);
            return new FilterSpec(tableOf(column), columnOf(column), bound, FilterSpec.Kind.PREDICATE, List.of(),
                    binary);
        }
        throw DaxTypeException.of(DaxErrorCodes.TYPE_FILTER, DaxConstructs.describe(binary),
                "filter predicate must target a column");
    }

    private FilterSpec valueList(Identifier column, List<Literal> literals) {
        BoundColumn bound = bind(column);
        for (Literal literal : literals) {
            Literals.checkFilterType(bound, literal);
        }
        FilterSpec.Kind kind = literals.size() == 1 ? FilterSpec.Kind.EQUALITY : FilterSpec.Kind.IN_LIST;
        return new FilterSpec(tableOf(column), columnOf(column), bound, kind, literals, null);
    }

    private BoundColumn bind(Identifier column) {
        return ctx.binder().bindColumn(tableOf(column), columnOf(column));
    }

    private static String tableOf(Identifier column) {
        return column.parts().get(0);
    }

    private static String columnOf(Identifier column) {
        return column.parts().get(1);
    }

    /** VALUES/DISTINCT/ALL over a two-part column reference, else {@code null}. */
    static Identifier columnSetFormer(DaxExpression expression) {
        if (expression instanceof FunctionCall call && call.arguments().size() == 1) {
            String name = call.functionName().toUpperCase(java.util.Locale.ROOT);
            if (("VALUES".equals(name) || "DISTINCT".equals(name) || "ALL".equals(name))
                    && call.arguments().get(0) instanceof Identifier column && column.parts().size() == 2) {
                return column;
            }
        }
        return null;
    }

    private static boolean matchesColumn(DaxExpression expression, Identifier column) {
        return expression instanceof Identifier other && other.parts().size() == 2
                && other.parts().get(0).equalsIgnoreCase(column.parts().get(0))
                && other.parts().get(1).equalsIgnoreCase(column.parts().get(1));
    }

    private static List<Literal> literalRows(TableConstructor constructor) {
        List<Literal> literals = new ArrayList<>();
        for (RowConstructor row : constructor.rows()) {
            if (row.columns().size() != 1 || !(row.columns().get(0) instanceof Literal literal)) {
                throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_INLINE_TABLE,
                        DaxConstructs.describe(constructor), "L3");
            }
            literals.add(literal);
        }
        return literals;
    }
}
