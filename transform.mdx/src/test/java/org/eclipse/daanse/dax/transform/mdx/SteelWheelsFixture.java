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

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.eclipse.daanse.dax.parser.ccc.CCCDaxParserProvider;
import org.eclipse.daanse.dax.transform.api.DaxBindException;
import org.eclipse.daanse.dax.transform.api.DaxConversionContext;
import org.eclipse.daanse.dax.transform.api.DaxModelBinder;
import org.eclipse.daanse.dax.transform.api.DaxTransformationResult;
import org.eclipse.daanse.sql.model.type.Datatype;
import org.eclipse.daanse.olap.api.element.Dimension;
import org.eclipse.daanse.olap.api.element.Hierarchy;
import org.eclipse.daanse.olap.api.element.Level;
import org.eclipse.daanse.olap.api.element.LevelType;
import org.eclipse.daanse.olap.api.element.Member;

/**
 * Test fixture: the illustrative SteelWheels namespace of the concept
 * document, built from Mockito mocks of the olap.api element interfaces and
 * a map-backed {@link DaxModelBinder}.
 */
public final class SteelWheelsFixture {

    public static final String CUBE = "SteelWheelsSales";

    private final FakeBinder binder = new FakeBinder();

    /** The default model used by most golden tests. */
    public static SteelWheelsFixture standard() {
        SteelWheelsFixture fixture = new SteelWheelsFixture();
        fixture.attributeDimension("Product", "Line", "Vendor", "Product");
        fixture.attributeDimension("Markets", "Territory", "Country");
        fixture.attributeTimeDimension("Time", "Years");
        fixture.measure("Sales");
        fixture.measure("Quantity");
        fixture.member("Markets", "Territory", "EMEA");
        fixture.member("Markets", "Territory", "NA");
        fixture.member("Markets", "Country", "Germany");
        fixture.member("Time", "Years", "2004");
        fixture.member("Time", "Years", "2005");
        return fixture;
    }

    public FakeBinder binder() {
        return binder;
    }

    public DaxConversionContext context() {
        return new DaxConversionContext(binder, CUBE);
    }

    public DaxTransformationResult convert(String dax) {
        return new DaxToMdxConverterService(new CCCDaxParserProvider()).convert(dax, context());
    }

    /** Collapses whitespace so golden comparisons ignore layout. */
    public static String normalize(String mdx) {
        return mdx.replaceAll("\\s+", " ").replace("( ", "(").replace(" )", ")").trim();
    }

    // --- model building ---------------------------------------------------

    /** A dimension with one single-level attribute hierarchy per column. */
    public void attributeDimension(String dimensionName, String... columns) {
        buildDimension(dimensionName, null, false, columns);
    }

    /** Like {@link #attributeDimension} but typed as a time dimension. */
    public void attributeTimeDimension(String dimensionName, String... columns) {
        buildDimension(dimensionName, null, true, columns);
    }

    /**
     * A time dimension with ONE drill hierarchy (unique name = dimension
     * name) containing the given levels top-down, e.g. Years > Quarters >
     * Months > Date.
     */
    public void drillTimeDimension(String dimensionName, Map<String, LevelType> levels) {
        Dimension dimension = mock(Dimension.class);
        when(dimension.getName()).thenReturn(dimensionName);
        when(dimension.isMeasures()).thenReturn(false);
        when(dimension.getDimensionType())
                .thenReturn(org.eclipse.daanse.olap.api.element.DimensionType.TIME_DIMENSION);

        Hierarchy hierarchy = mock(Hierarchy.class);
        String hierarchyUnique = "[" + dimensionName + "]";
        when(hierarchy.getName()).thenReturn(dimensionName);
        when(hierarchy.getUniqueName()).thenReturn(hierarchyUnique);
        when(hierarchy.getDimension()).thenReturn(dimension);

        List<Level> levelMocks = new ArrayList<>();
        for (Map.Entry<String, LevelType> entry : levels.entrySet()) {
            Level level = mock(Level.class);
            when(level.getName()).thenReturn(entry.getKey());
            when(level.getUniqueName()).thenReturn(hierarchyUnique + ".[" + entry.getKey() + "]");
            when(level.getHierarchy()).thenReturn(hierarchy);
            when(level.getLevelType()).thenReturn(entry.getValue());
            when(level.isAll()).thenReturn(false);
            levelMocks.add(level);
            binder.columns.put(key(dimensionName, entry.getKey()),
                    new DaxModelBinder.BoundColumn(level, level.getUniqueName()));
        }
        org.mockito.Mockito.doReturn(levelMocks).when(hierarchy).getLevels();
        when(dimension.getHierarchies()).thenAnswer(invocation -> List.of(hierarchy));
        binder.tables.put(dimensionName.toLowerCase(Locale.ROOT), levelMocks.stream()
                .map(level -> new DaxModelBinder.BoundColumn(level, level.getUniqueName())).toList());
    }

    private void buildDimension(String dimensionName, Integer approxRowCount, boolean time, String... columns) {
        Dimension dimension = mock(Dimension.class);
        when(dimension.getName()).thenReturn(dimensionName);
        when(dimension.isMeasures()).thenReturn(false);
        when(dimension.getDimensionType()).thenReturn(time
                ? org.eclipse.daanse.olap.api.element.DimensionType.TIME_DIMENSION
                : org.eclipse.daanse.olap.api.element.DimensionType.STANDARD_DIMENSION);

        List<Hierarchy> hierarchies = new ArrayList<>();
        List<DaxModelBinder.BoundColumn> boundColumns = new ArrayList<>();
        for (String column : columns) {
            Hierarchy hierarchy = mock(Hierarchy.class);
            String hierarchyUnique = "[" + dimensionName + "].[" + column + "]";
            when(hierarchy.getName()).thenReturn(column);
            when(hierarchy.getUniqueName()).thenReturn(hierarchyUnique);
            when(hierarchy.getDimension()).thenReturn(dimension);

            Member allMember = mock(Member.class);
            when(allMember.getUniqueName()).thenReturn(hierarchyUnique + ".[All]");
            when(hierarchy.getAllMember()).thenReturn(allMember);

            Level level = mock(Level.class);
            when(level.getName()).thenReturn(column);
            when(level.getUniqueName()).thenReturn(hierarchyUnique + ".[" + column + "]");
            when(level.getHierarchy()).thenReturn(hierarchy);
            when(level.getLevelType()).thenReturn(time ? LevelType.TIME_YEARS : LevelType.REGULAR);
            when(level.isAll()).thenReturn(false);
            if (approxRowCount != null) {
                when(level.getApproxRowCount()).thenReturn(approxRowCount);
            }
            if (time) {
                when(level.getDatatype()).thenReturn(Datatype.INTEGER);
            }
            org.mockito.Mockito.doReturn(List.of(level)).when(hierarchy).getLevels();

            hierarchies.add(hierarchy);
            DaxModelBinder.BoundColumn bound = new DaxModelBinder.BoundColumn(level, level.getUniqueName());
            boundColumns.add(bound);
            binder.columns.put(key(dimensionName, column), bound);
        }
        when(dimension.getHierarchies()).thenAnswer(invocation -> hierarchies);
        binder.tables.put(dimensionName.toLowerCase(Locale.ROOT), boundColumns);
    }

    /** A dimension whose single column reports a huge approxRowCount (for the scan limit guard). */
    public void hugeDimension(String dimensionName, String column) {
        buildDimension(dimensionName, 1_000_000, false, column);
    }

    public void factTable(String tableName) {
        binder.factTables.add(tableName.toLowerCase(Locale.ROOT));
    }

    public void measure(String name) {
        Member member = mock(Member.class);
        when(member.getName()).thenReturn(name);
        when(member.getUniqueName()).thenReturn("[Measures].[" + name + "]");
        binder.measures.put(name.toLowerCase(Locale.ROOT),
                new DaxModelBinder.BoundMeasure(member, member.getUniqueName()));
    }

    /** Registers a resolvable member value for filter lookups. */
    public void member(String table, String column, String value) {
        DaxModelBinder.BoundColumn bound = binder.columns.get(key(table, column));
        Member member = mock(Member.class);
        String unique = bound.level().getHierarchy().getUniqueName() + ".[" + value + "]";
        when(member.getUniqueName()).thenReturn(unique);
        when(member.getName()).thenReturn(value);
        when(member.getCaption()).thenReturn(value);
        binder.memberValues.put(key(table, column) + "=" + value.toLowerCase(Locale.ROOT), member);
    }

    private static String key(String table, String column) {
        return table.toLowerCase(Locale.ROOT) + "[" + column.toLowerCase(Locale.ROOT) + "]";
    }

    /** Map-backed binder implementing all optional capabilities. */
    public static final class FakeBinder implements DaxModelBinder, MemberValueResolver, TableIntrospection {

        private final Map<String, List<BoundColumn>> tables = new LinkedHashMap<>();
        private final Map<String, BoundColumn> columns = new HashMap<>();
        private final Map<String, BoundMeasure> measures = new HashMap<>();
        private final Map<String, Member> memberValues = new HashMap<>();
        private final List<String> factTables = new ArrayList<>();

        @Override
        public BoundColumn bindColumn(String tableName, String columnName) {
            if (!tables.containsKey(tableName.toLowerCase(Locale.ROOT))) {
                throw DaxBindException.unknownTable(tableName);
            }
            BoundColumn column = columns.get(key(tableName, columnName));
            if (column == null) {
                throw DaxBindException.unknownColumn(tableName, columnName);
            }
            return column;
        }

        @Override
        public BoundMeasure bindMeasure(String measureName) {
            BoundMeasure measure = measures.get(measureName.toLowerCase(Locale.ROOT));
            if (measure == null) {
                throw DaxBindException.unknownMeasure(measureName);
            }
            return measure;
        }

        @Override
        public BoundTable bindTable(String tableName) {
            List<BoundColumn> boundColumns = tables.get(tableName.toLowerCase(Locale.ROOT));
            if (boundColumns == null) {
                throw DaxBindException.unknownTable(tableName);
            }
            return new BoundTable(boundColumns);
        }

        @Override
        public Optional<Member> lookupMemberByValue(BoundColumn column, String value) {
            for (Map.Entry<String, Member> entry : memberValues.entrySet()) {
                if (entry.getKey().endsWith("=" + value.toLowerCase(Locale.ROOT))
                        && entry.getValue().getUniqueName()
                                .startsWith(column.level().getHierarchy().getUniqueName())) {
                    return Optional.of(entry.getValue());
                }
            }
            return Optional.empty();
        }

        @Override
        public boolean isFactTable(String tableName) {
            return factTables.contains(tableName.toLowerCase(Locale.ROOT));
        }
    }
}
