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
package org.eclipse.daanse.dax.engine.core.planner;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.eclipse.daanse.dax.engine.api.DaxColumnDescriptor.ResultType;
import org.eclipse.daanse.dax.engine.api.DaxEngineErrorCodes;
import org.eclipse.daanse.dax.engine.api.DaxEngineException;
import org.eclipse.daanse.dax.engine.core.binder.BoundModel;
import org.eclipse.daanse.dax.engine.core.binder.BoundModel.BoundColumn;
import org.eclipse.daanse.dax.engine.core.binder.BoundModel.BoundTable;
import org.eclipse.daanse.dax.engine.core.binder.MeasureRegistry;
import org.eclipse.daanse.dax.engine.core.plan.BoundExpression;
import org.eclipse.daanse.dax.engine.core.plan.BoundExpression.AggKind;
import org.eclipse.daanse.dax.engine.core.plan.BoundExpression.ColumnFilter;
import org.eclipse.daanse.dax.engine.core.plan.LogicalPlan;
import org.eclipse.daanse.dax.engine.core.plan.LogicalPlan.NamedExpression;
import org.eclipse.daanse.dax.engine.core.plan.LogicalPlan.OutputSortKey;
import org.eclipse.daanse.dax.engine.core.plan.LogicalPlan.SetKind;
import org.eclipse.daanse.dax.engine.core.plan.LogicalPlan.SortKey;
import org.eclipse.daanse.dax.engine.core.plan.PlanColumn;
import org.eclipse.daanse.dax.model.api.EvaluateStatement;
import org.eclipse.daanse.dax.model.api.OrderByItem;
import org.eclipse.daanse.dax.model.api.expression.BinaryExpression;
import org.eclipse.daanse.dax.model.api.expression.BooleanLiteral;
import org.eclipse.daanse.dax.model.api.expression.DateTimeLiteral;
import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.model.api.expression.FunctionCall;
import org.eclipse.daanse.dax.model.api.expression.Identifier;
import org.eclipse.daanse.dax.model.api.expression.LambdaExpression;
import org.eclipse.daanse.dax.model.api.expression.LetExpression;
import org.eclipse.daanse.dax.model.api.expression.NumericLiteral;
import org.eclipse.daanse.dax.model.api.expression.ParameterReference;
import org.eclipse.daanse.dax.model.api.expression.StartAtValue;
import org.eclipse.daanse.dax.model.api.expression.StringLiteral;
import org.eclipse.daanse.dax.model.api.expression.TableConstructor;
import org.eclipse.daanse.dax.model.api.expression.UnaryExpression;

/**
 * Uebersetzt einen gebundenen DAX-AST in den {@link LogicalPlan}.
 * Unterstuetzter Umfang v1: Report-Kern plus Set-Operationen und CROSSJOIN;
 * alles andere wird deterministisch mit {@code DAXE-UNSUP-*} abgelehnt.
 * Funktionssemantik-Referenz: das DAX-Referenz-PDF im Repository-Wurzelverzeichnis.
 */
public final class DaxPlanner {

    /** Bekannte, bewusst nicht unterstuetzte Tabellen-/Skalarfunktionen. */
    private static final Set<String> KNOWN_UNSUPPORTED = Set.of(
            "CALCULATETABLE", "TREATAS", "USERELATIONSHIP", "CROSSFILTER", "GENERATE", "GENERATEALL", "RANKX",
            "SUMMARIZECOLUMNSWITH", "DATEADD", "DATESYTD", "KEEPFILTERS",
            "REMOVEFILTERS", "ALLEXCEPT", "ALLSELECTED", "EARLIER", "EARLIEST", "LOOKUPVALUE");

    private final BoundModel model;
    private final MeasureRegistry measures;
    private final Map<String, Object> parameters;

    public DaxPlanner(BoundModel model, MeasureRegistry measures) {
        this(model, measures, Map.of());
    }

    /**
     * @param parameters XMLA-Anfrageparameter fuer {@code @Name}-Referenzen
     *                   (Name ohne {@code @})
     */
    public DaxPlanner(BoundModel model, MeasureRegistry measures, Map<String, Object> parameters) {
        this.model = model;
        this.measures = measures;
        this.parameters = Map.copyOf(parameters);
    }

    /** Plant ein komplettes EVALUATE inkl. ORDER BY / START AT. */
    public LogicalPlan plan(EvaluateStatement evaluate) {
        LogicalPlan plan = planTable(evaluate.tableExpression());

        if (evaluate.orderByClause().isPresent()) {
            List<OutputSortKey> keys = new ArrayList<>();
            List<PlanColumn> output = plan.output();
            for (OrderByItem item : evaluate.orderByClause().get().orderByItems()) {
                boolean descending = item.sortDirection()
                        .map(d -> d == OrderByItem.SortDirection.DESC)
                        .orElse(false);
                keys.add(new OutputSortKey(ordinalOf(output, item.expression()), descending));
            }
            plan = new LogicalPlan.Sort(plan, keys);

            // START AT: der n-te Wert ist der Startwert im n-ten Sortier-
            // schluessel; der Parser garantiert nie mehr Werte als Schluessel.
            Optional<org.eclipse.daanse.dax.model.api.StartAtClause> startAt = evaluate.orderByClause().get()
                    .startAtClause();
            if (startAt.isPresent()) {
                List<LogicalPlan.StartAtKey> startKeys = new ArrayList<>();
                List<StartAtValue> values = startAt.get().values();
                for (int i = 0; i < values.size(); i++) {
                    OutputSortKey key = keys.get(i);
                    startKeys.add(new LogicalPlan.StartAtKey(key.ordinal(), key.descending(),
                            startAtValue(values.get(i))));
                }
                plan = new LogicalPlan.StartAt(plan, startKeys);
            }
        }
        return plan;
    }

    /** Loest einen START-AT-Wert auf: Literalwert oder gebundener @Parameter. */
    private Object startAtValue(StartAtValue value) {
        return switch (value) {
            case NumericLiteral literal -> literal.value();
            case StringLiteral literal -> literal.value();
            case BooleanLiteral literal -> literal.value();
            case DateTimeLiteral literal -> literal.value();
            case ParameterReference parameter -> parameterValue(parameter);
        };
    }

    /** Schlaegt einen {@code @Name}-Parameter in der Session-Parameter-Map nach. */
    private Object parameterValue(ParameterReference parameter) {
        Object value = parameters.get(parameter.name());
        if (value == null) {
            throw new DaxEngineException(DaxEngineErrorCodes.PARAMETER,
                    "Unbekannter XMLA-Parameter @" + parameter.name());
        }
        return value;
    }

    /**
     * Bindet einen {@code @Name}-Parameter als Literal. Datum/Zeit ist im
     * Skalarkontext — wie das dt-Literal selbst — nicht unterstuetzt.
     */
    private BoundExpression boundParameter(ParameterReference parameter) {
        Object value = parameterValue(parameter);
        return switch (value) {
            case BigDecimal decimal -> new BoundExpression.Lit(decimal, ResultType.DECIMAL);
            case Number number -> new BoundExpression.Lit(new BigDecimal(number.toString()), ResultType.DECIMAL);
            case String string -> new BoundExpression.Lit(string, ResultType.STRING);
            case Boolean bool -> new BoundExpression.Lit(bool, ResultType.BOOLEAN);
            default -> throw new DaxEngineException(DaxEngineErrorCodes.PARAMETER,
                    "XMLA-Parameter @" + parameter.name() + " hat keinen unterstuetzten Skalartyp: "
                            + value.getClass().getSimpleName());
        };
    }

    // ------------------------------------------------------------------
    // Tabellenausdruecke
    // ------------------------------------------------------------------

    public LogicalPlan planTable(DaxExpression expression) {
        return switch (expression) {
            case Identifier identifier -> planTableIdentifier(identifier);
            case FunctionCall call -> planTableFunction(call);
            case TableConstructor constructor -> throw DaxEngineException
                    .unsupportedConstruct("Inline-Tabellenkonstruktor { ... } als Tabellenausdruck");
            default -> throw DaxEngineException.unsupportedConstruct(
                    "Tabellenausdruck der Art " + expression.getClass().getSimpleName());
        };
    }

    private LogicalPlan planTableIdentifier(Identifier identifier) {
        List<String> parts = identifier.parts();
        if (parts.size() == 1) {
            return new LogicalPlan.Scan(model.requireTable(parts.get(0)));
        }
        throw DaxEngineException.unsupportedConstruct("Spaltenreferenz als Tabellenausdruck: " + parts);
    }

    private LogicalPlan planTableFunction(FunctionCall call) {
        String name = call.functionName().toUpperCase(Locale.ROOT);
        List<DaxExpression> args = call.arguments();
        return switch (name) {
            case "FILTER" -> planFilter(args);
            case "SELECTCOLUMNS" -> planProject(args, false);
            case "ADDCOLUMNS" -> planProject(args, true);
            case "SUMMARIZECOLUMNS" -> planSummarizeColumns(args);
            case "SUMMARIZE" -> planSummarize(args);
            case "GROUPBY" -> planGroupBy(args);
            case "TOPN" -> planTopN(args);
            case "VALUES", "DISTINCT" -> planValues(args, name);
            case "UNION" -> planSetOp(args, SetKind.UNION_ALL, name);
            case "EXCEPT" -> planSetOp(args, SetKind.EXCEPT, name);
            case "INTERSECT" -> planSetOp(args, SetKind.INTERSECT, name);
            case "CROSSJOIN" -> planCrossJoin(args);
            case "NATURALINNERJOIN" -> planNaturalJoin(args);
            default -> throw KNOWN_UNSUPPORTED.contains(name) ? DaxEngineException.unsupportedFunction(name)
                    : DaxEngineException.unsupportedFunction(name);
        };
    }

    private LogicalPlan planFilter(List<DaxExpression> args) {
        requireArgs("FILTER", args, 2, 2);
        LogicalPlan input = planTable(args.get(0));
        RowContext context = RowContext.of(input);
        return new LogicalPlan.Filter(input, bindScalar(args.get(1), context));
    }

    private LogicalPlan planProject(List<DaxExpression> args, boolean additive) {
        String function = additive ? "ADDCOLUMNS" : "SELECTCOLUMNS";
        requireArgs(function, args, 3, Integer.MAX_VALUE);
        LogicalPlan input = planTable(args.get(0));
        RowContext context = RowContext.of(input);
        List<NamedExpression> columns = new ArrayList<>();
        for (int i = 1; i + 1 < args.size(); i += 2) {
            String columnName = stringLiteral(args.get(i), function + ": Spaltenname");
            columns.add(new NamedExpression(columnName, bindScalar(args.get(i + 1), context)));
        }
        if ((args.size() - 1) % 2 != 0) {
            throw DaxEngineException.unsupportedConstruct(function + ": unpaariges Namens-/Ausdrucksargument");
        }
        return new LogicalPlan.Project(input, columns, additive);
    }

    private LogicalPlan planSummarizeColumns(List<DaxExpression> args) {
        List<BoundColumn> groupBy = new ArrayList<>();
        List<NamedExpression> aggregates = new ArrayList<>();
        int i = 0;
        while (i < args.size() && args.get(i) instanceof Identifier identifier && identifier.parts().size() == 2) {
            groupBy.add(columnOf(identifier));
            i++;
        }
        while (i < args.size()) {
            if (args.get(i) instanceof StringLiteral nameLiteral && i + 1 < args.size()) {
                aggregates.add(new NamedExpression(nameLiteral.value(),
                        bindScalar(args.get(i + 1), RowContext.aggregate(groupBy))));
                i += 2;
            } else {
                throw DaxEngineException
                        .unsupportedConstruct("SUMMARIZECOLUMNS: Filter-/Tabellenargumente sind nicht unterstuetzt");
            }
        }
        LogicalPlan input = aggregationInput(groupBy, aggregates, "SUMMARIZECOLUMNS");
        return new LogicalPlan.Aggregate(input, groupBy, aggregates);
    }

    private LogicalPlan planSummarize(List<DaxExpression> args) {
        requireArgs("SUMMARIZE", args, 2, Integer.MAX_VALUE);
        LogicalPlan input = planTable(args.get(0));
        List<BoundColumn> groupBy = new ArrayList<>();
        List<NamedExpression> aggregates = new ArrayList<>();
        int i = 1;
        while (i < args.size() && args.get(i) instanceof Identifier identifier && identifier.parts().size() == 2) {
            groupBy.add(columnOf(identifier));
            i++;
        }
        while (i < args.size()) {
            if (args.get(i) instanceof StringLiteral nameLiteral && i + 1 < args.size()) {
                aggregates.add(new NamedExpression(nameLiteral.value(),
                        bindScalar(args.get(i + 1), RowContext.aggregate(groupBy))));
                i += 2;
            } else {
                throw DaxEngineException.unsupportedConstruct("SUMMARIZE: erwartet \"Name\", Ausdruck-Paare");
            }
        }
        return new LogicalPlan.Aggregate(input, groupBy, aggregates);
    }

    private LogicalPlan planGroupBy(List<DaxExpression> args) {
        requireArgs("GROUPBY", args, 2, Integer.MAX_VALUE);
        LogicalPlan input = planTable(args.get(0));
        List<BoundColumn> groupBy = new ArrayList<>();
        List<NamedExpression> aggregates = new ArrayList<>();
        int i = 1;
        while (i < args.size() && args.get(i) instanceof Identifier identifier && identifier.parts().size() == 2) {
            groupBy.add(columnOf(identifier));
            i++;
        }
        while (i < args.size()) {
            if (args.get(i) instanceof StringLiteral nameLiteral && i + 1 < args.size()) {
                aggregates.add(new NamedExpression(nameLiteral.value(), bindCurrentGroupAggregate(args.get(i + 1))));
                i += 2;
            } else {
                throw DaxEngineException.unsupportedConstruct("GROUPBY: erwartet \"Name\", Ausdruck-Paare");
            }
        }
        return new LogicalPlan.Aggregate(input, groupBy, aggregates);
    }

    /** {@code SUMX(CURRENTGROUP(), T[col])} und Verwandte. */
    private BoundExpression bindCurrentGroupAggregate(DaxExpression expression) {
        if (expression instanceof FunctionCall call && call.arguments().size() == 2
                && call.arguments().get(0) instanceof FunctionCall inner
                && "CURRENTGROUP".equalsIgnoreCase(inner.functionName())) {
            AggKind kind = switch (call.functionName().toUpperCase(Locale.ROOT)) {
                case "SUMX" -> AggKind.SUM;
                case "MINX" -> AggKind.MIN;
                case "MAXX" -> AggKind.MAX;
                case "AVERAGEX" -> AggKind.AVERAGE;
                case "COUNTX" -> AggKind.COUNT;
                default -> null;
            };
            if (kind != null && call.arguments().get(1) instanceof Identifier identifier
                    && identifier.parts().size() == 2) {
                return BoundExpression.Aggregate.overColumn(kind, columnOf(identifier));
            }
        }
        throw DaxEngineException
                .unsupportedConstruct("GROUPBY: nur <AGG>X(CURRENTGROUP(), Tabelle[Spalte]) wird unterstuetzt");
    }

    private LogicalPlan planTopN(List<DaxExpression> args) {
        requireArgs("TOPN", args, 2, Integer.MAX_VALUE);
        long n = longLiteral(args.get(0), "TOPN: N");
        LogicalPlan input = planTable(args.get(1));
        RowContext context = RowContext.of(input);
        List<SortKey> keys = new ArrayList<>();
        int i = 2;
        while (i < args.size()) {
            BoundExpression orderExpression = bindScalar(args.get(i), context);
            boolean descending = true; // DAX-Default: 0/DESC = absteigend
            if (i + 1 < args.size() && isOrderDirection(args.get(i + 1))) {
                descending = isDescending(args.get(i + 1));
                i += 2;
            } else {
                i += 1;
            }
            keys.add(new SortKey(orderExpression, descending));
        }
        if (keys.isEmpty()) {
            throw DaxEngineException.unsupportedConstruct("TOPN ohne OrderBy-Ausdruck");
        }
        return new LogicalPlan.TopN(input, n, keys);
    }

    private LogicalPlan planValues(List<DaxExpression> args, String function) {
        requireArgs(function, args, 1, 1);
        if (args.get(0) instanceof Identifier identifier && identifier.parts().size() == 2) {
            return new LogicalPlan.Values(columnOf(identifier));
        }
        throw DaxEngineException.unsupportedConstruct(function + ": nur Tabelle[Spalte] wird unterstuetzt");
    }

    private LogicalPlan planSetOp(List<DaxExpression> args, SetKind kind, String function) {
        requireArgs(function, args, 2, Integer.MAX_VALUE);
        LogicalPlan result = planTable(args.get(0));
        for (int i = 1; i < args.size(); i++) {
            LogicalPlan right = planTable(args.get(i));
            requireSameWidth(result, right, function);
            result = new LogicalPlan.SetOp(kind, result, right);
        }
        return result;
    }

    private LogicalPlan planCrossJoin(List<DaxExpression> args) {
        requireArgs("CROSSJOIN", args, 2, Integer.MAX_VALUE);
        List<LogicalPlan> inputs = args.stream().map(this::planTable).toList();
        return new LogicalPlan.CrossJoin(inputs);
    }

    private LogicalPlan planNaturalJoin(List<DaxExpression> args) {
        requireArgs("NATURALINNERJOIN", args, 2, 2);
        return new LogicalPlan.NaturalJoin(planTable(args.get(0)), planTable(args.get(1)));
    }

    // ------------------------------------------------------------------
    // Skalare Ausdruecke
    // ------------------------------------------------------------------

    /** Bindungskontext eines skalaren Ausdrucks. */
    public record RowContext(Optional<BoundTable> rowTable, List<BoundColumn> groupColumns, boolean rowLevel,
            java.util.Map<String, BoundExpression> variables) {

        static RowContext of(LogicalPlan input) {
            return new RowContext(baseTableOf(input), List.of(), true, java.util.Map.of());
        }

        static RowContext aggregate(List<BoundColumn> groupBy) {
            Optional<BoundTable> table = groupBy.isEmpty() ? Optional.empty()
                    : Optional.of(groupBy.get(0).table());
            return new RowContext(table, List.copyOf(groupBy), false, java.util.Map.of());
        }

        /** Erweitert den Scope um eine skalare Variable (VAR ... RETURN). */
        RowContext withVariable(String name, BoundExpression value) {
            java.util.Map<String, BoundExpression> extended = new java.util.HashMap<>(variables);
            extended.put(name.toLowerCase(Locale.ROOT), value);
            return new RowContext(rowTable, groupColumns, rowLevel, java.util.Map.copyOf(extended));
        }

        private static Optional<BoundTable> baseTableOf(LogicalPlan plan) {
            return switch (plan) {
                case LogicalPlan.Scan scan -> Optional.of(scan.table());
                case LogicalPlan.Filter filter -> baseTableOf(filter.input());
                case LogicalPlan.Project project -> baseTableOf(project.input());
                case LogicalPlan.TopN topN -> baseTableOf(topN.input());
                case LogicalPlan.Sort sort -> baseTableOf(sort.input());
                case LogicalPlan.StartAt startAt -> baseTableOf(startAt.input());
                default -> Optional.empty();
            };
        }
    }

    public BoundExpression bindScalar(DaxExpression expression, RowContext context) {
        return switch (expression) {
            case NumericLiteral literal -> new BoundExpression.Lit(literal.value(), ResultType.DECIMAL);
            case StringLiteral literal -> new BoundExpression.Lit(literal.value(), ResultType.STRING);
            case BooleanLiteral literal -> new BoundExpression.Lit(literal.value(), ResultType.BOOLEAN);
            case DateTimeLiteral literal -> throw DaxEngineException.unsupportedConstruct("dt\"...\"-Literal");
            case Identifier identifier -> bindIdentifier(identifier, context);
            case BinaryExpression binary -> new BoundExpression.Binary(binary.operator(),
                    bindScalar(binary.left(), context), bindScalarOrValueList(binary.right(), context));
            case UnaryExpression unary -> switch (unary.operator()) {
                case MINUS -> new BoundExpression.Negate(bindScalar(unary.operand(), context));
                case PLUS -> bindScalar(unary.operand(), context);
                case NOT -> new BoundExpression.Not(bindScalar(unary.operand(), context));
            };
            case FunctionCall call -> bindScalarFunction(call, context);
            case TableConstructor constructor -> throw DaxEngineException
                    .unsupportedConstruct("{ ... } ausserhalb von IN");
            case LetExpression let -> {
                RowContext scope = context;
                for (var declaration : let.variableDeclarations()) {
                    // Skalare VARs: gebundenen Ausdruck substituieren; ein
                    // Tabellenausdruck als VAR faellt beim Binden auf UNSUP.
                    scope = scope.withVariable(declaration.name(), bindScalar(declaration.expression(), scope));
                }
                yield bindScalar(let.returnExpression(), scope);
            }
            case LambdaExpression lambda -> throw DaxEngineException.unsupportedConstruct("Lambda-Ausdruck");
            case ParameterReference parameter -> boundParameter(parameter);
            default -> throw DaxEngineException
                    .unsupportedConstruct("Ausdruck der Art " + expression.getClass().getSimpleName());
        };
    }

    private BoundExpression bindScalarOrValueList(DaxExpression expression, RowContext context) {
        if (expression instanceof TableConstructor constructor) {
            List<BoundExpression> values = new ArrayList<>();
            constructor.rows().forEach(row -> {
                if (row.columns().size() != 1) {
                    throw DaxEngineException.unsupportedConstruct("IN { ... }: nur einspaltige Zeilen");
                }
                values.add(bindScalar(row.columns().get(0), context));
            });
            return new BoundExpression.ValueList(values);
        }
        return bindScalar(expression, context);
    }

    private BoundExpression bindIdentifier(Identifier identifier, RowContext context) {
        List<String> parts = identifier.parts();
        if (parts.size() == 2) {
            return new BoundExpression.ColumnRef(model.requireColumn(parts.get(0), parts.get(1)));
        }
        String name = parts.get(0);
        BoundExpression variable = context.variables().get(name.toLowerCase(Locale.ROOT));
        if (variable != null) {
            return variable;
        }
        if (measures.contains(name)) {
            BoundExpression body = bindScalar(measures.require(name).body(),
                    new RowContext(Optional.empty(), List.of(), false, java.util.Map.of()));
            if (context.rowLevel()) {
                // Kontexttransition: Zeile wird Filterkontext -> Subquery
                return new BoundExpression.MeasureCall(name, body);
            }
            // Aggregatkontext: inline (keine Zyklen-Erkennung, prä-1.0)
            return body;
        }
        if (context.rowTable().isPresent()) {
            Optional<BoundColumn> column = context.rowTable().get().column(name);
            if (column.isPresent()) {
                return new BoundExpression.ColumnRef(column.get());
            }
        }
        return new BoundExpression.ColumnRef(model.requireUniqueColumn(name));
    }

    private BoundExpression bindScalarFunction(FunctionCall call, RowContext context) {
        String name = call.functionName().toUpperCase(Locale.ROOT);
        List<DaxExpression> args = call.arguments();
        AggKind aggKind = switch (name) {
            case "SUM" -> AggKind.SUM;
            case "MIN" -> AggKind.MIN;
            case "MAX" -> AggKind.MAX;
            case "COUNT" -> AggKind.COUNT;
            case "COUNTA" -> AggKind.COUNTA;
            case "DISTINCTCOUNT" -> AggKind.DISTINCTCOUNT;
            case "AVERAGE" -> AggKind.AVERAGE;
            default -> null;
        };
        if (aggKind != null) {
            requireArgs(name, args, 1, 1);
            if (args.get(0) instanceof Identifier identifier && identifier.parts().size() == 2) {
                return BoundExpression.Aggregate.overColumn(aggKind, columnOf(identifier));
            }
            throw DaxEngineException.unsupportedConstruct(name + ": nur Tabelle[Spalte] als Argument");
        }
        return switch (name) {
            case "COUNTROWS" -> {
                requireArgs(name, args, 1, 1);
                if (args.get(0) instanceof Identifier identifier && identifier.parts().size() == 1) {
                    // Zaehlung ueber die Basistabelle
                    yield BoundExpression.Aggregate.countRows(model.requireTable(identifier.parts().get(0)));
                }
                if (args.get(0) instanceof FunctionCall related
                        && "RELATEDTABLE".equalsIgnoreCase(related.functionName())) {
                    yield new BoundExpression.AggregateX(AggKind.COUNTROWS,
                            relatedTableOf(related, context), null, true);
                }
                throw DaxEngineException
                        .unsupportedConstruct("COUNTROWS: Basistabelle oder RELATEDTABLE(...) als Argument");
            }
            case "SUMX", "MINX", "MAXX", "AVERAGEX", "COUNTX" -> {
                requireArgs(name, args, 2, 2);
                AggKind kind = switch (name) {
                    case "SUMX" -> AggKind.SUM;
                    case "MINX" -> AggKind.MIN;
                    case "MAXX" -> AggKind.MAX;
                    case "AVERAGEX" -> AggKind.AVERAGE;
                    default -> AggKind.COUNT;
                };
                if (args.get(0) instanceof Identifier identifier && identifier.parts().size() == 1) {
                    BoundTable table = model.requireTable(identifier.parts().get(0));
                    BoundExpression row = bindScalar(args.get(1),
                            new RowContext(Optional.of(table), List.of(), true, context.variables()));
                    yield new BoundExpression.AggregateX(kind, table, row, false);
                }
                if (args.get(0) instanceof FunctionCall related
                        && "RELATEDTABLE".equalsIgnoreCase(related.functionName())) {
                    BoundTable table = relatedTableOf(related, context);
                    BoundExpression row = bindScalar(args.get(1),
                            new RowContext(Optional.of(table), List.of(), true, context.variables()));
                    yield new BoundExpression.AggregateX(kind, table, row, true);
                }
                throw DaxEngineException
                        .unsupportedConstruct(name + ": Basistabelle oder RELATEDTABLE(...) als erstes Argument");
            }
            case "CALCULATE" -> bindCalculate(args, context);
            case "TOTALYTD" -> {
                requireArgs(name, args, 2, 2);
                BoundExpression inner = unwrapMeasure(bindScalar(args.get(0), context));
                if (!(args.get(1) instanceof Identifier identifier) || identifier.parts().size() != 2) {
                    throw DaxEngineException.unsupportedConstruct("TOTALYTD: erwartet Tabelle[Datumsspalte]");
                }
                yield new BoundExpression.TimeAggregate(BoundExpression.TimeKind.YTD, inner, columnOf(identifier));
            }
            case "RELATED" -> bindRelated(args, context);
            case "BLANK" -> new BoundExpression.Lit(null, ResultType.VARIANT);
            case "ISBLANK", "NOT", "DIVIDE", "IF" -> new BoundExpression.Call(name,
                    args.stream().map(a -> bindScalar(a, context)).toList());
            case "AND", "OR" -> {
                requireArgs(name, args, 2, 2);
                var op = "AND".equals(name) ? BinaryExpression.BinaryOperator.AND
                        : BinaryExpression.BinaryOperator.OR;
                yield new BoundExpression.Binary(op, bindScalar(args.get(0), context),
                        bindScalar(args.get(1), context));
            }
            default -> throw DaxEngineException.unsupportedFunction(name);
        };
    }

    private BoundExpression bindCalculate(List<DaxExpression> args, RowContext context) {
        requireArgs("CALCULATE", args, 1, Integer.MAX_VALUE);
        BoundExpression inner = bindScalar(args.get(0), context);
        if (!(inner instanceof BoundExpression.Aggregate) && !(inner instanceof BoundExpression.Calculate)
                && !(inner instanceof BoundExpression.MeasureCall)) {
            throw DaxEngineException
                    .unsupportedConstruct("CALCULATE: erstes Argument muss Aggregat oder Kennzahl sein");
        }
        // Zeitintelligenz-Modifikator: CALCULATE(x, SAMEPERIODLASTYEAR(T[D]))
        if (args.size() == 2 && args.get(1) instanceof FunctionCall modifier
                && "SAMEPERIODLASTYEAR".equalsIgnoreCase(modifier.functionName())) {
            return new BoundExpression.TimeAggregate(BoundExpression.TimeKind.SAME_PERIOD_LAST_YEAR,
                    unwrapMeasure(inner), dateColumnOf(modifier, "SAMEPERIODLASTYEAR"));
        }
        List<BoundExpression> filters = new ArrayList<>();
        for (int i = 1; i < args.size(); i++) {
            filters.add(calculateFilterOf(args.get(i), context));
        }
        return new BoundExpression.Calculate(unwrapMeasure(inner), filters);
    }

    /** Kennzahl-Referenz innerhalb von CALCULATE: Rumpf verwenden. */
    private static BoundExpression unwrapMeasure(BoundExpression inner) {
        return inner instanceof BoundExpression.MeasureCall call ? call.body() : inner;
    }

    private BoundColumn dateColumnOf(FunctionCall call, String function) {
        if (call.arguments().size() == 1 && call.arguments().get(0) instanceof Identifier identifier
                && identifier.parts().size() == 2) {
            return columnOf(identifier);
        }
        throw DaxEngineException.unsupportedConstruct(function + ": erwartet Tabelle[Datumsspalte]");
    }

    private BoundExpression calculateFilterOf(DaxExpression expression, RowContext context) {
        if (expression instanceof FunctionCall call
                && ("ALL".equalsIgnoreCase(call.functionName())
                        || "REMOVEFILTERS".equalsIgnoreCase(call.functionName()))) {
            requireArgs(call.functionName(), call.arguments(), 1, 1);
            if (call.arguments().get(0) instanceof Identifier identifier) {
                if (identifier.parts().size() == 1) {
                    return new BoundExpression.AllFilter(model.requireTable(identifier.parts().get(0)), null);
                }
                BoundColumn column = columnOf(identifier);
                return new BoundExpression.AllFilter(column.table(), column);
            }
            throw DaxEngineException.unsupportedConstruct(call.functionName() + ": erwartet Tabelle oder Spalte");
        }
        if (expression instanceof BinaryExpression binary) {
            BoundExpression left = bindScalar(binary.left(), context);
            if (left instanceof BoundExpression.ColumnRef columnRef) {
                var operator = binary.operator();
                if (operator == BinaryExpression.BinaryOperator.EQUAL
                        && bindScalar(binary.right(), context) instanceof BoundExpression.Lit lit) {
                    return new ColumnFilter(columnRef.column(), listOfValue(lit.value()));
                }
                if (operator == BinaryExpression.BinaryOperator.IN
                        && bindScalarOrValueList(binary.right(), context) instanceof BoundExpression.ValueList list) {
                    List<Object> values = new ArrayList<>();
                    for (BoundExpression value : list.values()) {
                        if (value instanceof BoundExpression.Lit lit) {
                            values.add(lit.value());
                        } else {
                            throw DaxEngineException.unsupportedConstruct("CALCULATE-Filter: IN nur mit Literalen");
                        }
                    }
                    return new ColumnFilter(columnRef.column(), values);
                }
                if ((operator == BinaryExpression.BinaryOperator.NOT_EQUAL
                        || operator == BinaryExpression.BinaryOperator.LESS_THAN
                        || operator == BinaryExpression.BinaryOperator.LESS_THAN_OR_EQUAL
                        || operator == BinaryExpression.BinaryOperator.GREATER_THAN
                        || operator == BinaryExpression.BinaryOperator.GREATER_THAN_OR_EQUAL)
                        && bindScalar(binary.right(), context) instanceof BoundExpression.Lit lit) {
                    return new BoundExpression.PredicateFilter(columnRef.column(), operator, lit.value());
                }
            }
        }
        throw DaxEngineException.unsupportedConstruct(
                "CALCULATE-Filter: Tabelle[Spalte] <op> Literal, IN { Literale }, ALL/REMOVEFILTERS");
    }

    private static List<Object> listOfValue(Object value) {
        List<Object> list = new ArrayList<>(1);
        list.add(value); // darf null (BLANK) sein
        return list;
    }

    /** RELATEDTABLE(T): T muss ueber eine aktive Beziehung zum Zeilenkontext haengen. */
    private BoundTable relatedTableOf(FunctionCall call, RowContext context) {
        requireArgs("RELATEDTABLE", call.arguments(), 1, 1);
        if (!(call.arguments().get(0) instanceof Identifier identifier) || identifier.parts().size() != 1) {
            throw DaxEngineException.unsupportedConstruct("RELATEDTABLE: erwartet eine Basistabelle");
        }
        BoundTable target = model.requireTable(identifier.parts().get(0));
        BoundTable rowTable = context.rowTable().orElseThrow(() -> new DaxEngineException(
                DaxEngineErrorCodes.RELATIONSHIP, "RELATEDTABLE ohne Zeilenkontext"));
        model.activeRelationship(target, rowTable)
                .orElseThrow(() -> new DaxEngineException(DaxEngineErrorCodes.RELATIONSHIP,
                        "Keine aktive Beziehung von " + target.name() + " nach " + rowTable.name()));
        return target;
    }

    private BoundExpression bindRelated(List<DaxExpression> args, RowContext context) {
        requireArgs("RELATED", args, 1, 1);
        if (!(args.get(0) instanceof Identifier identifier) || identifier.parts().size() != 2) {
            throw DaxEngineException.unsupportedConstruct("RELATED: erwartet Tabelle[Spalte]");
        }
        BoundColumn target = columnOf(identifier);
        BoundTable rowTable = context.rowTable().orElseThrow(() -> new DaxEngineException(
                DaxEngineErrorCodes.RELATIONSHIP, "RELATED ohne Zeilenkontext"));
        var relationship = model.activeRelationship(rowTable, target.table())
                .orElseThrow(() -> new DaxEngineException(DaxEngineErrorCodes.RELATIONSHIP,
                        "Keine aktive Beziehung von " + rowTable.name() + " nach " + target.table().name()));
        return new BoundExpression.RelatedColumnRef(target, relationship.from(), relationship.to());

    }

    // ------------------------------------------------------------------
    // Helfer
    // ------------------------------------------------------------------

    private LogicalPlan aggregationInput(List<BoundColumn> groupBy, List<NamedExpression> aggregates,
            String function) {
        List<BoundTable> tables = new ArrayList<>();
        groupBy.forEach(c -> addDistinct(tables, c.table()));
        aggregates.forEach(named -> collectTables(named.expression(), tables));
        if (tables.isEmpty()) {
            throw DaxEngineException.unsupportedConstruct(function + " ohne bindbare Tabellen");
        }
        if (tables.size() == 1) {
            return new LogicalPlan.Scan(tables.get(0));
        }
        // Faktentabelle (Quelle der Aggregate) mit den Dimensionstabellen
        // der Gruppierung ueber aktive Beziehungen verbinden
        BoundTable fact = tables.stream()
                .filter(t -> tables.stream().filter(o -> o != t)
                        .allMatch(o -> model.activeRelationship(t, o).isPresent()))
                .findFirst()
                .orElseThrow(() -> new DaxEngineException(DaxEngineErrorCodes.RELATIONSHIP,
                        function + ": keine aktive Beziehungskette zwischen " + tables.stream()
                                .map(BoundTable::name).toList()));
        LogicalPlan plan = new LogicalPlan.Scan(fact);
        for (BoundTable other : tables) {
            if (other != fact) {
                var relationship = model.activeRelationship(fact, other).orElseThrow();
                plan = new LogicalPlan.RelJoin(plan, other, relationship.from(), relationship.to());

            }
        }
        return plan;
    }

    private void collectTables(BoundExpression expression, List<BoundTable> tables) {
        switch (expression) {
            case BoundExpression.ColumnRef ref -> addDistinct(tables, ref.column().table());
            case BoundExpression.RelatedColumnRef ref -> addDistinct(tables, ref.column().table());
            case BoundExpression.Aggregate agg -> {
                if (agg.column() != null) {
                    addDistinct(tables, agg.column().table());
                }
                if (agg.table() != null) {
                    addDistinct(tables, agg.table());
                }
            }
            case BoundExpression.Calculate calc -> {
                collectTables(calc.inner(), tables);
                for (BoundExpression filter : calc.filters()) {
                    switch (filter) {
                        case BoundExpression.ColumnFilter cf -> addDistinct(tables, cf.column().table());
                        case BoundExpression.PredicateFilter pf -> addDistinct(tables, pf.column().table());
                        case BoundExpression.AllFilter af -> addDistinct(tables, af.table());
                        default -> {
                        }
                    }
                }
            }
            case BoundExpression.MeasureCall call -> collectTables(call.body(), tables);
            case BoundExpression.AggregateX aggX -> {
                addDistinct(tables, aggX.table());
                if (aggX.row() != null) {
                    collectTables(aggX.row(), tables);
                }
            }
            case BoundExpression.TimeAggregate time -> {
                collectTables(time.inner(), tables);
                addDistinct(tables, time.dateColumn().table());
            }
            case BoundExpression.Binary binary -> {
                collectTables(binary.left(), tables);
                collectTables(binary.right(), tables);
            }
            case BoundExpression.Call call -> call.arguments().forEach(a -> collectTables(a, tables));
            case BoundExpression.MeasureRef ref -> {
                // Kennzahl-Rumpf am Verwendungsort binden und mitzaehlen
                var definition = measures.require(ref.measureName());
                collectTables(bindScalar(definition.body(), new RowContext(Optional.empty(), List.of(), false, java.util.Map.of())), tables);
            }
            default -> {
                // Literale u. ae. tragen keine Tabellen bei
            }
        }
    }

    private static void addDistinct(List<BoundTable> tables, BoundTable table) {
        if (!tables.contains(table)) {
            tables.add(table);
        }
    }

    private BoundColumn columnOf(Identifier identifier) {
        List<String> parts = identifier.parts();
        return model.requireColumn(parts.get(0), parts.get(1));
    }

    private int ordinalOf(List<PlanColumn> output, DaxExpression expression) {
        if (expression instanceof Identifier identifier) {
            String needle = identifier.parts().size() == 2
                    ? identifier.parts().get(0) + "[" + identifier.parts().get(1) + "]"
                    : identifier.parts().get(0);
            for (int i = 0; i < output.size(); i++) {
                PlanColumn column = output.get(i);
                if (column.name().equalsIgnoreCase(needle)
                        || (column.source() != null && column.source().name().equalsIgnoreCase(needle))
                        || column.name().equalsIgnoreCase("[" + needle + "]")) {
                    return i;
                }
            }
        }
        throw new DaxEngineException(DaxEngineErrorCodes.BIND_COLUMN,
                "ORDER BY: Spalte nicht im Ergebnis: " + expression);
    }

    private static void requireArgs(String function, List<DaxExpression> args, int min, int max) {
        if (args.size() < min || args.size() > max) {
            throw DaxEngineException.unsupportedConstruct(function + ": unerwartete Argumentanzahl " + args.size());
        }
    }

    private void requireSameWidth(LogicalPlan left, LogicalPlan right, String function) {
        if (left.output().size() != right.output().size()) {
            throw new DaxEngineException(DaxEngineErrorCodes.TYPE,
                    function + ": Spaltenzahl passt nicht (" + left.output().size() + " vs "
                            + right.output().size() + ")");
        }
    }

    private static String stringLiteral(DaxExpression expression, String what) {
        if (expression instanceof StringLiteral literal) {
            return literal.value();
        }
        throw DaxEngineException.unsupportedConstruct(what + " muss ein String-Literal sein");
    }

    private static long longLiteral(DaxExpression expression, String what) {
        if (expression instanceof NumericLiteral literal) {
            return literal.value().longValueExact();
        }
        throw DaxEngineException.unsupportedConstruct(what + " muss ein numerisches Literal sein");
    }

    private static boolean isOrderDirection(DaxExpression expression) {
        if (expression instanceof NumericLiteral literal) {
            long v = literal.value().longValue();
            return v == 0 || v == 1;
        }
        if (expression instanceof Identifier identifier && identifier.parts().size() == 1) {
            String name = identifier.parts().get(0);
            return "ASC".equalsIgnoreCase(name) || "DESC".equalsIgnoreCase(name);
        }
        return false;
    }

    private static boolean isDescending(DaxExpression expression) {
        if (expression instanceof NumericLiteral literal) {
            return literal.value().longValue() == 0; // 0 = DESC (DAX-Konvention)
        }
        Identifier identifier = (Identifier) expression;
        return "DESC".equalsIgnoreCase(identifier.parts().get(0));
    }
}
