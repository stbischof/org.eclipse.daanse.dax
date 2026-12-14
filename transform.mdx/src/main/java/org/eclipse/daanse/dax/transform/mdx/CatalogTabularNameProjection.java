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

import java.util.List;

import org.eclipse.daanse.dax.transform.api.TabularNameProjection;
import org.eclipse.daanse.olap.api.element.Dimension;
import org.eclipse.daanse.olap.api.element.Hierarchy;
import org.eclipse.daanse.olap.api.element.Level;
import org.eclipse.daanse.olap.api.element.Member;

/**
 * Default projection of the multidimensional catalog onto tabular names:
 * dimension name as table name, level name as column name, measure name as
 * measure name.
 * <p>
 * Collision policy for dimensions with several hierarchies: levels of the
 * lead hierarchy (the dimension's first) keep their plain name; levels of
 * other hierarchies are prefixed with the hierarchy name
 * ({@code Hierarchy.Level}). All levels ({@code isAll()}) are not projected
 * as columns. Matching is case-insensitive.
 * </p>
 */
public class CatalogTabularNameProjection implements TabularNameProjection {

    @Override
    public String tableNameOf(Dimension dimension) {
        return dimension.getName();
    }

    @Override
    public String columnNameOf(Level level) {
        Hierarchy hierarchy = level.getHierarchy();
        Dimension dimension = hierarchy.getDimension();
        List<? extends Hierarchy> hierarchies = dimension.getHierarchies();
        if (hierarchies.size() > 1 && hierarchies.get(0) != hierarchy) {
            return hierarchy.getName() + "." + level.getName();
        }
        return level.getName();
    }

    @Override
    public String measureNameOf(Member measure) {
        return measure.getName();
    }

    @Override
    public boolean matches(String projectedName, String daxName) {
        return projectedName != null && projectedName.equalsIgnoreCase(daxName);
    }
}
