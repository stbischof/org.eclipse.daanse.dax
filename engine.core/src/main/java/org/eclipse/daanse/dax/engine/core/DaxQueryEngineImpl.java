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
package org.eclipse.daanse.dax.engine.core;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.daanse.cwm.model.cwmx.tabular.Measure;
import org.eclipse.daanse.cwm.model.cwmx.tabular.TableInfo;
import org.eclipse.daanse.dax.engine.api.DaxColumnDescriptor;
import org.eclipse.daanse.dax.engine.api.DaxEngineErrorCodes;
import org.eclipse.daanse.dax.engine.api.DaxEngineException;
import org.eclipse.daanse.dax.engine.api.DaxEngineResult;
import org.eclipse.daanse.dax.engine.api.DaxEngineSession;
import org.eclipse.daanse.dax.engine.api.DaxQueryEngine;
import org.eclipse.daanse.dax.engine.core.binder.BoundModel;
import org.eclipse.daanse.dax.engine.core.binder.MeasureRegistry;
import org.eclipse.daanse.dax.engine.core.binder.TabularBinder;
import org.eclipse.daanse.dax.engine.core.eval.ResidualEvaluator;
import org.eclipse.daanse.dax.engine.core.plan.LogicalPlan;
import org.eclipse.daanse.dax.engine.core.plan.PlanColumn;
import org.eclipse.daanse.dax.engine.core.planner.DaxPlanner;
import org.eclipse.daanse.dax.engine.core.sql.SqlPlanCompiler;
import org.eclipse.daanse.dax.engine.core.sql.SqlPlanCompiler.CompiledQuery;
import org.eclipse.daanse.dax.model.api.DaxStatement;
import org.eclipse.daanse.dax.model.api.DefineMeasureClause;
import org.eclipse.daanse.dax.model.api.EvaluateStatement;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.eclipse.daanse.dax.parser.api.DaxParserProvider;
import org.eclipse.daanse.sql.statement.api.render.RenderedSql;
import org.eclipse.daanse.sql.statement.render.DialectSqlRenderer;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Hybride DAX-Engine: bindet die Anfrage gegen CWM+Tabular, plant sie
 * logisch, kompiliert den SQL-faehigen Teil ueber das sql-Repo
 * (SelectStatementBuilder → DialectSqlRenderer → StatementExecutor) und
 * wendet die Residual-Operationen (Sortierung, TOPN-Ties, START AT,
 * zeilenweise Praedikate) ueber den geholten Zeilen an.
 *
 * <p>Bewusst kein olap-/MDX-/transform.*-Import; Zugriffskontrolle findet
 * in dieser Ausbaustufe nicht statt.</p>
 */
@Component(service = DaxQueryEngine.class)
public class DaxQueryEngineImpl implements DaxQueryEngine {

    private static final Logger LOGGER = LoggerFactory.getLogger(DaxQueryEngineImpl.class);

    private final DaxParserProvider parserProvider;

    @org.osgi.service.component.annotations.Activate
    public DaxQueryEngineImpl(@Reference DaxParserProvider parserProvider) {
        this.parserProvider = parserProvider;
    }

    @Override
    public DaxEngineResult executeQuery(String daxText, DaxEngineSession session) {
        DaxStatement statement = parse(daxText);
        if (statement.evaluateStatements().size() != 1) {
            throw DaxEngineException.unsupportedConstruct(
                    "genau ein EVALUATE je Anfrage (gefunden: " + statement.evaluateStatements().size()
                            + "); Batches laufen ueber executeQueryBatch");
        }
        return executeStatement(statement, session).get(0);
    }

    @Override
    public List<DaxEngineResult> executeQueryBatch(String daxText, DaxEngineSession session) {
        return executeStatement(parse(daxText), session);
    }

    /** Bindet einmal, plant und fuehrt dann jedes EVALUATE des Statements aus. */
    private List<DaxEngineResult> executeStatement(DaxStatement statement, DaxEngineSession session) {
        BoundModel model = new TabularBinder().bind(session);
        MeasureRegistry measures = modelMeasures(session);
        registerDefinedMeasures(statement, measures);

        DaxPlanner planner = new DaxPlanner(model, measures, session.parameters());
        List<DaxEngineResult> results = new ArrayList<>(statement.evaluateStatements().size());
        for (EvaluateStatement evaluate : statement.evaluateStatements()) {
            results.add(executeEvaluate(planner, model, evaluate, session));
        }
        return List.copyOf(results);
    }

    private DaxEngineResult executeEvaluate(DaxPlanner planner, BoundModel model, EvaluateStatement evaluate,
            DaxEngineSession session) {
        LogicalPlan plan = planner.plan(evaluate);

        CompiledQuery compiled = new SqlPlanCompiler(model).compile(plan);
        RenderedSql rendered = new DialectSqlRenderer(session.dialect()).render(compiled.statement());
        LOGGER.debug("DAX -> SQL: {}", rendered.sql());

        List<List<Object>> rows;
        try {
            int width = compiled.columns().size();
            rows = session.executor().query(rendered, row -> {
                List<Object> values = new ArrayList<>(width);
                for (int i = 0; i < width; i++) {
                    values.add(row.get(i));
                }
                return values;
            });
        } catch (RuntimeException e) {
            LOGGER.error("SQL-Ausfuehrung fehlgeschlagen: {}", rendered.sql(), e);
            throw new DaxEngineException(DaxEngineErrorCodes.SQL, "SQL-Ausfuehrung fehlgeschlagen: " + e.getMessage(),
                    e);
        }

        rows = new ResidualEvaluator().apply(compiled.residuals(), rows);

        List<DaxColumnDescriptor> descriptors = compiled.columns().stream().map(PlanColumn::toDescriptor).toList();
        return new DaxEngineResult(descriptors, rows);
    }

    private DaxStatement parse(String daxText) {
        try {
            return parserProvider.newParser(daxText).parseDaxStatement();
        } catch (DaxParserException e) {
            throw new DaxEngineException(DaxEngineErrorCodes.PARSE, "Syntaxfehler: " + e.getMessage(), e);
        }
    }

    private MeasureRegistry modelMeasures(DaxEngineSession session) {
        MeasureRegistry measures = new MeasureRegistry();
        for (TableInfo table : session.tabularModel().getTables()) {
            for (Measure measure : table.getMeasures()) {
                if (measure.getExpression() == null || measure.getExpression().isBlank()) {
                    continue;
                }
                try {
                    measures.register(measure.getName(),
                            parserProvider.newParser(measure.getExpression()).parseExpression());
                } catch (DaxParserException e) {
                    LOGGER.warn("Modell-Kennzahl [{}] nicht parsebar, ignoriert: {}", measure.getName(),
                            e.getMessage());
                }
            }
        }
        return measures;
    }

    private void registerDefinedMeasures(DaxStatement statement, MeasureRegistry measures) {
        statement.defineClauses().forEach(clause -> {
            if (clause instanceof DefineMeasureClause measureClause) {
                measures.register(measureClause.measureName(), measureClause.expression());
            } else {
                throw DaxEngineException.unsupportedConstruct("DEFINE: nur MEASURE wird unterstuetzt (v1)");
            }
        });
    }
}
