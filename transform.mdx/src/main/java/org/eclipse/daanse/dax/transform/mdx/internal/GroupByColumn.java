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

import org.eclipse.daanse.dax.transform.api.DaxModelBinder.BoundColumn;

/**
 * One groupBy column of the row axis. The base set starts as the level's
 * member set and may be replaced by a restriction when a filter targets a
 * grouped column (R-03). Mutable on purpose.
 */
public class GroupByColumn {

    private final String daxTableName;
    private final String daxColumnName;
    private final BoundColumn column;
    private SetExpr set;
    private boolean rollup;
    private String subtotalFlagDaxName;

    public GroupByColumn(String daxTableName, String daxColumnName, BoundColumn column) {
        this.daxTableName = daxTableName;
        this.daxColumnName = daxColumnName;
        this.column = column;
        this.set = SetExpr.members(column.mdxUniqueName());
    }

    public String daxName() {
        return daxTableName + "[" + daxColumnName + "]";
    }

    public String daxTableName() {
        return daxTableName;
    }

    public String daxColumnName() {
        return daxColumnName;
    }

    public BoundColumn column() {
        return column;
    }

    public SetExpr set() {
        return set;
    }

    public void restrictSet(SetExpr restricted) {
        this.set = restricted;
    }

    public boolean isRollup() {
        return rollup;
    }

    public String subtotalFlagDaxName() {
        return subtotalFlagDaxName;
    }

    public void markRollup(String flagDaxName) {
        this.rollup = true;
        this.subtotalFlagDaxName = flagDaxName;
    }
}
