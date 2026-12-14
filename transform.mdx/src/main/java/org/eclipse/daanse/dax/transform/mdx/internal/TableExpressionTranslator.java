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
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.model.api.expression.FunctionCall;
import org.eclipse.daanse.dax.model.api.expression.Identifier;
import org.eclipse.daanse.dax.model.api.expression.LambdaExpression;
import org.eclipse.daanse.dax.model.api.expression.LetExpression;
import org.eclipse.daanse.dax.model.api.expression.Literal;
import org.eclipse.daanse.dax.model.api.expression.StringLiteral;
import org.eclipse.daanse.dax.model.api.expression.TableConstructor;
import org.eclipse.daanse.dax.model.api.expression.VariableDeclaration;
import org.eclipse.daanse.dax.transform.api.DaxErrorCodes;
import org.eclipse.daanse.dax.transform.api.DaxModelBinder.BoundColumn;
import org.eclipse.daanse.dax.transform.api.DaxModelBinder.BoundTable;
import org.eclipse.daanse.dax.transform.api.DaxTypeException;
import org.eclipse.daanse.dax.transform.api.DaxUnsupportedException;
import org.eclipse.daanse.dax.transform.mdx.TableIntrospection;
import org.eclipse.daanse.olap.api.element.Hierarchy;

/**
 * Translates the table expression of an EVALUATE into row-axis content:
 * groupBy columns, measure columns, collected filters and axis predicates.
 * Covers R-01 (table scan), R-02 (SUMMARIZECOLUMNS), R-10 (FILTER), R-11
 * (ADDCOLUMNS), R-12 (VALUES/DISTINCT/ALL) and the R-13 rollup detection;
 * everything else is rejected with its {@code DAX-UNSUP-*} code.
 */
public class TableExpressionTranslator {

    /** Row estimate above which a bare table scan without TOPN is rejected. */
    static final long UNBOUNDED_SCAN_LIMIT = 10_000;

    private final TransformContext ctx;
    private final ScalarExpressionTranslator scalars;
    private final FilterClassifier filters;

    private final List<FilterSpec> filterSpecs = new ArrayList<>();
    private final List<DaxExpression> axisPredicates = new ArrayList<>();
    private boolean nonEmpty;
    private boolean hasRollup;

    public TableExpressionTranslator(TransformContext ctx, ScalarExpressionTranslator scalars) {
        this.ctx = ctx;
        this.scalars = scalars;
        this.filters = new FilterClassifier(ctx);
    }

    public List<FilterSpec> filterSpecs() {
        return filterSpecs;
    }

    public List<DaxExpression> axisPredicates() {
        return axisPredicates;
    }

    public boolean nonEmpty() {
        return nonEmpty;
    }

    public boolean hasRollup() {
        return hasRollup;
    }

    /** Dispatches a table expression; groupBy/measure columns land in the context. */
    public void translateTable(DaxExpression expression, boolean underTopn) {
        DaxExpression expr = resolveVars(expression);
        switch (expr) {
            case Identifier identifier when identifier.parts().size() == 1 ->
                tableScan(identifier.parts().get(0), underTopn);
            case Identifier identifier ->
                throw DaxTypeException.of(DaxErrorCodes.TYPE_TABLE_EXPECTED, identifier.fullName(),
                        "a column reference is not a table expression");
            case FunctionCall call -> translateTableFunction(call, underTopn);
            case LetExpression let -> {
                Map<String, DaxExpression> scope = new HashMap<>();
                for (VariableDeclaration declaration : let.variableDeclarations()) {
                    scope.put(declaration.name().toLowerCase(Locale.ROOT), declaration.expression());
                }
                ctx.pushVarScope(scope);
                translateTable(let.returnExpression(), underTopn);
            }
            case TableConstructor constructor -> throw DaxUnsupportedException
                    .of(DaxErrorCodes.UNSUP_INLINE_TABLE, DaxConstructs.describe(constructor), "L3");
            case LambdaExpression lambda ->
                throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_LAMBDA, DaxConstructs.describe(lambda), "L3");
            // ParameterReference: ein @Parameter ist ein Wert, nie eine
            // Tabelle -> Typfehler ueber den default-Zweig
            default -> throw DaxTypeException.of(DaxErrorCodes.TYPE_TABLE_EXPECTED, DaxConstructs.describe(expr),
                    "expression is not a table expression");
        }
    }

    /** Follows single-use variable references (the PBI {@code __DS0Core} chain, R-08). */
    DaxExpression resolveVars(DaxExpression expression) {
        DaxExpression expr = expression;
        while (expr instanceof Identifier identifier && identifier.parts().size() == 1) {
            var resolved = ctx.resolveVar(identifier.parts().get(0));
            if (resolved.isEmpty()) {
                break;
            }
            expr = resolved.get();
        }
        return expr;
    }

    private void translateTableFunction(FunctionCall call, boolean underTopn) {
        String name = call.functionName().toUpperCase(Locale.ROOT);
        switch (name) {
            case "SUMMARIZECOLUMNS" -> summarizeColumns(call);
            case "FILTER" -> filterTable(call, underTopn);
            case "ADDCOLUMNS" -> addColumns(call, underTopn);
            case "VALUES", "DISTINCT", "ALL" -> columnAxis(call);
            case "TREATAS" -> throw DaxUnsupportedException
                    .of(DaxErrorCodes.UNSUP_TREATAS, DaxConstructs.describe(call), "L3");
            case "USERELATIONSHIP" -> throw DaxUnsupportedException
                    .of(DaxErrorCodes.UNSUP_USERELATIONSHIP, DaxConstructs.describe(call), "L3");
            case "CROSSFILTER" -> throw DaxUnsupportedException
                    .of(DaxErrorCodes.UNSUP_CROSSFILTER, DaxConstructs.describe(call), "L3");
            case "GENERATE", "GENERATEALL" -> throw DaxUnsupportedException
                    .of(DaxErrorCodes.UNSUP_GENERATE, DaxConstructs.describe(call), "L3");
            default -> throw DaxUnsupportedException.function(call.functionName());
        }
    }

    /** R-01: {@code EVALUATE 'Table'} → Crossjoin of the leaf level member sets. */
    private void tableScan(String tableName, boolean underTopn) {
        if (ctx.binder() instanceof TableIntrospection introspection && introspection.isFactTable(tableName)) {
            throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_FACTTABLE_SCAN, "'" + tableName + "'", "L3");
        }
        BoundTable table = ctx.binder().bindTable(tableName);
        // Attribute-style hierarchies (one leaf level each) crossjoin cleanly;
        // a drill hierarchy contributing several levels would crossjoin parents
        // with their own children - that projection is rejected.
        Set<Hierarchy> seen = new LinkedHashSet<>();
        for (BoundColumn column : table.columns()) {
            if (!seen.add(column.level().getHierarchy())) {
                throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_MULTIHIERARCHY_SCAN, "'" + tableName + "'",
                        null);
            }
        }
        if (!underTopn) {
            long estimate = 1;
            boolean known = true;
            for (BoundColumn column : table.columns()) {
                int approx = column.level().getApproxRowCount();
                if (approx <= 0) {
                    known = false;
                    break;
                }
                estimate *= approx;
            }
            if (known && estimate > UNBOUNDED_SCAN_LIMIT) {
                throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_UNBOUNDED_SCAN, "'" + tableName + "'", null);
            }
        }
        for (BoundColumn column : table.columns()) {
            ctx.addGroupBy(tableName, column.level().getName());
        }
        nonEmpty = false;
    }

    /** R-02 (+R-13 detection): argument classification of SUMMARIZECOLUMNS. */
    private void summarizeColumns(FunctionCall call) {
        List<DaxExpression> args = call.arguments();
        int i = 0;
        while (i < args.size()) {
            DaxExpression arg = args.get(i);
            if (arg instanceof Identifier identifier && identifier.parts().size() == 2) {
                ctx.addGroupBy(identifier.parts().get(0), identifier.parts().get(1));
                i++;
                continue;
            }
            if (arg instanceof FunctionCall inner
                    && "ROLLUPADDISSUBTOTAL".equalsIgnoreCase(inner.functionName())) {
                rollup(inner);
                i++;
                continue;
            }
            if (arg instanceof FunctionCall inner && "IGNORE".equalsIgnoreCase(inner.functionName())) {
                throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_IGNORE, DaxConstructs.describe(inner), "L3");
            }
            if (arg instanceof StringLiteral name) {
                if (i + 1 >= args.size()) {
                    throw DaxTypeException.of(DaxErrorCodes.TYPE_ARGCOUNT, DaxConstructs.describe(call),
                            "measure name \"" + name.value() + "\" without expression");
                }
                measurePair(name.value(), args.get(i + 1));
                i += 2;
                continue;
            }
            filterSpecs.add(filters.classify(arg));
            i++;
        }
        nonEmpty = !ctx.measureColumns().isEmpty();
    }

    /**
     * R-13: {@code ROLLUPADDISSUBTOTAL([anchor,] col, "flag", ...)} - marks
     * the contained groupBy columns as rolled up. Only the PBI shapes are
     * supported (one flag per column pair, grand-total style combination).
     */
    private void rollup(FunctionCall call) {
        List<DaxExpression> args = call.arguments();
        int i = 0;
        while (i < args.size()) {
            if (args.get(i) instanceof Identifier column && column.parts().size() == 2
                    && i + 1 < args.size() && args.get(i + 1) instanceof StringLiteral flag) {
                GroupByColumn groupBy = ctx.addGroupBy(column.parts().get(0), column.parts().get(1));
                groupBy.markRollup("[" + flag.value() + "]");
                hasRollup = true;
                i += 2;
                continue;
            }
            throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_ROLLUPADDISSUBTOTAL,
                    DaxConstructs.describe(call), "L2");
        }
    }

    /** A {@code "name", expression} measure pair (R-02/R-11, formulas via R-07). */
    private void measurePair(String name, DaxExpression expression) {
        DaxExpression expr = resolveVars(expression);
        String measureRef;
        if (expr instanceof Identifier identifier && identifier.parts().size() == 1
                && ctx.resolveVar(identifier.parts().get(0)).isEmpty()) {
            measureRef = scalars.measureRef(identifier.parts().get(0));
        } else {
            measureRef = ctx.defineMeasure(name, scalars.translateMeasureExpr(expr));
        }
        ctx.addMeasure(new MeasureColumn("[" + name + "]", measureRef));
    }

    /** R-10: {@code FILTER(T, pred)} → axis of T plus a Filter around the row set. */
    private void filterTable(FunctionCall call, boolean underTopn) {
        if (call.arguments().size() != 2) {
            throw DaxTypeException.of(DaxErrorCodes.TYPE_ARGCOUNT, DaxConstructs.describe(call),
                    "FILTER expects two arguments");
        }
        DaxExpression tableArg = resolveVars(call.arguments().get(0));
        if (tableArg instanceof Identifier identifier && identifier.parts().size() == 1
                && ctx.binder() instanceof TableIntrospection introspection
                && introspection.isFactTable(identifier.parts().get(0))) {
            throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_ROWITERATION,
                    DaxConstructs.describe(call), "L3");
        }
        translateTable(tableArg, underTopn);
        axisPredicates.add(call.arguments().get(1));
    }

    /** R-11: {@code ADDCOLUMNS(T, "n", expr, ...)} — like measure pairs but without NON EMPTY. */
    private void addColumns(FunctionCall call, boolean underTopn) {
        List<DaxExpression> args = call.arguments();
        if (args.isEmpty()) {
            throw DaxTypeException.of(DaxErrorCodes.TYPE_ARGCOUNT, DaxConstructs.describe(call),
                    "ADDCOLUMNS expects a table and name/expression pairs");
        }
        translateTable(args.get(0), underTopn);
        int i = 1;
        while (i < args.size()) {
            if (args.get(i) instanceof StringLiteral name && i + 1 < args.size()) {
                measurePair(name.value(), args.get(i + 1));
                i += 2;
                continue;
            }
            throw DaxTypeException.of(DaxErrorCodes.TYPE_ARGCOUNT, DaxConstructs.describe(call),
                    "ADDCOLUMNS expects name/expression pairs");
        }
        // ADDCOLUMNS does not remove BLANK rows
        nonEmpty = false;
    }

    /** R-12: {@code VALUES/DISTINCT/ALL('T'[col])} as an axis → the level member set. */
    private void columnAxis(FunctionCall call) {
        if (call.arguments().size() == 1 && call.arguments().get(0) instanceof Identifier identifier) {
            if (identifier.parts().size() == 2) {
                ctx.addGroupBy(identifier.parts().get(0), identifier.parts().get(1));
                nonEmpty = false;
                return;
            }
            if (identifier.parts().size() == 1 && "ALL".equalsIgnoreCase(call.functionName())) {
                tableScan(identifier.parts().get(0), true);
                return;
            }
            throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_TABLEVALUES, DaxConstructs.describe(call), "L2");
        }
        throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_TABLEVALUES, DaxConstructs.describe(call), "L2");
    }

    /** Literal helper for filter application. */
    static String literalText(Literal literal) {
        return Literals.text(literal);
    }
}
