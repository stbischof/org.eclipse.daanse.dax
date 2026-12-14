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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.eclipse.daanse.dax.transform.api.DaxBindException;
import org.eclipse.daanse.dax.transform.api.DaxModelBinder;
import org.eclipse.daanse.olap.api.catalog.CatalogReader;
import org.eclipse.daanse.olap.api.element.Cube;
import org.eclipse.daanse.olap.api.element.Dimension;
import org.eclipse.daanse.olap.api.element.Hierarchy;
import org.eclipse.daanse.olap.api.element.Level;
import org.eclipse.daanse.olap.api.element.Member;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Binder tests against a mocked role-filtered {@link CatalogReader}: name
 * resolution is case-insensitive, ambiguity reports candidates, and objects
 * the reader does not surface are unknown - never forbidden.
 */
class CatalogReaderDaxModelBinderTest {

    private CatalogReader reader;
    private Cube cube;
    private CatalogReaderDaxModelBinder binder;

    private Dimension markets;
    private Hierarchy territory;
    private Level territoryLevel;
    private Level territoryLevel2;

    @BeforeEach
    void setUp() {
        reader = mock(CatalogReader.class);
        cube = mock(Cube.class);

        markets = mock(Dimension.class);
        when(markets.getName()).thenReturn("Markets");
        when(markets.isMeasures()).thenReturn(false);

        territory = mock(Hierarchy.class);
        when(territory.getName()).thenReturn("Territory");
        when(territory.getUniqueName()).thenReturn("[Markets].[Territory]");
        when(territory.getDimension()).thenReturn(markets);

        Level all = mock(Level.class);
        when(all.isAll()).thenReturn(true);

        territoryLevel = mock(Level.class);
        when(territoryLevel.getName()).thenReturn("Territory");
        when(territoryLevel.getUniqueName()).thenReturn("[Markets].[Territory].[Territory]");
        when(territoryLevel.getHierarchy()).thenReturn(territory);
        when(territoryLevel.isAll()).thenReturn(false);

        org.mockito.Mockito.doReturn(List.of(territory)).when(markets).getHierarchies();
        when(reader.getCubeDimensions(cube)).thenReturn(List.of(markets));
        when(reader.getDimensionHierarchies(markets)).thenReturn(List.of(territory));
        when(reader.getHierarchyLevels(territory)).thenReturn(List.of(all, territoryLevel));

        binder = new CatalogReaderDaxModelBinder(reader, cube, new CatalogTabularNameProjection());
    }

    @Test
    void bindsColumnCaseInsensitively() {
        DaxModelBinder.BoundColumn bound = binder.bindColumn("markets", "TERRITORY");
        assertThat(bound.mdxUniqueName()).isEqualTo("[Markets].[Territory].[Territory]");
        assertThat(bound.level()).isSameAs(territoryLevel);
    }

    @Test
    void unknownTableFaults() {
        assertThatThrownBy(() -> binder.bindColumn("Produkt", "Territory"))
                .isInstanceOfSatisfying(DaxBindException.class,
                        e -> assertThat(e.code()).isEqualTo("DAX-BIND-TABLE"));
    }

    @Test
    void unknownColumnFaults() {
        assertThatThrownBy(() -> binder.bindColumn("Markets", "Region"))
                .isInstanceOfSatisfying(DaxBindException.class,
                        e -> assertThat(e.code()).isEqualTo("DAX-BIND-COLUMN"));
    }

    @Test
    void invisibleDimensionIsUnknownNeverForbidden() {
        // role filtering: the reader simply does not list the dimension
        when(reader.getCubeDimensions(cube)).thenReturn(List.of());
        assertThatThrownBy(() -> binder.bindColumn("Markets", "Territory"))
                .isInstanceOfSatisfying(DaxBindException.class, e -> {
                    assertThat(e.code()).isEqualTo("DAX-BIND-TABLE");
                    assertThat(e.getMessage()).doesNotContainIgnoringCase("forbidden")
                            .doesNotContainIgnoringCase("access");
                });
    }

    @Test
    void ambiguousColumnReportsCandidates() {
        Hierarchy second = mock(Hierarchy.class);
        when(second.getName()).thenReturn("Geo");
        when(second.getUniqueName()).thenReturn("[Markets].[Geo]");
        when(second.getDimension()).thenReturn(markets);
        territoryLevel2 = mock(Level.class);
        when(territoryLevel2.getName()).thenReturn("Territory");
        when(territoryLevel2.getUniqueName()).thenReturn("[Markets].[Geo].[Territory]");
        when(territoryLevel2.getHierarchy()).thenReturn(second);
        when(territoryLevel2.isAll()).thenReturn(false);
        when(reader.getDimensionHierarchies(markets)).thenReturn(List.of(territory, second));
        when(reader.getHierarchyLevels(second)).thenReturn(List.of(territoryLevel2));

        assertThatThrownBy(() -> binder.bindColumn("Markets", "Territory"))
                .isInstanceOfSatisfying(DaxBindException.class, e -> {
                    assertThat(e.code()).isEqualTo("DAX-BIND-AMBIGUOUS");
                    assertThat(e.getMessage()).contains("[Markets].[Territory].[Territory]")
                            .contains("[Markets].[Geo].[Territory]");
                });
    }

    @Test
    void bindTableListsColumnsInHierarchyOrder() {
        DaxModelBinder.BoundTable table = binder.bindTable("Markets");
        assertThat(table.columns()).hasSize(1);
        assertThat(table.columns().get(0).mdxUniqueName()).isEqualTo("[Markets].[Territory].[Territory]");
    }

    @Test
    void bindMeasureSearchesTheMeasuresDimension() {
        Dimension measures = mock(Dimension.class);
        when(measures.isMeasures()).thenReturn(true);
        Hierarchy measuresHierarchy = mock(Hierarchy.class);
        Level measuresLevel = mock(Level.class);
        Member sales = mock(Member.class);
        when(sales.getName()).thenReturn("Sales");
        when(sales.getUniqueName()).thenReturn("[Measures].[Sales]");
        when(reader.getCubeDimensions(cube)).thenReturn(List.of(markets, measures));
        when(reader.getDimensionHierarchies(measures)).thenReturn(List.of(measuresHierarchy));
        when(reader.getHierarchyLevels(measuresHierarchy)).thenReturn(List.of(measuresLevel));
        when(reader.getLevelMembers(measuresLevel, true)).thenReturn(List.of(sales));

        assertThat(binder.bindMeasure("sales").mdxUniqueName()).isEqualTo("[Measures].[Sales]");
        assertThatThrownBy(() -> binder.bindMeasure("Salse"))
                .isInstanceOfSatisfying(DaxBindException.class,
                        e -> assertThat(e.code()).isEqualTo("DAX-BIND-MEASURE"));
    }

    @Test
    void lookupMemberByValueMatchesNameOrCaption() {
        Member emea = mock(Member.class);
        when(emea.getName()).thenReturn("EMEA");
        when(emea.getCaption()).thenReturn("Europe, Middle East and Africa");
        when(reader.getLevelMembers(territoryLevel, false)).thenReturn(List.of(emea));

        DaxModelBinder.BoundColumn column = binder.bindColumn("Markets", "Territory");
        assertThat(binder.lookupMemberByValue(column, "emea")).contains(emea);
        assertThat(binder.lookupMemberByValue(column, "Europe, Middle East and Africa")).contains(emea);
        assertThat(binder.lookupMemberByValue(column, "Atlantis")).isEmpty();
    }
}
