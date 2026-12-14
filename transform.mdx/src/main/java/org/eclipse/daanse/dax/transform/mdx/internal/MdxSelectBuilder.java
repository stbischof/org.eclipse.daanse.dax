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

import java.util.ArrayList;
import java.util.List;

import org.eclipse.daanse.dax.transform.mdx.MdxIdentifierQuoter;

/**
 * Assembles the final MDX SELECT text from the parts the rules produced:
 * WITH members, COLUMNS set, ROWS set (with NON EMPTY and member caption
 * properties), FROM cube and WHERE slicer.
 */
public class MdxSelectBuilder {

    private final List<WithMemberDef> withMembers = new ArrayList<>();
    private String columnsSet = "{}";
    private SetExpr rowsSet;
    private boolean nonEmptyRows;
    private boolean rowProperties = true;
    private final List<String> whereTupleParts = new ArrayList<>();
    private final List<SetExpr> whereSets = new ArrayList<>();
    private final String cubeName;

    public MdxSelectBuilder(String cubeName) {
        this.cubeName = cubeName;
    }

    public MdxSelectBuilder withMembers(List<WithMemberDef> defs) {
        withMembers.addAll(defs);
        return this;
    }

    public MdxSelectBuilder columns(String columnsSetText) {
        this.columnsSet = columnsSetText;
        return this;
    }

    public MdxSelectBuilder rows(SetExpr rows, boolean nonEmpty) {
        this.rowsSet = rows;
        this.nonEmptyRows = nonEmpty;
        return this;
    }

    /** A single-member slicer entry, part of the WHERE tuple. */
    public MdxSelectBuilder whereMember(String memberUniqueName) {
        whereTupleParts.add(memberUniqueName);
        return this;
    }

    /** A set-valued slicer entry (multi-value or predicate filter). */
    public MdxSelectBuilder whereSet(SetExpr set) {
        whereSets.add(set);
        return this;
    }

    public String build() {
        StringBuilder mdx = new StringBuilder();
        if (!withMembers.isEmpty()) {
            mdx.append("WITH");
            for (WithMemberDef def : withMembers) {
                mdx.append(" MEMBER ").append(def.measureUniqueName()).append(" AS\n    ")
                        .append(def.expression()).append(",\n    SOLVE_ORDER = ").append(def.solveOrder())
                        .append('\n');
            }
        }
        mdx.append("SELECT\n  ").append(columnsSet).append(" ON COLUMNS");
        if (rowsSet != null) {
            mdx.append(",\n  ");
            if (nonEmptyRows) {
                mdx.append("NON EMPTY ");
            }
            mdx.append(rowsSet.text());
            if (rowProperties) {
                mdx.append("\n  PROPERTIES MEMBER_CAPTION");
            }
            mdx.append(" ON ROWS");
        }
        mdx.append("\nFROM ").append(MdxIdentifierQuoter.quote(cubeName));
        String slicer = buildSlicer();
        if (slicer != null) {
            mdx.append("\nWHERE ").append(slicer);
        }
        return mdx.toString();
    }

    private String buildSlicer() {
        if (whereTupleParts.isEmpty() && whereSets.isEmpty()) {
            return null;
        }
        if (whereSets.isEmpty()) {
            return "( " + String.join(", ", whereTupleParts) + " )";
        }
        if (whereTupleParts.isEmpty() && whereSets.size() == 1) {
            return whereSets.get(0).text();
        }
        // mixed or multiple sets: fold everything into one crossjoined set
        List<SetExpr> sets = new ArrayList<>();
        for (String member : whereTupleParts) {
            sets.add(SetExpr.explicit(List.of(member)));
        }
        sets.addAll(whereSets);
        return SetExpr.crossjoin(sets).text();
    }
}
