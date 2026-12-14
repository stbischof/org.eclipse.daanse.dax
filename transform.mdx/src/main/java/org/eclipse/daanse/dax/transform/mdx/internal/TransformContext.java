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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.transform.api.DaxModelBinder;
import org.eclipse.daanse.dax.transform.mdx.MdxIdentifierQuoter;
import org.eclipse.daanse.dax.transform.mdx.MemberValueResolver;
import org.eclipse.daanse.olap.api.element.Member;

/**
 * Mutable per-query state of one transformation: the binder, the collected
 * groupBy/measure columns, the WITH member definitions with their solve
 * order counter, and the variable scopes for VAR substitution.
 */
public class TransformContext {

    private final DaxModelBinder binder;
    private final MemberValueResolver memberValueResolver;
    private final String cubeName;
    private final Map<String, Object> parameters;

    private final LinkedHashMap<String, GroupByColumn> groupBy = new LinkedHashMap<>();
    private final List<MeasureColumn> measures = new ArrayList<>();
    private final List<WithMemberDef> withMembers = new ArrayList<>();
    /** DEFINE MEASURE names (lower-cased) to their generated MDX unique name. */
    private final Map<String, String> definedMeasures = new LinkedHashMap<>();
    private final Deque<Map<String, DaxExpression>> varScopes = new ArrayDeque<>();
    private int solveOrder;

    public TransformContext(DaxModelBinder binder, String cubeName) {
        this(binder, cubeName, Map.of());
    }

    /**
     * @param parameters XMLA-Anfrageparameter fuer {@code @Name}-Referenzen
     *                   (Name ohne {@code @})
     */
    public TransformContext(DaxModelBinder binder, String cubeName, Map<String, Object> parameters) {
        this.binder = binder;
        this.memberValueResolver = binder instanceof MemberValueResolver resolver ? resolver : null;
        this.cubeName = cubeName;
        this.parameters = Map.copyOf(parameters);
    }

    public DaxModelBinder binder() {
        return binder;
    }

    /**
     * Schlaegt einen {@code @Name}-Parameter nach; eine Referenz ohne
     * gebundenen Wert ist ein Bindungsfehler des Aufrufers.
     */
    public Object parameter(String name) {
        Object value = parameters.get(name);
        if (value == null) {
            throw org.eclipse.daanse.dax.transform.api.DaxBindException.unknownParameter(name);
        }
        return value;
    }

    public String cubeName() {
        return cubeName;
    }

    public Optional<Member> lookupMemberByValue(DaxModelBinder.BoundColumn column, String value) {
        if (memberValueResolver == null) {
            return Optional.empty();
        }
        return memberValueResolver.lookupMemberByValue(column, value);
    }

    // --- groupBy columns -------------------------------------------------

    public GroupByColumn addGroupBy(String tableName, String columnName) {
        return groupBy.computeIfAbsent(groupByKey(tableName, columnName),
                key -> new GroupByColumn(tableName, columnName, binder.bindColumn(tableName, columnName)));
    }

    public GroupByColumn findGroupBy(String tableName, String columnName) {
        return groupBy.get(groupByKey(tableName, columnName));
    }

    public List<GroupByColumn> groupByColumns() {
        return List.copyOf(groupBy.values());
    }

    private static String groupByKey(String tableName, String columnName) {
        return (tableName + "[" + columnName + "]").toLowerCase(Locale.ROOT);
    }

    // --- measure columns --------------------------------------------------

    public void addMeasure(MeasureColumn measure) {
        measures.add(measure);
    }

    public List<MeasureColumn> measureColumns() {
        return List.copyOf(measures);
    }

    // --- WITH members and DEFINE MEASURE registry --------------------------

    public String defineMeasure(String measureName, String mdxExpression) {
        String uniqueName = "[Measures]." + MdxIdentifierQuoter.quote(measureName);
        solveOrder += 10;
        withMembers.add(new WithMemberDef(uniqueName, mdxExpression, solveOrder));
        definedMeasures.put(measureName.toLowerCase(Locale.ROOT), uniqueName);
        return uniqueName;
    }

    public Optional<String> definedMeasure(String measureName) {
        return Optional.ofNullable(definedMeasures.get(measureName.toLowerCase(Locale.ROOT)));
    }

    public List<WithMemberDef> withMembers() {
        return List.copyOf(withMembers);
    }

    // --- VAR scopes ---------------------------------------------------------

    public void pushVarScope(Map<String, DaxExpression> scope) {
        varScopes.push(scope);
    }

    public void popVarScope() {
        varScopes.pop();
    }

    public Optional<DaxExpression> resolveVar(String name) {
        for (Map<String, DaxExpression> scope : varScopes) {
            DaxExpression expression = scope.get(name.toLowerCase(Locale.ROOT));
            if (expression != null) {
                return Optional.of(expression);
            }
        }
        return Optional.empty();
    }
}
