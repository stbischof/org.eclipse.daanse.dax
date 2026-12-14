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

import java.util.List;

import org.eclipse.daanse.olap.testkit.world.World;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

/**
 * The rows of a dimension's table are its key attribute's members, each with the members it stands with in the other
 * hierarchies, whether or not the context narrows a cross join by auto-exists: the Elbe ferries with the switch off.
 */
class TheRowsDoNotHangOnAutoExistsTest {

    private static final World ELBE = TheRowsOfADimensionTableTest.elbe();

    static {
        ELBE.context().putConfigValue("autoExists", false);
    }

    private final Dax dax = new Dax();

    @AfterAll
    static void close() {
        ELBE.close();
    }

    @Test
    void aWholeTableHasARowForEachMemberOfItsKeyAttribute() throws Exception {
        Dax.Answer answer = dax.ask(ELBE.connection(), "EVALUATE 'Ferry' ORDER BY 'Ferry'[Ferry.Key0]");

        assertThat(answer.rows()).containsExactly(List.of("Sachsen", 179L, 1L, "Pillnitz", 12L, "Elbfähren Ost"),
                List.of("Sachsen", 179L, 2L, "Johannstadt", 0L, "Elbfähren Ost"),
                List.of("Sachsen-Anhalt", 302L, 3L, "Coswig", 8L, "Elbfähren West"),
                List.of("Sachsen-Anhalt", 302L, 4L, "Aken", 10L, "Elbfähren West"));
    }

    @Test
    void theColumnsOfTwoHierarchiesArePairedAsTheRowsPairThem() throws Exception {
        assertThat(dax.ask(ELBE.connection(), """
                EVALUATE SUMMARIZE('Ferry', 'Ferry'[State], 'Ferry'[Operator]) ORDER BY 'Ferry'[State]
                """).rows()).containsExactly(List.of("Sachsen", "Elbfähren Ost"),
                List.of("Sachsen-Anhalt", "Elbfähren West"));
        assertThat(dax.ask(ELBE.connection(), """
                EVALUATE SUMMARIZECOLUMNS('Ferry'[State], 'Ferry'[Operator], "ferries", COUNTROWS('Ferry'))
                ORDER BY 'Ferry'[State]
                """).rows()).containsExactly(List.of("Sachsen", "Elbfähren Ost", 2L),
                List.of("Sachsen-Anhalt", "Elbfähren West", 2L));
    }

    @Test
    void theColumnAggregatesAreThoseWithTheSwitchOn() throws Exception {
        assertThat(dax.ask(ELBE.connection(), """
                EVALUATE ROW("rows", COUNTROWS('Ferry'), "states", COUNTA('Ferry'[State]),
                    "keys", COUNT('Ferry'[Ferry.Key0]), "distinct states", DISTINCTCOUNT('Ferry'[State]),
                    "distinct operators", DISTINCTCOUNT('Ferry'[Operator]))
                """).rows()).containsExactly(List.of(4L, 4L, 4L, 2L, 2L));
    }
}
