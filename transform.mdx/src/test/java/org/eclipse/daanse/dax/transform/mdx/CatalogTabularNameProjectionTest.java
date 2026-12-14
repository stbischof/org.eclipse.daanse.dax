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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.eclipse.daanse.olap.api.element.Dimension;
import org.eclipse.daanse.olap.api.element.Hierarchy;
import org.eclipse.daanse.olap.api.element.Level;
import org.junit.jupiter.api.Test;

class CatalogTabularNameProjectionTest {

    private final CatalogTabularNameProjection projection = new CatalogTabularNameProjection();

    @Test
    void leadHierarchyLevelsKeepPlainNames() {
        Dimension dimension = mock(Dimension.class);
        Hierarchy lead = mock(Hierarchy.class);
        Hierarchy other = mock(Hierarchy.class);
        when(other.getName()).thenReturn("Geo");
        org.mockito.Mockito.doReturn(List.of(lead, other)).when(dimension).getHierarchies();

        Level inLead = mock(Level.class);
        when(inLead.getName()).thenReturn("Territory");
        when(inLead.getHierarchy()).thenReturn(lead);
        when(lead.getDimension()).thenReturn(dimension);

        Level inOther = mock(Level.class);
        when(inOther.getName()).thenReturn("Territory");
        when(inOther.getHierarchy()).thenReturn(other);
        when(other.getDimension()).thenReturn(dimension);

        assertThat(projection.columnNameOf(inLead)).isEqualTo("Territory");
        assertThat(projection.columnNameOf(inOther)).isEqualTo("Geo.Territory");
    }

    @Test
    void matchingIsCaseInsensitive() {
        assertThat(projection.matches("Territory", "tERRITORY")).isTrue();
        assertThat(projection.matches("Territory", "Region")).isFalse();
        assertThat(projection.matches(null, "x")).isFalse();
    }
}
