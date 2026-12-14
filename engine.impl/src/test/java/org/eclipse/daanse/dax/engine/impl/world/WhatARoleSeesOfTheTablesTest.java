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
 *   SmartCity Jena - initial
 */
package org.eclipse.daanse.dax.engine.impl.world;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.eclipse.daanse.dax.engine.api.DaxExecutionException;
import org.eclipse.daanse.dax.engine.api.DaxSemanticException;
import org.eclipse.daanse.olap.metadata.Olap;
import org.eclipse.daanse.olap.metadata.model.Access;
import org.eclipse.daanse.olap.metadata.model.CatalogRight;
import org.eclipse.daanse.olap.testkit.world.World;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

/**
 * A role sees the tables as far as it may see the cube: a measure it may not see is none, and a role that reads the
 * definition only sees the tables but none of their rows. Cheese of the dairies in the Oberlausitz.
 */
class WhatARoleSeesOfTheTablesTest {

    private static final World DAIRIES = World.of(Olap.catalog("Dairies").cube("Cheese", c -> c
            .dimension("Dairy", d -> d.hierarchy(h -> h.level("Town").level("Dairy")))
            .measure("Wheels").measure("Price"))
            .role("Shop", r -> r.catalog(Access.Catalog.CUSTOM).cube("Cheese", Access.Cube.ALL, g -> g
                    .hierarchy("[Measures]", Access.Hierarchy.CUSTOM,
                            h -> h.member("[Measures].[Wheels]", Access.Member.ALL))))
            .role("Planner", r -> r.may(CatalogRight.READ_DEFINITION))
            .build(), store -> store
                    .fact("Cheese").at("Dairy", "Bautzen", "Spreehof").value("Wheels", 40).value("Price", 9).add()
                    .fact("Cheese").at("Dairy", "Löbau", "Kottmar").value("Wheels", 25).value("Price", 11).add());

    private final Dax dax = new Dax();

    @AfterAll
    static void close() {
        DAIRIES.close();
    }

    @Test
    void aMeasureTheRoleMayNotSeeIsNone() throws Exception {
        assertThat(dax.ask(DAIRIES.connection("Shop"), "EVALUATE ROW(\"wheels\", [Wheels])").rows())
                .containsExactly(List.of(65.0));
        assertThatThrownBy(() -> dax.ask(DAIRIES.connection("Shop"), "EVALUATE ROW(\"price\", [Price])"))
                .as("unknown to the binder, not refused by the cube").isInstanceOf(DaxSemanticException.class)
                .hasMessageContaining("Price");
    }

    @Test
    void aRoleThatReadsTheDefinitionOnlyKnowsTheTablesButGetsNoRows() throws Exception {
        assertThatThrownBy(() -> dax.ask(DAIRIES.connection("Planner"), "EVALUATE 'Dairy'"))
                .isInstanceOf(DaxExecutionException.class).hasMessageContaining("definition")
                .hasMessageNotContaining("not found");
        assertThatThrownBy(() -> dax.ask(DAIRIES.connection("Planner"), "EVALUATE 'Creamery'"))
                .as("a table it does not know").hasMessageContaining("Creamery");
    }
}
