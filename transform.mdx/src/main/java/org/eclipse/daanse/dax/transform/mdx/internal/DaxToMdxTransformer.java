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

import org.eclipse.daanse.dax.model.api.DaxStatement;
import org.eclipse.daanse.dax.model.api.DefineClause;
import org.eclipse.daanse.dax.model.api.DefineColumnClause;
import org.eclipse.daanse.dax.model.api.DefineMeasureClause;
import org.eclipse.daanse.dax.model.api.DefineTableClause;
import org.eclipse.daanse.dax.model.api.DefineVarClause;
import org.eclipse.daanse.dax.model.api.EvaluateStatement;
import org.eclipse.daanse.dax.model.api.OrderByClause;
import org.eclipse.daanse.dax.model.api.OrderByItem;
import org.eclipse.daanse.dax.model.api.StartAtClause;
import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.model.api.expression.FunctionCall;
import org.eclipse.daanse.dax.model.api.expression.Identifier;
import org.eclipse.daanse.dax.model.api.expression.NumericLiteral;
import org.eclipse.daanse.dax.transform.api.ColumnPlan;
import org.eclipse.daanse.dax.transform.api.ColumnSource;
import org.eclipse.daanse.dax.transform.api.DaxErrorCodes;
import org.eclipse.daanse.dax.transform.api.DaxTransformationResult;
import org.eclipse.daanse.dax.transform.api.DaxTypeException;
import org.eclipse.daanse.dax.transform.api.DaxUnsupportedException;
import org.eclipse.daanse.sql.model.type.Datatype;
import org.eclipse.daanse.olap.api.element.Member;

/**
 * Orchestrates one DAX-to-MDX transformation: DEFINE clauses (R-07/R-08),
 * the table expression via {@link TableExpressionTranslator}, filter
 * application (R-03), TOPN (R-04), ORDER BY (R-05), START AT (R-06), the
 * rollup union (R-13) and the final emit including the column plan.
 */
public class DaxToMdxTransformer {

    private final TransformContext ctx;
    private final ScalarExpressionTranslator scalars;
    private final TableExpressionTranslator tables;

    public DaxToMdxTransformer(TransformContext ctx) {
        this.ctx = ctx;
        this.scalars = new ScalarExpressionTranslator(ctx);
        this.tables = new TableExpressionTranslator(ctx, scalars);
    }

    public DaxTransformationResult transform(DaxStatement statement) {
        // one MDX SELECT yields one result table, so a batch of EVALUATE
        // statements cannot be served by a single conversion
        if (statement.evaluateStatements().size() > 1) {
            throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_MULTI_EVALUATE,
                    statement.evaluateStatements().size() + " EVALUATE statements in one query", null);
        }
        if (statement.defineClauses().isEmpty()) {
            return transformEvaluate(statement.evaluateStatements().get(0));
        }
        return transformDefine(statement);
    }

    private DaxTransformationResult transformDefine(DaxStatement statement) {
        Map<String, DaxExpression> queryVars = new HashMap<>();
        for (DefineClause clause : statement.defineClauses()) {
            switch (clause) {
                case DefineVarClause var -> queryVars.put(var.name().toLowerCase(Locale.ROOT), var.expression());
                case DefineMeasureClause measure -> {
                    // register lazily below, after all VARs are visible
                }
                case DefineTableClause table -> throw DaxUnsupportedException
                        .of(DaxErrorCodes.UNSUP_DEFINE_TABLE, table.toString(), "L3");
                case DefineColumnClause column -> throw DaxUnsupportedException
                        .of(DaxErrorCodes.UNSUP_DEFINE_COLUMN, column.toString(), "L3");
                default -> throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_STATEMENT, clause.toString(), null);
            }
        }
        ctx.pushVarScope(queryVars);
        for (DefineClause clause : statement.defineClauses()) {
            if (clause instanceof DefineMeasureClause measure) {
                // the DAX home table is irrelevant for MDX (measures live in
                // [Measures]); it only matters for result column names
                ctx.defineMeasure(measure.measureName(), scalars.translateMeasureExpr(measure.expression()));
            }
        }
        return transformEvaluate(statement.evaluateStatements().get(0));
    }

    private DaxTransformationResult transformEvaluate(EvaluateStatement evaluate) {
        // R-04: peel TOPN wrappers (outermost first), following VAR chains (R-08)
        List<TopnSpec> topnSpecs = new ArrayList<>();
        DaxExpression tableExpression = tables.resolveVars(evaluate.tableExpression());
        while (tableExpression instanceof FunctionCall call && "TOPN".equalsIgnoreCase(call.functionName())) {
            topnSpecs.add(topnSpec(call));
            tableExpression = tables.resolveVars(call.arguments().get(1));
        }

        tables.translateTable(tableExpression, !topnSpecs.isEmpty());

        // R-03: filters classified before axis building
        for (FilterSpec filter : tables.filterSpecs()) {
            applyFilter(filter);
        }

        SetExpr rows = buildRows();
        boolean nonEmptyKeyword = tables.nonEmpty();
        SetExpr measuresSet = measuresSet();

        // R-10: axis predicates wrap the plain row set
        for (DaxExpression predicate : tables.axisPredicates()) {
            rows = rows.filter(scalars.translatePredicate(predicate));
        }

        // R-04: TopCount(NonEmpty(set, measures), n, expr); axis NON EMPTY is subsumed
        for (int i = topnSpecs.size() - 1; i >= 0; i--) {
            TopnSpec spec = topnSpecs.get(i);
            SetExpr base = nonEmptyKeyword ? rows.nonEmpty(measuresSet) : rows;
            nonEmptyKeyword = false;
            // a subtotal flag is no MDX measure: windowing over it degrades to
            // the Union order, so TopCount runs without an order expression
            String orderExpr = spec.orderExpression == null ? null
                    : orderCriterionForTopn(spec.orderExpression);
            rows = spec.descending ? base.topCount(spec.count, orderExpr)
                    : base.bottomCount(spec.count, orderExpr);
        }

        // R-05: nested Order, innermost = last criterion; keyword NON EMPTY would
        // reorder after the fact, so it is replaced by an inner NonEmpty(...)
        List<OrderByItem> orderBy = evaluate.orderByClause()
                .map(clause -> clause.orderByItems()).orElse(List.of());
        List<Optional<String>> itemCriteria = new ArrayList<>();
        List<OrderCriterion> criteria = new ArrayList<>();
        for (OrderByItem item : orderBy) {
            Optional<String> criterion = orderCriterion(item.expression());
            itemCriteria.add(criterion);
            if (criterion.isEmpty()) {
                continue; // subtotal flag columns: the Union order stands in for them
            }
            boolean descending = item.sortDirection().map(direction -> direction == OrderByItem.SortDirection.DESC)
                    .orElse(false);
            criteria.add(new OrderCriterion(criterion.get(), descending));
        }
        if (!criteria.isEmpty()) {
            if (nonEmptyKeyword) {
                rows = rows.nonEmpty(measuresSet);
                nonEmptyKeyword = false;
            }
            for (int i = criteria.size() - 1; i >= 0; i--) {
                rows = rows.order(criteria.get(i).expression(), criteria.get(i).descending());
            }
        }

        // R-06: value-based START AT is a Filter over the ordered set - a
        // row belongs to the result when its sort key tuple reaches the
        // start values (lexicographic >= in sort direction). Filter
        // preserves the set order, so it runs after Order.
        Optional<StartAtClause> startAt = evaluate.orderByClause().flatMap(OrderByClause::startAtClause);
        if (startAt.isPresent()) {
            rows = rows.filter(startAtPredicate(startAt.get().values(), orderBy, itemCriteria));
        }

        return emit(rows, nonEmptyKeyword);
    }

    private record TopnSpec(long count, DaxExpression orderExpression, boolean descending) {
    }

    /**
     * R-06: das lexikografische "erreicht"-Praedikat eines START AT ueber
     * die MDX-Sortierkriterien: {@code k1 >' v1 OR (k1 = v1 AND (k2 >' v2 OR
     * (k2 = v2 AND ...)))}, wobei {@code >'} in absteigender Sortierung
     * {@code <} ist. Ein Sortierschluessel ohne MDX-Kriterium
     * (Subtotal-Flag-Spalte) traegt keinen Startwert.
     */
    private String startAtPredicate(List<org.eclipse.daanse.dax.model.api.expression.StartAtValue> values,
            List<OrderByItem> orderBy, List<Optional<String>> itemCriteria) {
        String predicate = null;
        for (int i = values.size() - 1; i >= 0; i--) {
            int index = i;
            String criterion = itemCriteria.get(i).orElseThrow(() -> DaxUnsupportedException.of(
                    DaxErrorCodes.UNSUP_STARTAT, DaxConstructs.describe(orderBy.get(index).expression()), null));
            boolean descending = orderBy.get(i).sortDirection()
                    .map(direction -> direction == OrderByItem.SortDirection.DESC).orElse(false);
            String value = startAtValueMdx(values.get(i));
            String strict = criterion + (descending ? " < " : " > ") + value;
            String equal = criterion + " = " + value;
            predicate = predicate == null
                    ? "(" + strict + " OR " + equal + ")"
                    : "(" + strict + " OR (" + equal + " AND " + predicate + "))";
        }
        return predicate;
    }

    /** Ein START-AT-Wert als MDX-Skalar: Literal oder gebundener @Parameter. */
    private String startAtValueMdx(org.eclipse.daanse.dax.model.api.expression.StartAtValue value) {
        return switch (value) {
            case org.eclipse.daanse.dax.model.api.expression.Literal literal -> Literals.mdx(literal);
            case org.eclipse.daanse.dax.model.api.expression.ParameterReference parameter ->
                Literals.mdxParameterValue(parameter.name(), ctx.parameter(parameter.name()));
        };
    }

    /** TOPN order criterion, translated after the axis exists ({@code null} for flags). */
    private String orderCriterionForTopn(DaxExpression expression) {
        DaxExpression expr = tables.resolveVars(expression);
        if (expr instanceof Identifier identifier && identifier.parts().size() == 1
                && isSubtotalFlag(identifier.parts().get(0))) {
            return null;
        }
        return orderCriterion(expr).orElse(null);
    }

    private record OrderCriterion(String expression, boolean descending) {
    }

    private TopnSpec topnSpec(FunctionCall call) {
        List<DaxExpression> args = call.arguments();
        if (args.size() < 2) {
            throw DaxTypeException.of(DaxErrorCodes.TYPE_ARGCOUNT, DaxConstructs.describe(call),
                    "TOPN expects at least a count and a table");
        }
        if (!(args.get(0) instanceof NumericLiteral count)) {
            throw DaxTypeException.of(DaxErrorCodes.TYPE_ARGCOUNT, DaxConstructs.describe(call),
                    "TOPN count must be a numeric literal");
        }
        DaxExpression orderExpr = args.size() > 2 ? args.get(2) : null;
        // DAX order argument: 0/FALSE = descending (default), 1/TRUE = ascending
        boolean descending = true;
        if (args.size() > 3) {
            descending = switch (args.get(3)) {
                case Identifier direction -> !"ASC".equalsIgnoreCase(direction.fullName());
                case NumericLiteral number -> number.value().intValue() == 0;
                case org.eclipse.daanse.dax.model.api.expression.BooleanLiteral bool -> !bool.value();
                default -> true;
            };
        }
        return new TopnSpec(count.value().longValueExact(), orderExpr, descending);
    }

    /** R-03: grouped columns restrict their axis set, others land in the WHERE slicer. */
    private void applyFilter(FilterSpec filter) {
        GroupByColumn grouped = ctx.findGroupBy(filter.tableName(), filter.columnName());
        switch (filter.kind()) {
            case EQUALITY, IN_LIST -> {
                List<String> members = new ArrayList<>();
                for (var literal : filter.values()) {
                    ctx.lookupMemberByValue(filter.column(), Literals.text(literal))
                            .map(Member::getUniqueName).ifPresent(members::add);
                }
                if (grouped != null) {
                    // an unresolvable value is an empty result, not an error
                    grouped.restrictSet(SetExpr.explicit(members));
                } else if (filter.kind() == FilterSpec.Kind.EQUALITY && members.size() == 1) {
                    pendingWhereMembers.add(members.get(0));
                } else {
                    pendingWhereSets.add(SetExpr.explicit(members));
                }
            }
            case PREDICATE -> {
                String condition = scalars.translatePredicate(filter.predicate());
                if (grouped != null) {
                    grouped.restrictSet(grouped.set().filter(condition));
                } else {
                    pendingWhereSets
                            .add(SetExpr.members(filter.column().mdxUniqueName()).filter(condition));
                }
            }
        }
    }

    private final List<String> pendingWhereMembers = new ArrayList<>();
    private final List<SetExpr> pendingWhereSets = new ArrayList<>();

    /** Crossjoin of the groupBy sets, plus the rollup Union arm (R-13). */
    private SetExpr buildRows() {
        List<GroupByColumn> groupBy = ctx.groupByColumns();
        if (groupBy.isEmpty()) {
            return null;
        }
        List<SetExpr> sets = groupBy.stream().map(GroupByColumn::set).toList();
        SetExpr detail = SetExpr.crossjoin(sets);
        if (!tables.hasRollup()) {
            return detail;
        }
        Set<String> flags = new LinkedHashSet<>();
        List<SetExpr> subtotalArm = new ArrayList<>();
        for (GroupByColumn column : groupBy) {
            if (column.isRollup()) {
                flags.add(column.subtotalFlagDaxName());
                Member allMember = column.column().level().getHierarchy().getAllMember();
                if (allMember == null) {
                    throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_ROLLUPADDISSUBTOTAL,
                            column.daxName(), "L2");
                }
                subtotalArm.add(SetExpr.explicit(List.of(allMember.getUniqueName())));
            } else {
                subtotalArm.add(column.set());
            }
        }
        if (flags.size() > 1) {
            throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_ROLLUPADDISSUBTOTAL,
                    String.join(", ", flags), "L2");
        }
        return SetExpr.union(detail, SetExpr.crossjoin(subtotalArm));
    }

    private SetExpr measuresSet() {
        List<String> refs = ctx.measureColumns().stream().map(MeasureColumn::mdxMeasureRef).toList();
        return SetExpr.explicit(refs);
    }

    /** R-05 criterion: a measure reference or a grouped column's caption. */
    private Optional<String> orderCriterion(DaxExpression expression) {
        DaxExpression expr = tables.resolveVars(expression);
        if (expr instanceof Identifier identifier) {
            if (identifier.parts().size() == 1) {
                String name = identifier.parts().get(0);
                if (isSubtotalFlag(name)) {
                    return Optional.empty();
                }
                return Optional.of(scalars.measureRef(name));
            }
            if (identifier.parts().size() == 2) {
                GroupByColumn grouped = ctx.findGroupBy(identifier.parts().get(0), identifier.parts().get(1));
                if (grouped != null) {
                    return Optional.of(grouped.column().level().getHierarchy().getUniqueName()
                            + ".CurrentMember.Member_Caption");
                }
            }
        }
        return Optional.of(scalars.translateMeasureExpr(expr));
    }

    private boolean isSubtotalFlag(String name) {
        String bracketed = "[" + name + "]";
        return ctx.groupByColumns().stream()
                .anyMatch(column -> column.isRollup() && bracketed.equalsIgnoreCase(column.subtotalFlagDaxName()));
    }

    private DaxTransformationResult emit(SetExpr rows, boolean nonEmptyKeyword) {
        MdxSelectBuilder builder = new MdxSelectBuilder(ctx.cubeName());
        builder.withMembers(ctx.withMembers());
        List<MeasureColumn> measures = ctx.measureColumns();
        if (!measures.isEmpty()) {
            builder.columns(SetExpr
                    .explicit(measures.stream().map(MeasureColumn::mdxMeasureRef).toList()).text());
        }
        if (rows != null) {
            builder.rows(rows, nonEmptyKeyword);
        }
        pendingWhereMembers.forEach(builder::whereMember);
        pendingWhereSets.forEach(builder::whereSet);

        List<ColumnPlan> plan = new ArrayList<>();
        List<GroupByColumn> groupBy = ctx.groupByColumns();
        for (int i = 0; i < groupBy.size(); i++) {
            plan.add(new ColumnPlan(groupBy.get(i).daxName(), new ColumnSource.RowMember(i),
                    xsdTypeOf(groupBy.get(i))));
        }
        for (int i = 0; i < groupBy.size(); i++) {
            if (groupBy.get(i).isRollup()) {
                plan.add(new ColumnPlan(groupBy.get(i).subtotalFlagDaxName(),
                        new ColumnSource.SubtotalFlag(i), "xsd:boolean"));
            }
        }
        for (int i = 0; i < measures.size(); i++) {
            plan.add(new ColumnPlan(measures.get(i).daxName(), new ColumnSource.CellRef(i), "xsd:double"));
        }
        return new DaxTransformationResult(builder.build(), plan);
    }

    private static String xsdTypeOf(GroupByColumn column) {
        Datatype datatype = column.column().level().getDatatype();
        if (datatype == null) {
            return "xsd:string";
        }
        return switch (datatype) {
            case INTEGER, SMALLINT -> "xsd:int";
            case BIGINT -> "xsd:long";
            case NUMERIC, DECIMAL, FLOAT, REAL, DOUBLE -> "xsd:double";
            case BOOLEAN -> "xsd:boolean";
            case DATE, TIME, TIMESTAMP -> "xsd:dateTime";
            default -> "xsd:string";
        };
    }
}
