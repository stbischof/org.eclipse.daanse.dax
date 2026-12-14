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
import java.util.Optional;
import java.util.Set;

import org.eclipse.daanse.dax.model.api.expression.BinaryExpression;
import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.model.api.expression.FunctionCall;
import org.eclipse.daanse.dax.model.api.expression.Identifier;
import org.eclipse.daanse.dax.model.api.expression.LambdaExpression;
import org.eclipse.daanse.dax.model.api.expression.LetExpression;
import org.eclipse.daanse.dax.model.api.expression.Literal;
import org.eclipse.daanse.dax.model.api.expression.NumericLiteral;
import org.eclipse.daanse.dax.model.api.expression.StringLiteral;
import org.eclipse.daanse.dax.model.api.expression.TableConstructor;
import org.eclipse.daanse.dax.model.api.expression.VariableDeclaration;
import org.eclipse.daanse.dax.transform.api.DaxBindException;
import org.eclipse.daanse.dax.transform.api.DaxErrorCodes;
import org.eclipse.daanse.dax.transform.api.DaxModelBinder.BoundColumn;
import org.eclipse.daanse.dax.transform.api.DaxTypeException;
import org.eclipse.daanse.dax.transform.api.DaxUnsupportedException;
import org.eclipse.daanse.olap.api.element.Hierarchy;
import org.eclipse.daanse.olap.api.element.Level;
import org.eclipse.daanse.olap.api.element.LevelType;
import org.eclipse.daanse.olap.api.element.Member;

/**
 * Translates DAX scalar expressions to MDX scalar text: the shared basis of
 * R-07 (DEFINE MEASURE), R-09/R-16 (CALCULATE with overlays), R-10
 * (predicates), R-14 (basic time intelligence) and R-15 (SUMX/AVERAGEX over
 * column sets). Untranslatable subexpressions fault with their
 * {@code DAX-*} code and abort the whole query - no silent partial results.
 */
public class ScalarExpressionTranslator {

    /** Functions that are recognized but never translatable (R-17/R-18 and friends). */
    private static final Map<String, String> REJECTIONS = new HashMap<>();
    static {
        REJECTIONS.put("TREATAS", DaxErrorCodes.UNSUP_TREATAS);
        REJECTIONS.put("USERELATIONSHIP", DaxErrorCodes.UNSUP_USERELATIONSHIP);
        REJECTIONS.put("CROSSFILTER", DaxErrorCodes.UNSUP_CROSSFILTER);
        REJECTIONS.put("GENERATE", DaxErrorCodes.UNSUP_GENERATE);
        REJECTIONS.put("GENERATEALL", DaxErrorCodes.UNSUP_GENERATE);
        REJECTIONS.put("RANKX", DaxErrorCodes.UNSUP_RANKX);
        REJECTIONS.put("IGNORE", DaxErrorCodes.UNSUP_IGNORE);
        REJECTIONS.put("KEEPFILTERS", DaxErrorCodes.UNSUP_KEEPFILTERS);
        REJECTIONS.put("ROLLUPADDISSUBTOTAL", DaxErrorCodes.UNSUP_ROLLUPADDISSUBTOTAL);
        REJECTIONS.put("ISSUBTOTAL", DaxErrorCodes.UNSUP_ROLLUPADDISSUBTOTAL);
        REJECTIONS.put("DATESBETWEEN", DaxErrorCodes.UNSUP_TIMEINTEL);
        REJECTIONS.put("DATESINPERIOD", DaxErrorCodes.UNSUP_TIMEINTEL);
        REJECTIONS.put("SAMEPERIODLASTYEAR", DaxErrorCodes.UNSUP_TIMEINTEL);
        REJECTIONS.put("DATESYTD", DaxErrorCodes.UNSUP_TIMEINTEL);
        REJECTIONS.put("DATEADD", DaxErrorCodes.UNSUP_TIMEINTEL);
    }

    private enum Mode {
        /** Expression evaluated in a cell context (WITH MEMBER body). */
        MEASURE,
        /** Expression evaluated per set element (Filter condition). */
        PREDICATE
    }

    private enum ValueAccess {
        CAPTION("Member_Caption"), VALUE("MemberValue");

        private final String property;

        ValueAccess(String property) {
            this.property = property;
        }
    }

    private final TransformContext ctx;
    /** Depth of CALCULATE processing, for the VAR-in-CALCULATE rejection (R-08). */
    private int calculateDepth;

    public ScalarExpressionTranslator(TransformContext ctx) {
        this.ctx = ctx;
    }

    /** Translates a measure body (R-07, R-09, R-14, R-15). */
    public String translateMeasureExpr(DaxExpression expression) {
        return translate(expression, Mode.MEASURE, null);
    }

    /** Translates a predicate over set elements (R-03 non-equality, R-10). */
    public String translatePredicate(DaxExpression expression) {
        return translate(expression, Mode.PREDICATE, null);
    }

    private String translate(DaxExpression expression, Mode mode, ValueAccess accessHint) {
        return switch (expression) {
            case Literal literal -> Literals.mdx(literal);
            case Identifier identifier -> translateIdentifier(identifier, mode, accessHint);
            case BinaryExpression binary -> translateBinary(binary, mode);
            case org.eclipse.daanse.dax.model.api.expression.UnaryExpression unary ->
                translateUnary(unary, mode);
            case FunctionCall call -> translateFunction(call, mode);
            case LetExpression let -> translateLet(let, mode);
            case LambdaExpression lambda ->
                throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_LAMBDA, DaxConstructs.describe(lambda), "L3");
            case TableConstructor constructor -> throw DaxUnsupportedException
                    .of(DaxErrorCodes.UNSUP_INLINE_TABLE, DaxConstructs.describe(constructor), "L3");
            case org.eclipse.daanse.dax.model.api.expression.ParameterReference parameter ->
                Literals.mdxParameterValue(parameter.name(), ctx.parameter(parameter.name()));
        };
    }

    private String translateIdentifier(Identifier identifier, Mode mode, ValueAccess accessHint) {
        List<String> parts = identifier.parts();
        if (parts.size() == 1) {
            String name = parts.get(0);
            Optional<DaxExpression> var = ctx.resolveVar(name);
            if (var.isPresent()) {
                if (calculateDepth > 0) {
                    throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_VAR_IN_CALCULATE, name, "L2");
                }
                return translate(var.get(), mode, accessHint);
            }
            return measureRef(name);
        }
        if (parts.size() == 2) {
            BoundColumn column = ctx.binder().bindColumn(parts.get(0), parts.get(1));
            ValueAccess access = accessHint != null ? accessHint
                    : (mode == Mode.PREDICATE ? ValueAccess.VALUE : ValueAccess.CAPTION);
            return currentMemberAccess(column, access);
        }
        throw DaxBindException.variantNotSupported(identifier.fullName());
    }

    /** A measure reference: DEFINE'd measures shadow catalog measures. */
    String measureRef(String measureName) {
        return ctx.definedMeasure(measureName)
                .orElseGet(() -> ctx.binder().bindMeasure(measureName).mdxUniqueName());
    }

    private String currentMemberAccess(BoundColumn column, ValueAccess access) {
        return column.level().getHierarchy().getUniqueName() + ".CurrentMember." + access.property;
    }

    private String translateBinary(BinaryExpression binary, Mode mode) {
        BinaryExpression.BinaryOperator op = binary.operator();
        if (op == BinaryExpression.BinaryOperator.IN) {
            throw DaxTypeException.of(DaxErrorCodes.TYPE_PREDICATE, DaxConstructs.describe(binary),
                    "IN is only supported in filter arguments");
        }
        ValueAccess hint = hintFor(binary);
        String left = operand(binary.left(), mode, hint);
        String right = operand(binary.right(), mode, hint);
        if (op == BinaryExpression.BinaryOperator.POWER) {
            // MDX has no power operator; the engine offers the Power function
            return "Power(" + left + ", " + right + ")";
        }
        String mdxOp = switch (op) {
            case AND -> "AND";
            case OR -> "OR";
            case CONCATENATE -> "||";
            default -> op.getSymbol();
        };
        return left + " " + mdxOp + " " + right;
    }

    /**
     * Chooses caption vs. typed value access for column references inside a
     * comparison: string comparisons read the caption, numeric ones the
     * member value; concatenation always reads the caption.
     */
    private static ValueAccess hintFor(BinaryExpression binary) {
        if (binary.operator() == BinaryExpression.BinaryOperator.CONCATENATE) {
            return ValueAccess.CAPTION;
        }
        if (binary.left() instanceof StringLiteral || binary.right() instanceof StringLiteral) {
            return ValueAccess.CAPTION;
        }
        if (binary.left() instanceof NumericLiteral || binary.right() instanceof NumericLiteral) {
            return ValueAccess.VALUE;
        }
        return null;
    }

    private String operand(DaxExpression expression, Mode mode, ValueAccess hint) {
        String text = translate(expression, mode, hint);
        if (expression instanceof BinaryExpression) {
            return "(" + text + ")";
        }
        return text;
    }

    private String translateUnary(org.eclipse.daanse.dax.model.api.expression.UnaryExpression unary, Mode mode) {
        String operand = operand(unary.operand(), mode, null);
        return switch (unary.operator()) {
            case PLUS -> operand;
            case MINUS -> "-" + operand;
            case NOT -> "NOT " + operand;
        };
    }

    private String translateLet(LetExpression let, Mode mode) {
        Map<String, DaxExpression> scope = new HashMap<>();
        for (VariableDeclaration declaration : let.variableDeclarations()) {
            scope.put(declaration.name().toLowerCase(Locale.ROOT), declaration.expression());
        }
        ctx.pushVarScope(scope);
        try {
            return translate(let.returnExpression(), mode, null);
        } finally {
            ctx.popVarScope();
        }
    }

    private String translateFunction(FunctionCall call, Mode mode) {
        String name = call.functionName().toUpperCase(Locale.ROOT);
        List<DaxExpression> args = call.arguments();
        return switch (name) {
            case "DIVIDE" -> translateDivide(args, mode);
            case "IF" -> translateIf(args, mode);
            case "ISBLANK" -> "ISEMPTY(" + translate(single(call), mode, null) + ")";
            case "BLANK" -> "NULL";
            case "AND" -> "(" + translate(arg(call, 0), mode, null) + " AND " + translate(arg(call, 1), mode, null)
                    + ")";
            case "OR" -> "(" + translate(arg(call, 0), mode, null) + " OR " + translate(arg(call, 1), mode, null)
                    + ")";
            case "SUM", "MIN", "MAX", "COUNT", "COUNTA", "AVERAGE" -> aggregateOverColumn(call);
            case "DISTINCTCOUNT" -> "Count(" + existingColumnSet(single(call), true) + ")";
            case "COUNTROWS" -> translateCountRows(call);
            case "CALCULATE" -> translateCalculate(call, mode);
            case "TOTALYTD" -> translateTotalToDate(call, mode, LevelType.TIME_YEARS);
            case "TOTALQTD" -> translateTotalToDate(call, mode, LevelType.TIME_QUARTERS);
            case "TOTALMTD" -> translateTotalToDate(call, mode, LevelType.TIME_MONTHS);
            case "SUMX" -> translateIterator(call, mode, "Sum");
            case "AVERAGEX" -> translateIterator(call, mode, "Avg");
            case "VALUES", "DISTINCT" -> throw DaxUnsupportedException
                    .of(DaxErrorCodes.UNSUP_TABLEVALUES, DaxConstructs.describe(call), "L2");
            default -> {
                String rejection = REJECTIONS.get(name);
                if (rejection != null) {
                    throw DaxUnsupportedException.of(rejection, DaxConstructs.describe(call), null);
                }
                throw DaxUnsupportedException.function(call.functionName());
            }
        };
    }

    /** {@code DIVIDE(a, b[, alt])} expands BLANK-safe (DAX returns BLANK/alt on 0/BLANK denominator). */
    private String translateDivide(List<DaxExpression> args, Mode mode) {
        if (args.size() < 2 || args.size() > 3) {
            throw DaxTypeException.of(DaxErrorCodes.TYPE_ARGCOUNT, "DIVIDE(...)",
                    "DIVIDE expects two or three arguments");
        }
        String numerator = operand(args.get(0), mode, null);
        String denominator = operand(args.get(1), mode, null);
        String alternative = args.size() == 3 ? translate(args.get(2), mode, null) : "NULL";
        return "IIF(" + denominator + " = 0 OR ISEMPTY(" + denominator + "),\n        " + alternative + ",\n        "
                + numerator + " / " + denominator + ")";
    }

    private String translateIf(List<DaxExpression> args, Mode mode) {
        if (args.size() < 2 || args.size() > 3) {
            throw DaxTypeException.of(DaxErrorCodes.TYPE_ARGCOUNT, "IF(...)", "IF expects two or three arguments");
        }
        String condition = translate(args.get(0), Mode.PREDICATE, null);
        String thenValue = translate(args.get(1), mode, null);
        String elseValue = args.size() == 3 ? translate(args.get(2), mode, null) : "NULL";
        return "IIF(" + condition + ", " + thenValue + ", " + elseValue + ")";
    }

    /**
     * Basic aggregates over a column ({@code SUM('Sales'[Sales])}) are only
     * translatable when the column maps to a catalog measure of that name -
     * MDX cannot aggregate raw fact columns.
     */
    private String aggregateOverColumn(FunctionCall call) {
        DaxExpression argument = single(call);
        if (argument instanceof Identifier identifier && identifier.parts().size() == 2) {
            return measureRef(identifier.parts().get(1));
        }
        throw DaxUnsupportedException.function(call.functionName());
    }

    private String translateCountRows(FunctionCall call) {
        String set = existingColumnSet(single(call), true);
        return "Count(" + set + ")";
    }

    /**
     * The set of a column-set former (VALUES/DISTINCT/ALL/SUMMARIZE over a
     * column). VALUES/DISTINCT respect the filter context, hence
     * {@code Existing}; ALL deliberately does not (R-12).
     */
    private String existingColumnSet(DaxExpression expression, boolean faultOnMiss) {
        if (expression instanceof FunctionCall call) {
            String name = call.functionName().toUpperCase(Locale.ROOT);
            List<DaxExpression> args = call.arguments();
            if (("VALUES".equals(name) || "DISTINCT".equals(name)) && args.size() == 1) {
                BoundColumn column = boundColumn(args.get(0));
                if (column != null) {
                    return "Existing " + column.mdxUniqueName() + ".Members";
                }
                throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_TABLEVALUES, DaxConstructs.describe(call),
                        "L2");
            }
            if ("ALL".equals(name) && args.size() == 1) {
                BoundColumn column = boundColumn(args.get(0));
                if (column != null) {
                    return column.mdxUniqueName() + ".Members";
                }
            }
            if ("SUMMARIZE".equals(name) && args.size() == 2) {
                BoundColumn column = boundColumn(args.get(1));
                if (column != null) {
                    return "Existing " + column.mdxUniqueName() + ".Members";
                }
            }
        }
        if (faultOnMiss) {
            throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_ROWITERATION, DaxConstructs.describe(expression),
                    "L3");
        }
        return null;
    }

    private BoundColumn boundColumn(DaxExpression expression) {
        if (expression instanceof Identifier identifier && identifier.parts().size() == 2) {
            return ctx.binder().bindColumn(identifier.parts().get(0), identifier.parts().get(1));
        }
        return null;
    }

    /** R-15: {@code SUMX/AVERAGEX(columnSet, scalar)} → {@code Sum/Avg(set, expr)}. */
    private String translateIterator(FunctionCall call, Mode mode, String mdxFunction) {
        if (call.arguments().size() != 2) {
            throw DaxTypeException.of(DaxErrorCodes.TYPE_ARGCOUNT, DaxConstructs.describe(call),
                    call.functionName() + " expects two arguments");
        }
        String set = existingColumnSet(call.arguments().get(0), false);
        if (set == null) {
            throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_ITERATOR, DaxConstructs.describe(call), "L3");
        }
        String scalar = translate(call.arguments().get(1), mode, null);
        return mdxFunction + "(" + set + ", " + scalar + ")";
    }

    /** R-14: {@code TOTALYTD(expr, dates)} → {@code Aggregate(PeriodsToDate(...), expr)}. */
    private String translateTotalToDate(FunctionCall call, Mode mode, LevelType anchorType) {
        List<DaxExpression> args = call.arguments();
        if (args.size() == 3 && args.get(2) instanceof StringLiteral) {
            throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_FISCALYEAR, DaxConstructs.describe(call), null);
        }
        if (args.size() != 2) {
            throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_TIMEINTEL, DaxConstructs.describe(call), "L2");
        }
        TimeAnchor anchor = timeAnchor(args.get(1), anchorType);
        String expression = translate(args.get(0), mode, null);
        return "Aggregate(\n      PeriodsToDate(" + anchor.anchorLevelUniqueName + ", "
                + anchor.hierarchyUniqueName + ".CurrentMember),\n      " + expression + ")";
    }

    /** Binds a {@code dates} argument to the cube's time hierarchy (else {@code DAX-BIND-TIMEDIM}). */
    private TimeAnchor timeAnchor(DaxExpression datesArgument, LevelType anchorType) {
        BoundColumn column = boundColumn(datesArgument);
        if (column == null) {
            throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_TIMEINTEL, DaxConstructs.describe(datesArgument),
                    "L2");
        }
        Level level = column.level();
        Hierarchy hierarchy = level.getHierarchy();
        boolean time = (level.getLevelType() != null && level.getLevelType().isTime())
                || hierarchy.getDimension().getDimensionType() == org.eclipse.daanse.olap.api.element.DimensionType.TIME_DIMENSION;
        if (!time) {
            throw DaxBindException.noTimeDimension(DaxConstructs.describe(datesArgument));
        }
        for (Level candidate : hierarchy.getLevels()) {
            if (candidate.getLevelType() == anchorType) {
                return new TimeAnchor(candidate.getUniqueName(), hierarchy.getUniqueName());
            }
        }
        throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_TIMEINTEL, DaxConstructs.describe(datesArgument),
                "L2");
    }

    private record TimeAnchor(String anchorLevelUniqueName, String hierarchyUniqueName) {
    }

    /**
     * R-09/R-16: CALCULATE with simple column filters becomes a tuple
     * overlay (coordinate overwrite - exactly CALCULATE's replace-filter
     * semantics); multi-value filters become {@code Aggregate} over the set;
     * ALL/ALLEXCEPT overlay All members; basic time sets aggregate over
     * their period set.
     */
    private String translateCalculate(FunctionCall call, Mode mode) {
        if (call.arguments().isEmpty()) {
            throw DaxTypeException.of(DaxErrorCodes.TYPE_ARGCOUNT, "CALCULATE(...)",
                    "CALCULATE expects at least one argument");
        }
        if (call.arguments().size() == 1) {
            throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_CONTEXTTRANSITION,
                    DaxConstructs.describe(call), "L3");
        }
        calculateDepth++;
        try {
            DaxExpression base = call.arguments().get(0);
            List<String> overlayMembers = new ArrayList<>();
            List<String> aggregateSets = new ArrayList<>();
            for (DaxExpression filter : call.arguments().subList(1, call.arguments().size())) {
                classifyCalculateFilter(filter, overlayMembers, aggregateSets);
            }
            String baseText = translate(base, mode, null);
            String result;
            if (!overlayMembers.isEmpty()) {
                boolean simpleBase = base instanceof Identifier identifier && identifier.parts().size() == 1;
                if (!simpleBase) {
                    throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_CALCULATE_FILTER,
                            DaxConstructs.describe(call), "L2");
                }
                result = "(" + baseText + ", " + String.join(", ", overlayMembers) + ")";
            } else {
                result = baseText;
            }
            for (String set : aggregateSets) {
                result = "Aggregate(" + set + ", " + result + ")";
            }
            return result;
        } finally {
            calculateDepth--;
        }
    }

    private void classifyCalculateFilter(DaxExpression filter, List<String> overlayMembers,
            List<String> aggregateSets) {
        if (filter instanceof FunctionCall call) {
            String name = call.functionName().toUpperCase(Locale.ROOT);
            switch (name) {
                case "KEEPFILTERS" -> throw DaxUnsupportedException
                        .of(DaxErrorCodes.UNSUP_KEEPFILTERS, DaxConstructs.describe(call), "L2");
                case "ALL" -> {
                    overlayMembers.addAll(allOverlay(call.arguments()));
                    return;
                }
                case "ALLEXCEPT" -> {
                    overlayMembers.addAll(allExceptOverlay(call.arguments()));
                    return;
                }
                case "SAMEPERIODLASTYEAR" -> {
                    TimeAnchor anchor = timeAnchor(singleArg(call), LevelType.TIME_YEARS);
                    aggregateSets.add("ParallelPeriod(" + anchor.anchorLevelUniqueName + ", 1, "
                            + anchor.hierarchyUniqueName + ".CurrentMember)");
                    return;
                }
                case "DATESYTD" -> {
                    TimeAnchor anchor = timeAnchor(singleArg(call), LevelType.TIME_YEARS);
                    aggregateSets.add("PeriodsToDate(" + anchor.anchorLevelUniqueName + ", "
                            + anchor.hierarchyUniqueName + ".CurrentMember)");
                    return;
                }
                case "DATEADD" -> {
                    aggregateSets.add(dateAddSet(call));
                    return;
                }
                default -> {
                    String rejection = REJECTIONS.get(name);
                    if (rejection != null) {
                        throw DaxUnsupportedException.of(rejection, DaxConstructs.describe(call), "L3");
                    }
                    throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_CALCULATE_FILTER,
                            DaxConstructs.describe(call), "L3");
                }
            }
        }
        if (filter instanceof BinaryExpression binary && binary.left() instanceof Identifier column
                && column.parts().size() == 2) {
            BoundColumn bound = ctx.binder().bindColumn(column.parts().get(0), column.parts().get(1));
            if (binary.operator() == BinaryExpression.BinaryOperator.EQUAL
                    && binary.right() instanceof Literal literal) {
                Literals.checkFilterType(bound, literal);
                Optional<Member> member = ctx.lookupMemberByValue(bound, Literals.text(literal));
                if (member.isPresent()) {
                    overlayMembers.add(member.get().getUniqueName());
                } else {
                    aggregateSets.add("{}");
                }
                return;
            }
            if (binary.operator() == BinaryExpression.BinaryOperator.IN
                    && binary.right() instanceof TableConstructor values) {
                List<String> members = new ArrayList<>();
                for (var row : values.rows()) {
                    if (row.columns().size() == 1 && row.columns().get(0) instanceof Literal literal) {
                        Literals.checkFilterType(bound, literal);
                        ctx.lookupMemberByValue(bound, Literals.text(literal))
                                .ifPresent(member -> members.add(member.getUniqueName()));
                    } else {
                        throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_INLINE_TABLE,
                                DaxConstructs.describe(filter), "L3");
                    }
                }
                aggregateSets.add(SetExpr.explicit(members).text());
                return;
            }
        }
        throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_CALCULATE_FILTER, DaxConstructs.describe(filter),
                "L2");
    }

    /** {@code DATEADD(dates, -1, YEAR)} → {@code ParallelPeriod(yearLevel, 1, ...)}. */
    private String dateAddSet(FunctionCall call) {
        List<DaxExpression> args = call.arguments();
        boolean minusOneYear = args.size() == 3
                && args.get(2) instanceof Identifier unit && "YEAR".equalsIgnoreCase(unit.fullName())
                && isMinusOne(args.get(1));
        if (!minusOneYear) {
            throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_TIMEINTEL, DaxConstructs.describe(call), "L2");
        }
        TimeAnchor anchor = timeAnchor(args.get(0), LevelType.TIME_YEARS);
        return "ParallelPeriod(" + anchor.anchorLevelUniqueName + ", 1, " + anchor.hierarchyUniqueName
                + ".CurrentMember)";
    }

    private static boolean isMinusOne(DaxExpression expression) {
        if (expression instanceof org.eclipse.daanse.dax.model.api.expression.UnaryExpression unary
                && unary.operator() == org.eclipse.daanse.dax.model.api.expression.UnaryExpression.UnaryOperator.MINUS
                && unary.operand() instanceof NumericLiteral literal) {
            return literal.value().intValue() == 1;
        }
        if (expression instanceof NumericLiteral literal) {
            return literal.value().intValue() == -1;
        }
        return false;
    }

    /** R-16: ALL('Table') / ALL('T'[col]) → All-member overlay per hierarchy. */
    private List<String> allOverlay(List<DaxExpression> args) {
        if (args.size() != 1 || !(args.get(0) instanceof Identifier identifier)) {
            throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_CALCULATE_FILTER, "ALL(...)", "L2");
        }
        if (identifier.parts().size() == 2) {
            BoundColumn column = ctx.binder().bindColumn(identifier.parts().get(0), identifier.parts().get(1));
            return List.of(allMemberOf(column.level().getHierarchy()));
        }
        return hierarchiesOfTable(identifier.parts().get(0)).stream().map(this::allMemberOf).toList();
    }

    /** {@code ALLEXCEPT('T', 'T'[c], ...)} → All overlay for every hierarchy of T except those of the columns. */
    private List<String> allExceptOverlay(List<DaxExpression> args) {
        if (args.size() < 2 || !(args.get(0) instanceof Identifier table) || table.parts().size() != 1) {
            throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_CALCULATE_FILTER, "ALLEXCEPT(...)", "L2");
        }
        Set<Hierarchy> excluded = new LinkedHashSet<>();
        for (DaxExpression arg : args.subList(1, args.size())) {
            if (!(arg instanceof Identifier column) || column.parts().size() != 2) {
                throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_CALCULATE_FILTER, "ALLEXCEPT(...)", "L2");
            }
            excluded.add(ctx.binder().bindColumn(column.parts().get(0), column.parts().get(1)).level()
                    .getHierarchy());
        }
        List<String> overlays = new ArrayList<>();
        for (Hierarchy hierarchy : hierarchiesOfTable(table.parts().get(0))) {
            if (!excluded.contains(hierarchy)) {
                overlays.add(allMemberOf(hierarchy));
            }
        }
        return overlays;
    }

    private List<Hierarchy> hierarchiesOfTable(String tableName) {
        Set<Hierarchy> hierarchies = new LinkedHashSet<>();
        for (BoundColumn column : ctx.binder().bindTable(tableName).columns()) {
            hierarchies.add(column.level().getHierarchy());
        }
        return List.copyOf(hierarchies);
    }

    private String allMemberOf(Hierarchy hierarchy) {
        Member allMember = hierarchy.getAllMember();
        if (allMember == null) {
            throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_CALCULATE_FILTER,
                    hierarchy.getUniqueName(), "L2");
        }
        return allMember.getUniqueName();
    }

    private static DaxExpression single(FunctionCall call) {
        if (call.arguments().size() != 1) {
            throw DaxTypeException.of(DaxErrorCodes.TYPE_ARGCOUNT, DaxConstructs.describe(call),
                    call.functionName() + " expects one argument");
        }
        return call.arguments().get(0);
    }

    private static DaxExpression singleArg(FunctionCall call) {
        return single(call);
    }

    private static DaxExpression arg(FunctionCall call, int index) {
        if (call.arguments().size() <= index) {
            throw DaxTypeException.of(DaxErrorCodes.TYPE_ARGCOUNT, DaxConstructs.describe(call),
                    call.functionName() + " is missing argument " + (index + 1));
        }
        return call.arguments().get(index);
    }
}
