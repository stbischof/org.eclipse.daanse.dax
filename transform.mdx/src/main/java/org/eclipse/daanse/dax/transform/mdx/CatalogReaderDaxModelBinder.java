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
package org.eclipse.daanse.dax.transform.mdx;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.eclipse.daanse.dax.transform.api.DaxBindException;
import org.eclipse.daanse.dax.transform.api.DaxModelBinder;
import org.eclipse.daanse.dax.transform.api.TabularNameProjection;
import org.eclipse.daanse.olap.api.catalog.CatalogReader;
import org.eclipse.daanse.olap.api.element.Cube;
import org.eclipse.daanse.olap.api.element.Dimension;
import org.eclipse.daanse.olap.api.element.Hierarchy;
import org.eclipse.daanse.olap.api.element.Level;
import org.eclipse.daanse.olap.api.element.Member;

/**
 * Binds tabular DAX names against a role-filtered {@link CatalogReader}.
 * Objects the reader does not surface are reported as unknown
 * ({@code DAX-BIND-*}), never as forbidden, so no existence information
 * leaks to unauthorized callers.
 */
public class CatalogReaderDaxModelBinder implements DaxModelBinder, MemberValueResolver, TableIntrospection {

    private final CatalogReader reader;
    private final Cube cube;
    private final TabularNameProjection names;

    public CatalogReaderDaxModelBinder(CatalogReader reader, Cube cube, TabularNameProjection names) {
        this.reader = reader;
        this.cube = cube;
        this.names = names;
    }

    @Override
    public BoundColumn bindColumn(String tableName, String columnName) {
        Dimension dimension = findDimension(tableName);
        if (dimension == null) {
            throw DaxBindException.unknownTable(tableName);
        }
        List<BoundColumn> matches = new ArrayList<>();
        for (Hierarchy hierarchy : reader.getDimensionHierarchies(dimension)) {
            for (Level level : reader.getHierarchyLevels(hierarchy)) {
                if (!level.isAll() && names.matches(names.columnNameOf(level), columnName)) {
                    matches.add(new BoundColumn(level, level.getUniqueName()));
                }
            }
        }
        if (matches.isEmpty()) {
            throw DaxBindException.unknownColumn(tableName, columnName);
        }
        if (matches.size() > 1) {
            throw DaxBindException.ambiguous(tableName, columnName,
                    matches.stream().map(BoundColumn::mdxUniqueName).toList());
        }
        return matches.get(0);
    }

    @Override
    public BoundMeasure bindMeasure(String measureName) {
        for (Dimension dimension : reader.getCubeDimensions(cube)) {
            if (!dimension.isMeasures()) {
                continue;
            }
            for (Hierarchy hierarchy : reader.getDimensionHierarchies(dimension)) {
                for (Level level : reader.getHierarchyLevels(hierarchy)) {
                    for (Member member : reader.getLevelMembers(level, true)) {
                        if (names.matches(names.measureNameOf(member), measureName)) {
                            return new BoundMeasure(member, member.getUniqueName());
                        }
                    }
                }
            }
        }
        throw DaxBindException.unknownMeasure(measureName);
    }

    @Override
    public BoundTable bindTable(String tableName) {
        Dimension dimension = findDimension(tableName);
        if (dimension == null) {
            throw DaxBindException.unknownTable(tableName);
        }
        List<BoundColumn> columns = new ArrayList<>();
        for (Hierarchy hierarchy : reader.getDimensionHierarchies(dimension)) {
            for (Level level : reader.getHierarchyLevels(hierarchy)) {
                if (!level.isAll()) {
                    columns.add(new BoundColumn(level, level.getUniqueName()));
                }
            }
        }
        return new BoundTable(List.copyOf(columns));
    }

    /** The dimension behind a table name, or {@code null} if none is visible. */
    public Dimension findDimension(String tableName) {
        for (Dimension dimension : reader.getCubeDimensions(cube)) {
            if (!dimension.isMeasures() && names.matches(names.tableNameOf(dimension), tableName)) {
                return dimension;
            }
        }
        return null;
    }

    /** Whether the table name resolves to a measures-only dimension (a "fact table"). */
    public boolean isFactTable(String tableName) {
        for (Dimension dimension : reader.getCubeDimensions(cube)) {
            if (dimension.isMeasures() && names.matches(names.tableNameOf(dimension), tableName)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public Optional<Member> lookupMemberByValue(BoundColumn column, String value) {
        for (Member member : reader.getLevelMembers(column.level(), false)) {
            if (value.equalsIgnoreCase(member.getName()) || value.equalsIgnoreCase(member.getCaption())) {
                return Optional.of(member);
            }
        }
        return Optional.empty();
    }
}
