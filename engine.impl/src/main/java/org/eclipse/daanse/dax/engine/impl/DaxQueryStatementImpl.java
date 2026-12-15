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
 *   dbulahov - initial
 */
package org.eclipse.daanse.dax.engine.impl;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.ScheduledExecutorService;

import org.eclipse.daanse.dax.engine.api.DaxCancelledException;
import org.eclipse.daanse.dax.engine.api.DaxException;
import org.eclipse.daanse.dax.engine.api.DaxExecutionException;
import org.eclipse.daanse.dax.engine.api.DaxQueryStatement;
import org.eclipse.daanse.dax.engine.api.DaxResult;
import org.eclipse.daanse.dax.engine.api.DaxSemanticException;
import org.eclipse.daanse.dax.engine.api.DaxSyntaxException;
import org.eclipse.daanse.dax.engine.api.DaxType;
import org.eclipse.daanse.dax.engine.impl.model.TabularModel;
import org.eclipse.daanse.dax.engine.impl.model.TabularModelBuilder;
import org.eclipse.daanse.dax.engine.impl.plan.Binder;
import org.eclipse.daanse.dax.engine.impl.plan.QueryPlan;
import org.eclipse.daanse.dax.model.api.DaxStatement;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.eclipse.daanse.dax.parser.api.DaxParserProvider;
import org.eclipse.daanse.olap.api.catalog.CatalogReader;
import org.eclipse.daanse.olap.api.connection.Connection;
import org.eclipse.daanse.olap.api.element.Cube;
import org.eclipse.daanse.olap.api.tabular.TableView;

/**
 * Executes DAX queries on an OLAP connection: parses the query, binds it to
 * the tabular view of the cube as the connection's role sees it, and leaves
 * computing the tables to the {@link DaxResultImpl}.
 */
final class DaxQueryStatementImpl implements DaxQueryStatement {

    private final Connection connection;
    private final Optional<String> cube;
    private final DaxParserProvider parsers;
    private final ScheduledExecutorService timeouts;

    private final Map<String, Object> parameters = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private Duration timeout = Duration.ZERO;
    private DaxResultImpl result;
    private volatile QueryControl control;
    private volatile boolean closed;

    DaxQueryStatementImpl(Connection connection, Optional<String> cube, DaxParserProvider parsers,
            ScheduledExecutorService timeouts) {
        this.connection = Objects.requireNonNull(connection, "connection");
        this.cube = cube;
        this.parsers = parsers;
        this.timeouts = timeouts;
    }

    @Override
    public void setParameter(String name, Object value) {
        checkOpen();
        Objects.requireNonNull(name, "name");
        if (value != null) {
            DaxType.of(value);
        }
        parameters.put(name, value);
    }

    @Override
    public void setTimeout(Duration timeout) {
        checkOpen();
        if (timeout.isNegative()) {
            throw new IllegalArgumentException("negative timeout: " + timeout);
        }
        this.timeout = timeout;
    }

    @Override
    public DaxResult execute(String daxText) throws DaxException {
        checkOpen();
        Objects.requireNonNull(daxText, "daxText");
        closeResult();
        QueryControl query = new QueryControl();
        control = query;
        query.startTimer(timeouts, timeout);
        try {
            DaxStatement statement = parse(daxText);
            Target target = target();
            TabularModel model = TabularModelBuilder.build(connection.getCatalogReader(), target.cube(),
                    target.view());
            // FORMAT writes in the connection's language, as XMLA's LocaleIdentifier gives it
            Locale locale = connection.getLocale() != null ? connection.getLocale() : Locale.US;
            QueryPlan plan = new Binder(model, parameters, locale).bind(statement);
            query.check();
            result = new DaxResultImpl(plan.evaluates(), model.cube(), new MdxRunner(connection, query), query);
            return result;
        } catch (DaxException e) {
            query.close();
            throw e;
        } catch (RuntimeException e) {
            query.close();
            throw new DaxExecutionException("preparing the query failed: " + e.getMessage(), e);
        }
    }

    /** The number Analysis Services gives a query its parser refuses. */
    static final long SYNTAX_INCORRECT = 0xC10E0002L;

    /** The number Analysis Services gives a query that ends before it is complete. */
    static final long END_OF_INPUT = 0xC10E0001L;

    private DaxStatement parse(String daxText) throws DaxSyntaxException {
        try {
            return parsers.newParser(daxText).parseDaxStatement();
        } catch (DaxParserException e) {
            String message = e.getMessage() == null ? "invalid DAX" : e.getMessage().strip();
            boolean placed = e.line() != DaxParserException.UNKNOWN_POSITION;
            // the position goes into the message too, for a caller that passes the message on alone
            String position = e.line() + ":" + e.column();
            if (placed && !message.contains(position)) {
                message = message + " (line " + e.line() + ", column " + e.column() + ")";
            }
            // Analysis Services: 0xC10E0002 "Parser: The syntax for '...' is incorrect.", 0xC10E0001 "Parser: The
            // end of the input was reached."
            throw new DaxSyntaxException(message, placed && pastTheEnd(daxText, e.line(), e.column()) ? END_OF_INPUT
                    : SYNTAX_INCORRECT, placed ? new DaxException.Location(e.line(), e.column()) : null, e);
        }
    }

    /** @return whether the place, 1-based, lies after the last character of the text that is no white space */
    static boolean pastTheEnd(String text, int line, int column) {
        String content = text.stripTrailing();
        int lastLine = 1;
        int lastColumn = 0;
        for (int i = 0; i < content.length(); i++) {
            if (content.charAt(i) == '\n') {
                lastLine++;
                lastColumn = 0;
            } else {
                lastColumn++;
            }
        }
        return line > lastLine || line == lastLine && column > lastColumn;
    }

    /** The cube a query reads and the view its tables are named in. */
    private record Target(Cube cube, TableView view) {
    }

    /**
     * The cube the property {@code Cube} names, or the only one, in the view the context of the connection is set
     * to; where it names a perspective, the perspective's cube, in the view the server added the perspective for, else
     * in the cube's (with the view Both a cube shows under its own name as its dimensions).
     */
    private Target target() throws DaxSemanticException {
        TableView view;
        try {
            view = connection.getContext().getConfig().tableView();
        } catch (IllegalArgumentException e) {
            throw new DaxSemanticException(e.getMessage());
        }
        if (cube.isPresent()) {
            CatalogReader reader = connection.getCatalogReader();
            Optional<Cube> named = reader.getCubes().stream().filter(c -> c.getName().equalsIgnoreCase(cube.get()))
                    .findFirst();
            if (named.isPresent()) {
                return new Target(named.get(), view.ofTheCube());
            }
            Optional<org.eclipse.daanse.olap.api.element.Perspective> perspective = reader.getPerspectives().stream()
                    .filter(p -> p.getName().equalsIgnoreCase(cube.get())).findFirst();
            if (perspective.isPresent()) {
                return new Target(perspective.get().getCube(),
                        perspective.get().tableView().orElse(view.ofTheCube()));
            }
            throw new DaxSemanticException("the cube '" + cube.get() + "' does not exist");
        }
        return new Target(cube(), view.ofTheCube());
    }

    private Cube cube() throws DaxSemanticException {
        CatalogReader reader = connection.getCatalogReader();
        List<Cube> cubes = reader.getCubes();
        if (cubes.size() != 1) {
            // neither [MS-SSAS] nor ADOMD.NET has a rule choosing one of several: it is refused, not guessed
            throw new DaxSemanticException("the catalog has " + cubes.size() + " cubes and the query names none: set"
                    + " the Cube property (XMLA, or Cube= in the connection string) to one of "
                    + cubes.stream().map(c -> "'" + c.getName() + "'").collect(java.util.stream.Collectors.joining(", ")));
        }
        return cubes.get(0);
    }

    @Override
    public void cancel() {
        QueryControl query = control;
        if (query != null) {
            query.stop(DaxCancelledException.Reason.CANCELLED);
        }
    }

    @Override
    public void close() {
        closed = true;
        closeResult();
    }

    private void closeResult() {
        if (result != null) {
            result.close();
            result = null;
        }
    }

    private void checkOpen() {
        if (closed) {
            throw new IllegalStateException("the statement is closed");
        }
    }
}
