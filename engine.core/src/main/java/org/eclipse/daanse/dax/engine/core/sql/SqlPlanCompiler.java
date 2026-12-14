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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.eclipse.daanse.dax.engine.api.DaxColumnDescriptor.ResultType;
import org.eclipse.daanse.dax.engine.api.DaxEngineException;
import org.eclipse.daanse.dax.engine.core.binder.BoundModel.BoundColumn;
import org.eclipse.daanse.dax.engine.core.binder.BoundModel.BoundTable;
import org.eclipse.daanse.dax.engine.core.eval.ResidualOp;
import org.eclipse.daanse.dax.engine.core.plan.BoundExpression;
import org.eclipse.daanse.dax.engine.core.plan.LogicalPlan;
import org.eclipse.daanse.dax.engine.core.plan.LogicalPlan.OutputSortKey;
import org.eclipse.daanse.dax.engine.core.plan.LogicalPlan.SortKey;
import org.eclipse.daanse.dax.engine.core.plan.PlanColumn;
import org.eclipse.daanse.sql.dialect.api.generator.KnownFunction;
import org.eclipse.daanse.sql.model.type.BestFitColumnType;
import org.eclipse.daanse.sql.model.type.Datatype;
import org.eclipse.daanse.sql.statement.api.Expressions;
import org.eclipse.daanse.sql.statement.api.From;
import org.eclipse.daanse.sql.statement.api.Predicates;
import org.eclipse.daanse.sql.statement.api.SelectStatementBuilder;
import org.eclipse.daanse.sql.statement.api.expression.Predicate;
import org.eclipse.daanse.sql.statement.api.expression.SqlExpression;
import org.eclipse.daanse.sql.statement.api.model.ColumnAlias;
import org.eclipse.daanse.sql.statement.api.model.JoinKind;
import org.eclipse.daanse.sql.statement.api.model.SetOperation;
import org.eclipse.daanse.sql.statement.api.model.Statement;
import org.eclipse.daanse.sql.statement.api.model.TableAlias;

/**
 * Uebersetzt den {@link LogicalPlan} in das SQL-Statement-Modell des
 * sql-Repos. Sortierung, START AT und TOPN-Ties laufen bewusst als
 * Residual-Operationen ueber den geholten Zeilen (die Ergebnisse einer
 * DAX-Report-Anfrage sind klein); ein zeilenskalarer FILTER, den SQL nicht
 * abbilden kann, faellt auf der obersten Ebene ebenfalls auf die
 * Residual-Schicht zurueck.
 */
public final class SqlPlanCompiler {

    private final org.eclipse.daanse.dax.engine.core.binder.BoundModel model;

    public SqlPlanCompiler(org.eclipse.daanse.dax.engine.core.binder.BoundModel model) {
        this.model = model;
    }

    /**
     * Kompilat: Statement plus Ausgabespalten plus Residual-Operationen.
     *
     * @param statement das SQL-Statement
     * @param columns   die Ausgabespalten (Reihenfolge = Projektion)
     * @param residuals nach der Ausfuehrung anzuwendende Operationen
     */
    public record CompiledQuery(Statement statement, List<PlanColumn> columns, List<ResidualOp> residuals) {
        public CompiledQuery {
            columns = List.copyOf(columns);
            residuals = List.copyOf(residuals);
        }
    }

    /** Uebersetzung in SQL nicht moeglich (Aufloesung: Residual oder UNSUP). */
    static final class UnsupportedTranslation extends RuntimeException {
        private static final long serialVersionUID = 1L;

        UnsupportedTranslation(String message) {
            super(message);
        }
    }

    /** Flaches, noch nicht projiziertes SELECT im Aufbau. */
    private static final class SqlFrame {
        final SelectStatementBuilder builder = SelectStatementBuilder.create();
        final Map<BoundTable, TableAlias> aliases = new LinkedHashMap<>();
        final Map<String, SqlExpression> computed = new LinkedHashMap<>();
        final List<BoundColumn> groupColumns = new ArrayList<>();
        boolean aggregateContext;
        BoundTable baseTable;
        String aliasPrefix = "t";
        int aliasCounter;

        TableAlias aliasFor(BoundTable table) {
            return aliases.computeIfAbsent(table, t -> TableAlias.of(aliasPrefix + aliasCounter++));
        }
    }

    public CompiledQuery compile(LogicalPlan plan) {
        List<ResidualOp> residuals = new ArrayList<>();
        LogicalPlan core = plan;

        // Residual-Huelle abschaelen (von aussen nach innen; Anwendung in
        // umgekehrter Reihenfolge: erst Filter, dann TiesTrim/Sort/StartAt)
        List<ResidualOp> outer = new ArrayList<>();
        boolean peeled = true;
        while (peeled) {
            peeled = false;
            if (core instanceof LogicalPlan.StartAt startAt) {
                outer.add(0, new ResidualOp.StartAtFilter(startAt.keys()));
                core = startAt.input();
                peeled = true;
            } else if (core instanceof LogicalPlan.Sort sort) {
                outer.add(0, new ResidualOp.Sort(sort.keys()));
                core = sort.input();
                peeled = true;
            } else if (core instanceof LogicalPlan.TopN topN) {
                outer.add(0, new ResidualOp.TiesTrim(topN.n(), tiesKeys(topN)));
                core = topN.input();
                peeled = true;
            }
        }

        // Oberster FILTER darf residual werden, wenn SQL ihn nicht kann
        if (core instanceof LogicalPlan.Filter filter) {
            try {
                return finish(compileCore(core), core, concat(residuals, outer));
            } catch (UnsupportedTranslation fallback) {
                outer.add(0, new ResidualOp.RowPredicate(filter.predicate(), filter.input().output()));
                core = filter.input();
            }
        }
        try {
            return finish(compileCore(core), core, concat(residuals, outer));
        } catch (UnsupportedTranslation unsupported) {
            throw DaxEngineException.unsupportedConstruct(unsupported.getMessage());
        }
    }

    private static List<ResidualOp> concat(List<ResidualOp> a, List<ResidualOp> b) {
        List<ResidualOp> result = new ArrayList<>(a);
        result.addAll(b);
        return result;
    }

    private CompiledQuery finish(Statement statement, LogicalPlan core, List<ResidualOp> residuals) {
        return new CompiledQuery(statement, core.output(), residuals);
    }

    // ------------------------------------------------------------------
    // Kern-Knoten
    // ------------------------------------------------------------------

    private Statement compileCore(LogicalPlan plan) {
        if (plan instanceof LogicalPlan.SetOp setOp) {
            return compileSetOp(setOp);
        }
        SqlFrame frame = new SqlFrame();
        List<PlanColumn> output = buildFrame(plan, frame);
        // alle Ausgabespalten in Reihenfolge projizieren
        for (PlanColumn column : output) {
            frame.builder.project(expressionFor(column, frame), bestFit(column.type()),
                    ColumnAlias.of(sqlAlias(column, output.indexOf(column))));
        }
        return frame.builder.build();
    }

    private Statement compileSetOp(LogicalPlan.SetOp setOp) {
        Statement left = compileCore(setOp.left());
        Statement right = compileCore(setOp.right());
        SetOperation.SetOp op = switch (setOp.kind()) {
            case UNION_ALL -> SetOperation.SetOp.UNION_ALL;
            case INTERSECT -> SetOperation.SetOp.INTERSECT;
            case EXCEPT -> SetOperation.SetOp.EXCEPT;
        };
        return new SetOperation(op, List.of(left, right), List.of(), Optional.empty());
    }

    /**
     * Baut FROM/JOIN/WHERE/GROUP BY des Knotens in den Frame und liefert die
     * Ausgabespalten; projiziert werden Aggregate sofort, alles andere am
     * Ende von {@link #compileCore}.
     */
    private List<PlanColumn> buildFrame(LogicalPlan plan, SqlFrame frame) {
        switch (plan) {
            case LogicalPlan.Scan scan -> {
                TableAlias alias = frame.aliasFor(scan.table());
                frame.builder.from(fromTable(scan.table(), alias));
                if (frame.baseTable == null) {
                    frame.baseTable = scan.table();
                }
                return scan.output();
            }
            case LogicalPlan.Filter filter -> {
                List<PlanColumn> output = buildFrame(filter.input(), frame);
                frame.builder.where(predicate(filter.predicate(), frame));
                return output;
            }
            case LogicalPlan.RelJoin join -> {
                buildFrame(join.left(), frame);
                frame.aliasFor(join.right());
                List<Predicate> on = new ArrayList<>();
                for (int i = 0; i < join.fromColumns().size(); i++) {
                    on.add(Predicates.eq(columnExpression(join.fromColumns().get(i), frame),
                            columnExpression(join.toColumns().get(i), frame)));
                }
                frame.builder.innerJoin(fromTable(join.right(), frame.aliases.get(join.right())),
                        on.size() == 1 ? on.get(0) : Predicates.and(on));
                return plan.output();
            }
            case LogicalPlan.NaturalJoin join -> {
                List<PlanColumn> left = buildFrame(join.left(), frame);
                if (!(join.right() instanceof LogicalPlan.Scan rightScan)) {
                    throw new UnsupportedTranslation("NATURALINNERJOIN: rechte Seite muss eine Basistabelle sein");
                }
                TableAlias rightAlias = frame.aliasFor(rightScan.table());
                List<Predicate> on = new ArrayList<>();
                for (PlanColumn leftColumn : left) {
                    if (leftColumn.source() == null) {
                        continue;
                    }
                    rightScan.table().column(leftColumn.source().name()).ifPresent(rightColumn -> on
                            .add(Predicates.eq(columnExpression(leftColumn.source(), frame),
                                    Expressions.column(rightAlias, rightColumn.cwmColumn().getName()))));
                }
                if (on.isEmpty()) {
                    throw new UnsupportedTranslation("NATURALINNERJOIN ohne gemeinsame Spalten");
                }
                frame.builder.innerJoin(fromTable(rightScan.table(), rightAlias), Predicates.and(on));
                return plan.output();
            }
            case LogicalPlan.CrossJoin cross -> {
                List<PlanColumn> output = buildFrame(cross.inputs().get(0), frame);
                for (int i = 1; i < cross.inputs().size(); i++) {
                    if (!(cross.inputs().get(i) instanceof LogicalPlan.Scan scan)) {
                        throw new UnsupportedTranslation("CROSSJOIN: nur Basistabellen (v1)");
                    }
                    TableAlias alias = frame.aliasFor(scan.table());
                    frame.builder.join(JoinKind.INNER, fromTable(scan.table(), alias),
                            Predicates.eq(Expressions.literal(1, Datatype.INTEGER),
                                    Expressions.literal(1, Datatype.INTEGER)));
                }
                return plan.output();
            }
            case LogicalPlan.Project project -> {
                buildFrame(project.input(), frame);
                for (LogicalPlan.NamedExpression named : project.columns()) {
                    frame.computed.put(named.name().toLowerCase(Locale.ROOT),
                            scalar(named.expression(), frame));
                }
                return plan.output();
            }
            case LogicalPlan.Values values -> {
                TableAlias alias = frame.aliasFor(values.column().table());
                frame.builder.from(fromTable(values.column().table(), alias));
                frame.baseTable = values.column().table();
                frame.builder.distinct(true);
                return plan.output();
            }
            case LogicalPlan.Aggregate aggregate -> {
                buildFrame(aggregate.input(), frame);
                frame.aggregateContext = true;
                frame.groupColumns.addAll(aggregate.groupBy());
                for (BoundColumn group : aggregate.groupBy()) {
                    frame.builder.groupOn(columnExpression(group, frame));
                }
                for (LogicalPlan.NamedExpression named : aggregate.aggregates()) {
                    frame.computed.put(named.name().toLowerCase(Locale.ROOT),
                            aggregateExpression(named.expression(), frame));
                }
                return plan.output();
            }
            default -> throw new UnsupportedTranslation(
                    "Plan-Knoten nicht SQL-uebersetzbar: " + plan.getClass().getSimpleName());
        }
    }

    private SqlExpression expressionFor(PlanColumn column, SqlFrame frame) {
        if (column.source() != null) {
            return columnExpression(column.source(), frame);
        }
        SqlExpression computed = frame.computed.get(column.name().toLowerCase(Locale.ROOT));
        if (computed == null) {
            throw new UnsupportedTranslation("Keine SQL-Entsprechung fuer Spalte " + column.name());
        }
        return computed;
    }

    // ------------------------------------------------------------------
    // Ausdruecke
    // ------------------------------------------------------------------

    private SqlExpression columnExpression(BoundColumn column, SqlFrame frame) {
        TableAlias alias = frame.aliases.get(column.table());
        if (alias == null) {
            throw new UnsupportedTranslation("Tabelle nicht im FROM: " + column.table().name());
        }
        return Expressions.column(alias, column.cwmColumn().getName());
    }

    private SqlExpression scalar(BoundExpression expression, SqlFrame frame) {
        return switch (expression) {
            case BoundExpression.ColumnRef ref -> columnExpression(ref.column(), frame);
            case BoundExpression.RelatedColumnRef ref -> relatedColumn(ref, frame);
            case BoundExpression.Lit lit -> literal(lit);
            case BoundExpression.Negate negate ->
                Expressions.subtract(Expressions.literal(0, Datatype.INTEGER), scalar(negate.operand(), frame));
            case BoundExpression.Binary binary -> binaryScalar(binary, frame);
            case BoundExpression.Call call -> callScalar(call, frame);
            case BoundExpression.Aggregate agg -> frame.aggregateContext ? aggregateExpression(agg, frame)
                    // Aggregat ohne CALCULATE im Zeilenkontext: DAX ignoriert
                    // die Zeile (kein Kontextuebergang) -> unkorrelierte Subquery
                    : aggregateSubquery(agg, List.of(), frame, (inner, correlations) -> {
                    });
            case BoundExpression.Calculate calc -> frame.aggregateContext ? aggregateExpression(calc, frame)
                    // CALCULATE im Zeilenkontext loest Kontexttransition aus
                    : contextTransitionSubquery(new BoundExpression.MeasureCall("CALCULATE", calc), frame);
            case BoundExpression.MeasureCall call -> contextTransitionSubquery(call, frame);
            case BoundExpression.TimeAggregate time -> timeAggregateSubquery(time, frame);
            case BoundExpression.AggregateX aggX -> frame.aggregateContext && !aggX.related()
                    ? plainAggregateX(aggX, frame, null)
                    : aggregateXSubquery(aggX, frame);
            default -> throw new UnsupportedTranslation(
                    "Ausdruck nicht SQL-uebersetzbar: " + expression.getClass().getSimpleName());
        };
    }

    private SqlExpression relatedColumn(BoundExpression.RelatedColumnRef ref, SqlFrame frame) {
        // Zieltabelle bei Bedarf ueber die aktive Beziehung anjoinen —
        // der Planner hat die Beziehung bereits validiert (auch mehrspaltig).
        if (!frame.aliases.containsKey(ref.column().table())) {
            List<SqlExpression> fromExpressions = new ArrayList<>();
            for (BoundColumn from : ref.fromColumns()) {
                fromExpressions.add(columnExpression(from, frame));
            }
            TableAlias alias = frame.aliasFor(ref.column().table());
            List<Predicate> on = new ArrayList<>();
            for (int i = 0; i < fromExpressions.size(); i++) {
                on.add(Predicates.eq(fromExpressions.get(i),
                        Expressions.column(alias, ref.toColumns().get(i).cwmColumn().getName())));
            }
            frame.builder.innerJoin(fromTable(ref.column().table(), alias),
                    on.size() == 1 ? on.get(0) : Predicates.and(on));
        }
        return columnExpression(ref.column(), frame);
    }

    private SqlExpression binaryScalar(BoundExpression.Binary binary, SqlFrame frame) {
        var op = binary.operator();
        return switch (op) {
            case ADD, SUBTRACT -> {
                boolean subtract = op == org.eclipse.daanse.dax.model.api.expression.BinaryExpression.BinaryOperator.SUBTRACT;
                SqlExpression left = scalar(binary.left(), frame);
                SqlExpression right = scalar(binary.right(), frame);
                // NOT-NULL-Operanden (CWM COLUMN_NO_NULLS bzw. Literale)
                // brauchen keine BLANK-Behandlung -> schlankere SQL
                if (neverBlank(binary.left()) && neverBlank(binary.right())) {
                    yield subtract ? Expressions.subtract(left, right) : Expressions.add(left, right);
                }
                yield BlankSemantics.addOrSubtract(left, right, subtract);
            }
            case MULTIPLY -> Expressions.multiply(scalar(binary.left(), frame), scalar(binary.right(), frame));
            case DIVIDE -> Expressions.divide(scalar(binary.left(), frame), scalar(binary.right(), frame));
            case CONCATENATE -> Expressions.function("CONCAT", scalar(binary.left(), frame),
                    scalar(binary.right(), frame));
            default -> throw new UnsupportedTranslation("Operator " + op + " ist kein Skalaroperator");
        };
    }

    private SqlExpression callScalar(BoundExpression.Call call, SqlFrame frame) {
        return switch (call.function().toUpperCase(Locale.ROOT)) {
            case "DIVIDE" -> {
                // DIVIDE(a, b[, alt]): Division durch 0/BLANK liefert alt bzw. BLANK
                SqlExpression numerator = scalar(call.arguments().get(0), frame);
                SqlExpression denominator = scalar(call.arguments().get(1), frame);
                SqlExpression alternate = call.arguments().size() > 2 ? scalar(call.arguments().get(2), frame)
                        : Expressions.literal(null, Datatype.DOUBLE);
                Predicate zeroOrNull = Predicates.or(Predicates.isNull(denominator),
                        Predicates.eq(denominator, Expressions.literal(0, Datatype.INTEGER)));
                yield new SqlExpression.Case(
                        List.of(new SqlExpression.Case.WhenClause(zeroOrNull, alternate)),
                        Optional.of(Expressions.divide(numerator, denominator)));
            }
            case "IF" -> {
                Predicate condition = predicate(call.arguments().get(0), frame);
                SqlExpression then = scalar(call.arguments().get(1), frame);
                SqlExpression otherwise = call.arguments().size() > 2 ? scalar(call.arguments().get(2), frame)
                        : Expressions.literal(null, Datatype.INTEGER);
                yield new SqlExpression.Case(List.of(new SqlExpression.Case.WhenClause(condition, then)),
                        Optional.of(otherwise));
            }
            default -> throw new UnsupportedTranslation("Skalarfunktion nicht SQL-uebersetzbar: " + call.function());
        };
    }

    private SqlExpression aggregateExpression(BoundExpression expression, SqlFrame frame) {
        return switch (expression) {
            case BoundExpression.Aggregate agg -> plainAggregate(agg, frame, null);
            case BoundExpression.Calculate calc -> {
                if (!(calc.inner() instanceof BoundExpression.Aggregate agg)) {
                    throw new UnsupportedTranslation("CALCULATE ueber Nicht-Aggregat");
                }
                List<BoundExpression.AllFilter> allFilters = calc.filters().stream()
                        .filter(BoundExpression.AllFilter.class::isInstance)
                        .map(BoundExpression.AllFilter.class::cast)
                        .toList();
                List<BoundExpression> plainFilters = calc.filters().stream()
                        .filter(f -> !(f instanceof BoundExpression.AllFilter))
                        .toList();
                if (allFilters.isEmpty()) {
                    yield plainAggregate(agg, frame, calculateFilterPredicate(plainFilters, frame));
                }
                // ALL/REMOVEFILTERS: Subquery, korreliert nur auf die vom ALL
                // nicht erfassten Gruppenspalten
                yield aggregateSubquery(agg, plainFilters, frame, (inner, correlations) -> {
                    for (BoundColumn group : frame.groupColumns) {
                        boolean removed = allFilters.stream().anyMatch(all -> all.column() == null
                                ? all.table() == group.table()
                                : all.column() == group);
                        if (!removed) {
                            correlations.add(Predicates.eq(joinedColumn(inner, group),
                                    columnExpression(group, frame)));
                        }
                    }
                });
            }
            case BoundExpression.TimeAggregate time -> timeAggregateSubquery(time, frame);
            case BoundExpression.MeasureCall call -> contextTransitionSubquery(call, frame);
            case BoundExpression.AggregateX aggX -> aggX.related()
                    ? throwUnsupported("RELATEDTABLE im Aggregatkontext")
                    : plainAggregateX(aggX, frame, null);
            case BoundExpression.Binary binary -> binaryScalar(binary, frame);
            case BoundExpression.Call call -> callScalar(call, frame);
            case BoundExpression.Lit lit -> literal(lit);
            default -> throw new UnsupportedTranslation(
                    "Aggregatausdruck nicht SQL-uebersetzbar: " + expression.getClass().getSimpleName());
        };
    }

    // ------------------------------------------------------------------
    // Korrelierte Skalar-Subqueries (Kontexttransition, ALL, Zeitintelligenz)
    // ------------------------------------------------------------------

    /** Baut die Subquery-Korrelationen; Fehler -> UnsupportedTranslation. */
    private interface Correlator {
        void correlate(SqlFrame innerFrame, List<Predicate> correlations);
    }

    /**
     * Skalar-Subquery ueber dem Aggregat: Faktentabelle + benoetigte
     * Dimensionen im inneren Frame, einfache Filter als WHERE, plus die vom
     * Korrelator gelieferten Bezuege auf den aeusseren Frame.
     */
    private SqlExpression aggregateSubquery(BoundExpression.Aggregate agg, List<BoundExpression> plainFilters,
            SqlFrame outer, Correlator correlator) {
        SqlFrame inner = new SqlFrame();
        inner.aliasPrefix = "s" + outer.aliasCounter + "_";

        List<BoundTable> tables = new ArrayList<>();
        if (agg.column() != null) {
            tables.add(agg.column().table());
        }
        if (agg.table() != null && !tables.contains(agg.table())) {
            tables.add(agg.table());
        }
        for (BoundExpression filter : plainFilters) {
            BoundColumn column = switch (filter) {
                case BoundExpression.ColumnFilter cf -> cf.column();
                case BoundExpression.PredicateFilter pf -> pf.column();
                default -> throw new UnsupportedTranslation("Unbekannter CALCULATE-Filter");
            };
            if (!tables.contains(column.table())) {
                tables.add(column.table());
            }
        }
        if (tables.isEmpty()) {
            throw new UnsupportedTranslation("Aggregat ohne bindbare Tabelle");
        }
        BoundTable fact = tables.stream()
                .filter(t -> tables.stream().filter(o -> o != t)
                        .allMatch(o -> model.activeRelationship(t, o).isPresent()))
                .findFirst()
                .orElseThrow(() -> new UnsupportedTranslation("Keine aktive Beziehungskette fuer die Subquery"));
        TableAlias factAlias = inner.aliasFor(fact);
        inner.builder.from(fromTable(fact, factAlias));
        inner.baseTable = fact;
        for (BoundTable other : tables) {
            if (other != fact) {
                joinIntoFrame(inner, fact, other);
            }
        }

        List<Predicate> where = new ArrayList<>();
        if (!plainFilters.isEmpty()) {
            where.add(calculateFilterPredicate(plainFilters, inner));
        }
        List<Predicate> correlations = new ArrayList<>();
        correlator.correlate(inner, correlations);
        where.addAll(correlations);
        if (!where.isEmpty()) {
            inner.builder.where(where.size() == 1 ? where.get(0) : Predicates.and(where));
        }

        inner.builder.project(plainAggregate(agg, inner, null), bestFit(ResultType.VARIANT));
        return Expressions.scalarSubquery(inner.builder.build());
    }

    /** Joint die Tabelle (falls noetig) in den Frame und liefert die Spalte. */
    private SqlExpression joinedColumn(SqlFrame frame, BoundColumn column) {
        if (!frame.aliases.containsKey(column.table())) {
            if (frame.baseTable == null) {
                throw new UnsupportedTranslation("Kein Basis-FROM fuer Join auf " + column.table().name());
            }
            joinIntoFrame(frame, frame.baseTable, column.table());
        }
        return columnExpression(column, frame);
    }

    private void joinIntoFrame(SqlFrame frame, BoundTable from, BoundTable target) {
        var relationship = model.activeRelationship(from, target)
                .orElseThrow(() -> new UnsupportedTranslation(
                        "Keine aktive Beziehung von " + from.name() + " nach " + target.name()));
        frame.aliasFor(target);
        List<Predicate> on = new ArrayList<>();
        for (int i = 0; i < relationship.from().size(); i++) {
            on.add(Predicates.eq(columnExpression(relationship.from().get(i), frame),
                    columnExpression(relationship.to().get(i), frame)));
        }
        frame.builder.innerJoin(fromTable(target, frame.aliases.get(target)),
                on.size() == 1 ? on.get(0) : Predicates.and(on));
    }

    /**
     * Kontexttransition: Kennzahl im Zeilenkontext der Tabelle R — die
     * Subquery wird auf den Schluessel der aktuellen Zeile korreliert
     * (R == Faktentabelle: Schluessel-Gleichheit; sonst FK der aktiven
     * Beziehung Faktentabelle → R).
     */
    private SqlExpression contextTransitionSubquery(BoundExpression.MeasureCall call, SqlFrame outer) {
        BoundTable rowTable = outer.baseTable;
        if (rowTable == null) {
            throw new UnsupportedTranslation("Kennzahl [" + call.name() + "] ohne Zeilenkontext");
        }
        var parts = splitCalculate(call.body());
        return aggregateSubquery(parts.aggregate(), parts.filters(), outer, (inner, correlations) -> {
            BoundTable fact = inner.baseTable;
            if (fact == rowTable) {
                BoundColumn key = rowTable.keyColumn().orElseThrow(
                        () -> new UnsupportedTranslation("Kontexttransition: kein Schluessel fuer "
                                + rowTable.name()));
                correlations.add(Predicates.eq(columnExpression(key, inner), columnExpression(key, outer)));
            } else {
                var relationship = model.activeRelationship(fact, rowTable)
                        .orElseThrow(() -> new UnsupportedTranslation(
                                "Kontexttransition: keine aktive Beziehung von " + fact.name() + " nach "
                                        + rowTable.name()));
                for (int i = 0; i < relationship.from().size(); i++) {
                    correlations.add(Predicates.eq(columnExpression(relationship.from().get(i), inner),
                            columnExpression(relationship.to().get(i), outer)));
                }
            }
        });
    }

    /**
     * Zeitintelligenz: Subquery mit Datumsfenster relativ zur aeusseren
     * Datumsspalte (YTD: gleiches Jahr bis einschliesslich; SPLY: derselbe
     * Tag ein Jahr zurueck) plus Korrelation auf die uebrigen Gruppenspalten.
     */
    private SqlExpression timeAggregateSubquery(BoundExpression.TimeAggregate time, SqlFrame outer) {
        var parts = splitCalculate(time.inner());
        BoundColumn date = time.dateColumn();
        return aggregateSubquery(parts.aggregate(), withTable(parts.filters(), date), outer,
                (inner, correlations) -> {
                    SqlExpression innerDate = joinedColumn(inner, date);
                    SqlExpression outerDate = columnExpression(date, outer);
                    switch (time.kind()) {
                        case YTD -> {
                            correlations.add(Predicates.eq(datePart(KnownFunction.YEAR, innerDate),
                                    datePart(KnownFunction.YEAR, outerDate)));
                            correlations.add(Predicates.comparison(innerDate,
                                    org.eclipse.daanse.sql.statement.api.expression.ComparisonOperator.LE,
                                    outerDate));
                        }
                        case SAME_PERIOD_LAST_YEAR -> {
                            // dialektportabel ohne DATEADD: Jahr-1, gleicher Monat/Tag
                            correlations.add(Predicates.eq(datePart(KnownFunction.YEAR, innerDate),
                                    Expressions.subtract(datePart(KnownFunction.YEAR, outerDate),
                                            Expressions.literal(1, Datatype.INTEGER))));
                            correlations.add(Predicates.eq(datePart(KnownFunction.MONTH, innerDate),
                                    datePart(KnownFunction.MONTH, outerDate)));
                            correlations.add(Predicates.eq(datePart(KnownFunction.DAY, innerDate),
                                    datePart(KnownFunction.DAY, outerDate)));
                        }
                    }
                    for (BoundColumn group : outer.groupColumns) {
                        if (group != date) {
                            correlations.add(Predicates.eq(joinedColumn(inner, group),
                                    columnExpression(group, outer)));
                        }
                    }
                });
    }

    /** Dialektportabler Datums-Teil (KnownCall: der Dialekt buchstabiert). */
    private static SqlExpression datePart(KnownFunction part, SqlExpression date) {
        return new SqlExpression.KnownCall(part, List.of(date));
    }

    /** Sorgt dafuer, dass die Datumstabelle in der Subquery angejoint wird. */
    private List<BoundExpression> withTable(List<BoundExpression> filters, BoundColumn dateColumn) {
        // Die Datumsspalte kommt ueber joinedColumn in den Frame; Filter
        // bleiben unveraendert.
        return filters;
    }

    /** Zerlegt Aggregat bzw. Calculate(Aggregat, Filter) fuer die Subquery. */
    private record CalculateParts(BoundExpression.Aggregate aggregate, List<BoundExpression> filters) {
    }

    private CalculateParts splitCalculate(BoundExpression expression) {
        return switch (expression) {
            case BoundExpression.Aggregate agg -> new CalculateParts(agg, List.of());
            case BoundExpression.Calculate calc when calc.inner() instanceof BoundExpression.Aggregate agg ->
                new CalculateParts(agg, calc.filters());
            default -> throw new UnsupportedTranslation(
                    "Kennzahl-Rumpf muss ein Aggregat oder CALCULATE(Aggregat, ...) sein");
        };
    }

    private SqlExpression plainAggregate(BoundExpression.Aggregate agg, SqlFrame frame, Predicate filter) {
        SqlExpression argument = agg.column() != null ? columnExpression(agg.column(), frame) : null;
        if (filter != null) {
            // Filterkontext-Ersetzung als CASE im Aggregat
            SqlExpression filtered = new SqlExpression.Case(
                    List.of(new SqlExpression.Case.WhenClause(filter,
                            argument != null ? argument : Expressions.literal(1, Datatype.INTEGER))),
                    Optional.empty());
            return switch (agg.kind()) {
                case SUM -> Expressions.aggregate("sum", filtered);
                case MIN -> Expressions.aggregate("min", filtered);
                case MAX -> Expressions.aggregate("max", filtered);
                case AVERAGE -> Expressions.aggregate("avg", filtered);
                case COUNT, COUNTA, COUNTROWS -> Expressions.aggregate("count", filtered);
                case DISTINCTCOUNT -> Expressions.countDistinct(filtered);
            };
        }
        return switch (agg.kind()) {
            case SUM -> Expressions.aggregate("sum", argument);
            case MIN -> Expressions.aggregate("min", argument);
            case MAX -> Expressions.aggregate("max", argument);
            case AVERAGE -> Expressions.aggregate("avg", argument);
            case COUNT, COUNTA -> Expressions.aggregate("count", argument);
            case COUNTROWS -> Expressions.countStar();
            case DISTINCTCOUNT -> Expressions.countDistinct(argument);
        };
    }

    private SqlExpression throwUnsupported(String message) {
        throw new UnsupportedTranslation(message);
    }

    /** Iterator-Aggregat inline: Aggregat ueber dem Zeilenausdruck. */
    private SqlExpression plainAggregateX(BoundExpression.AggregateX aggX, SqlFrame frame, Predicate filter) {
        SqlExpression argument = aggX.row() != null ? scalar(aggX.row(), frame)
                : Expressions.literal(1, Datatype.INTEGER);
        if (filter != null) {
            argument = new SqlExpression.Case(
                    List.of(new SqlExpression.Case.WhenClause(filter, argument)), Optional.empty());
        }
        return switch (aggX.kind()) {
            case SUM -> Expressions.aggregate("sum", argument);
            case MIN -> Expressions.aggregate("min", argument);
            case MAX -> Expressions.aggregate("max", argument);
            case AVERAGE -> Expressions.aggregate("avg", argument);
            case COUNT, COUNTA -> Expressions.aggregate("count", argument);
            case COUNTROWS -> aggX.row() == null && filter == null ? Expressions.countStar()
                    : Expressions.aggregate("count", argument);
            case DISTINCTCOUNT -> Expressions.countDistinct(argument);
        };
    }

    /**
     * Iterator-Aggregat als Skalar-Subquery: iterierte Tabelle im inneren
     * Frame; bei RELATEDTABLE korreliert auf den Zeilenkontext (aktive
     * Beziehung Tabelle → Zeilentabelle), sonst unkorreliert.
     */
    private SqlExpression aggregateXSubquery(BoundExpression.AggregateX aggX, SqlFrame outer) {
        SqlFrame inner = new SqlFrame();
        inner.aliasPrefix = "s" + outer.aliasCounter + "_";
        TableAlias alias = inner.aliasFor(aggX.table());
        inner.builder.from(fromTable(aggX.table(), alias));
        inner.baseTable = aggX.table();

        List<Predicate> where = new ArrayList<>();
        if (aggX.related()) {
            BoundTable rowTable = outer.baseTable;
            if (rowTable == null) {
                throw new UnsupportedTranslation("RELATEDTABLE ohne Zeilenkontext");
            }
            var relationship = model.activeRelationship(aggX.table(), rowTable)
                    .orElseThrow(() -> new UnsupportedTranslation(
                            "Keine aktive Beziehung von " + aggX.table().name() + " nach " + rowTable.name()));
            for (int i = 0; i < relationship.from().size(); i++) {
                where.add(Predicates.eq(columnExpression(relationship.from().get(i), inner),
                        columnExpression(relationship.to().get(i), outer)));
            }
        }
        if (!where.isEmpty()) {
            inner.builder.where(where.size() == 1 ? where.get(0) : Predicates.and(where));
        }
        inner.builder.project(plainAggregateX(aggX, inner, null), bestFit(ResultType.VARIANT));
        return Expressions.scalarSubquery(inner.builder.build());
    }

    private Predicate calculateFilterPredicate(List<BoundExpression> filters, SqlFrame frame) {
        List<Predicate> predicates = new ArrayList<>();
        for (BoundExpression filter : filters) {
            predicates.add(switch (filter) {
                case BoundExpression.ColumnFilter columnFilter -> {
                    SqlExpression column = joinedColumn(frame, columnFilter.column());
                    List<Predicate> alternatives = new ArrayList<>();
                    for (Object value : columnFilter.allowed()) {
                        if (value == null) {
                            alternatives.add(
                                    BlankSemantics.equalsBlank(column, isStringColumn(columnFilter.column())));
                        } else {
                            alternatives.add(Predicates.eq(column, literalOf(value)));
                        }
                    }
                    yield alternatives.size() == 1 ? alternatives.get(0) : Predicates.or(alternatives);
                }
                case BoundExpression.PredicateFilter predicateFilter -> {
                    SqlExpression column = joinedColumn(frame, predicateFilter.column());
                    SqlExpression value = literalOf(predicateFilter.value());
                    yield switch (predicateFilter.operator()) {
                        case NOT_EQUAL -> Predicates.not(Predicates.eq(column, value));
                        case LESS_THAN -> Predicates.comparison(column,
                                org.eclipse.daanse.sql.statement.api.expression.ComparisonOperator.LT, value);
                        case LESS_THAN_OR_EQUAL -> Predicates.comparison(column,
                                org.eclipse.daanse.sql.statement.api.expression.ComparisonOperator.LE, value);
                        case GREATER_THAN -> Predicates.comparison(column,
                                org.eclipse.daanse.sql.statement.api.expression.ComparisonOperator.GT, value);
                        case GREATER_THAN_OR_EQUAL -> Predicates.comparison(column,
                                org.eclipse.daanse.sql.statement.api.expression.ComparisonOperator.GE, value);
                        default -> throw new UnsupportedTranslation(
                                "CALCULATE-Vergleichsoperator " + predicateFilter.operator());
                    };
                }
                default -> throw new UnsupportedTranslation(
                        "CALCULATE-Filter nicht uebersetzbar: " + filter.getClass().getSimpleName());
            });
        }
        return predicates.size() == 1 ? predicates.get(0) : Predicates.and(predicates);
    }

    // ------------------------------------------------------------------
    // Praedikate
    // ------------------------------------------------------------------

    private Predicate predicate(BoundExpression expression, SqlFrame frame) {
        return switch (expression) {
            case BoundExpression.Binary binary -> switch (binary.operator()) {
                case EQUAL -> blankAwareComparison(binary, frame, "=");
                case NOT_EQUAL -> Predicates.not(blankAwareComparison(binary, frame, "="));
                case LESS_THAN -> comparison(binary, frame,
                        org.eclipse.daanse.sql.statement.api.expression.ComparisonOperator.LT);
                case LESS_THAN_OR_EQUAL -> comparison(binary, frame,
                        org.eclipse.daanse.sql.statement.api.expression.ComparisonOperator.LE);
                case GREATER_THAN -> comparison(binary, frame,
                        org.eclipse.daanse.sql.statement.api.expression.ComparisonOperator.GT);
                case GREATER_THAN_OR_EQUAL -> comparison(binary, frame,
                        org.eclipse.daanse.sql.statement.api.expression.ComparisonOperator.GE);
                case AND -> Predicates.and(predicate(binary.left(), frame), predicate(binary.right(), frame));
                case OR -> Predicates.or(predicate(binary.left(), frame), predicate(binary.right(), frame));
                case IN -> inPredicate(binary, frame);
                default -> throw new UnsupportedTranslation("Operator " + binary.operator() + " als Praedikat");
            };
            case BoundExpression.Not not -> Predicates.not(predicate(not.operand(), frame));
            case BoundExpression.Call call when "ISBLANK".equalsIgnoreCase(call.function()) ->
                BlankSemantics.isBlank(scalar(call.arguments().get(0), frame));
            case BoundExpression.Call call when "NOT".equalsIgnoreCase(call.function()) ->
                Predicates.not(predicate(call.arguments().get(0), frame));
            case BoundExpression.Lit lit when lit.value() instanceof Boolean bool ->
                bool ? Predicates.eq(one(), one()) : Predicates.not(Predicates.eq(one(), one()));
            default -> throw new UnsupportedTranslation(
                    "Praedikat nicht SQL-uebersetzbar: " + expression.getClass().getSimpleName());
        };
    }

    private Predicate blankAwareComparison(BoundExpression.Binary binary, SqlFrame frame, String op) {
        if (binary.right() instanceof BoundExpression.Lit lit && lit.value() == null) {
            boolean stringTyped = binary.left() instanceof BoundExpression.ColumnRef ref
                    && isStringColumn(ref.column());
            return BlankSemantics.equalsBlank(scalar(binary.left(), frame), stringTyped);
        }
        return Predicates.eq(scalar(binary.left(), frame), scalar(binary.right(), frame));
    }

    private Predicate comparison(BoundExpression.Binary binary, SqlFrame frame,
            org.eclipse.daanse.sql.statement.api.expression.ComparisonOperator operator) {
        return Predicates.comparison(scalar(binary.left(), frame), operator, scalar(binary.right(), frame));
    }

    private Predicate inPredicate(BoundExpression.Binary binary, SqlFrame frame) {
        if (!(binary.right() instanceof BoundExpression.ValueList list)) {
            throw new UnsupportedTranslation("IN ohne Werteliste");
        }
        List<SqlExpression> values = list.values().stream().map(v -> scalar(v, frame)).toList();
        return Predicates.in(scalar(binary.left(), frame), values);
    }

    // ------------------------------------------------------------------
    // Helfer
    // ------------------------------------------------------------------

    private org.eclipse.daanse.sql.statement.api.model.FromClause.FromTable fromTable(BoundTable table,
            TableAlias alias) {
        return table.schemaName()
                .map(schema -> From.table(schema, table.cwmTable().getName(), alias))
                .orElseGet(() -> From.table(table.cwmTable().getName(), alias));
    }

    private static SqlExpression one() {
        return Expressions.literal(1, Datatype.INTEGER);
    }

    private SqlExpression literal(BoundExpression.Lit lit) {
        return literalOf(lit.value());
    }

    private static SqlExpression literalOf(Object value) {
        return switch (value) {
            case null -> Expressions.literal(null, Datatype.INTEGER);
            case String s -> Expressions.literal(s, Datatype.VARCHAR);
            case Boolean b -> Expressions.literal(b, Datatype.BOOLEAN);
            case java.math.BigDecimal d -> d.scale() <= 0 ? Expressions.literal(d.longValueExact(), Datatype.BIGINT)
                    : Expressions.literal(d, Datatype.DECIMAL);
            case Long l -> Expressions.literal(l, Datatype.BIGINT);
            case Integer i -> Expressions.literal(i, Datatype.INTEGER);
            case Double d -> Expressions.literal(d, Datatype.DOUBLE);
            default -> Expressions.literal(value.toString(), Datatype.VARCHAR);
        };
    }

    /** Operanden, die nie BLANK liefern (NOT-NULL-Spalten, Literale). */
    private boolean neverBlank(BoundExpression expression) {
        return switch (expression) {
            case BoundExpression.Lit lit -> lit.value() != null;
            case BoundExpression.ColumnRef ref -> notNull(ref.column());
            case BoundExpression.RelatedColumnRef ref -> notNull(ref.column());
            default -> false;
        };
    }

    private boolean notNull(BoundColumn column) {
        return column.cwmColumn()
                .getIsNullable() == org.eclipse.daanse.cwm.model.cwm.resource.relational.enumerations.NullableType.COLUMN_NO_NULLS;
    }

    private boolean isStringColumn(BoundColumn column) {
        return PlanColumn.resultTypeOf(column) == ResultType.STRING;
    }

    private List<OutputSortKey> tiesKeys(LogicalPlan.TopN topN) {
        List<PlanColumn> output = topN.input().output();
        List<OutputSortKey> keys = new ArrayList<>();
        for (SortKey key : topN.orderBy()) {
            if (!(key.expression() instanceof BoundExpression.ColumnRef ref)) {
                throw DaxEngineException
                        .unsupportedConstruct("TOPN: OrderBy-Ausdruck muss eine Spaltenreferenz sein (v1)");
            }
            int ordinal = -1;
            for (int i = 0; i < output.size(); i++) {
                if (output.get(i).source() == ref.column()) {
                    ordinal = i;
                    break;
                }
            }
            if (ordinal < 0) {
                throw DaxEngineException.unsupportedConstruct("TOPN: OrderBy-Spalte nicht in der Eingabe");
            }
            keys.add(new OutputSortKey(ordinal, key.descending()));
        }
        return keys;
    }

    static BestFitColumnType bestFit(ResultType type) {
        return switch (type) {
            case INT64 -> BestFitColumnType.LONG;
            case DOUBLE -> BestFitColumnType.DOUBLE;
            case STRING -> BestFitColumnType.STRING;
            case DECIMAL, BOOLEAN, DATE_TIME, VARIANT -> BestFitColumnType.OBJECT;
        };
    }

    private static String sqlAlias(PlanColumn column, int ordinal) {
        return "c" + ordinal;
    }
}
