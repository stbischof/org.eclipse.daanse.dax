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

import java.util.Arrays;
import java.util.List;

import org.eclipse.daanse.olap.metadata.Olap;
import org.eclipse.daanse.olap.provider.api.spi.MemberSpec;
import org.eclipse.daanse.olap.testkit.world.World;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

/**
 * The inner table of {@code GENERATE} is not filtered by the outer row: each outer row has all its rows, and only its
 * measures see the outer row, BLANK where an inner row lies under another. The narrow gauge railways of the Harz.
 */
class GenerateKeepsTheInnerRowsOfEveryOuterRowTest {

    private static final String BROCKEN = "Brockenbahn";
    private static final String SELKETAL = "Selketalbahn";

    private static final World HARZ = World.of(Olap.catalog("Harz Railways").cube("Boardings", c -> c
            .dimension("Station", d -> d.hierarchy(h -> h.allMember("All Stations").level("Line").level("Station")))
            .measure("Passengers")).build(), store -> {
                store.members("Station").addPath(MemberSpec.of(SELKETAL), MemberSpec.of("Alexisbad"));
                board(store, BROCKEN, "Brocken", 900);
                board(store, BROCKEN, "Schierke", 400);
                board(store, SELKETAL, "Gernrode", 150);
            });

    private static void board(org.eclipse.daanse.olap.provider.memory.MemoryStore store, String line, String station,
            int passengers) {
        store.fact("Boardings").at("Station", line, station).value("Passengers", passengers).add();
    }

    /** Two hierarchies of one dimension, whose cross join the cube narrows to the pairs a row holds. */
    private static final World ELBE = TheRowsOfADimensionTableTest.elbe();

    private final Dax dax = new Dax();

    @AfterAll
    static void close() {
        HARZ.close();
        ELBE.close();
    }

    private List<List<Object>> rows(String generate) throws Exception {
        return dax.ask(HARZ.connection(), "EVALUATE " + generate + " ORDER BY 'Station'[Line], 'Station'[Station]")
                .rows().stream().map(row -> row.stream().map(v -> v instanceof Number n ? (Object) n.longValue() : v)
                        .toList())
                .toList();
    }

    @Test
    void eachOuterRowHasAllInnerRows() throws Exception {
        assertThat(rows("GENERATE(VALUES('Station'[Line]), VALUES('Station'[Station]))")).hasSize(8);
    }

    @Test
    void theMeasuresOfTheRowsUnderAnotherOuterRowAreBlank() throws Exception {
        assertThat(rows("GENERATE(VALUES('Station'[Line]), ADDCOLUMNS(VALUES('Station'[Station]), \"P\", "
                + "[Passengers]))")).containsExactly(Arrays.asList(BROCKEN, "Alexisbad", null),
                        Arrays.asList(BROCKEN, "Brocken", 900L), Arrays.asList(BROCKEN, "Gernrode", null),
                        Arrays.asList(BROCKEN, "Schierke", 400L), Arrays.asList(SELKETAL, "Alexisbad", null),
                        Arrays.asList(SELKETAL, "Brocken", null), Arrays.asList(SELKETAL, "Gernrode", 150L),
                        Arrays.asList(SELKETAL, "Schierke", null));
    }

    @Test
    void theRowsOfAnotherHierarchyOfTheDimensionAreKeptToo() throws Exception {
        assertThat(dax.ask(ELBE.connection(), """
                EVALUATE GENERATE(VALUES('Ferry'[State]), ADDCOLUMNS(VALUES('Ferry'[Operator]), "T", [Trips]))
                ORDER BY 'Ferry'[State], 'Ferry'[Operator]
                """).rows().stream().map(row -> row.stream().map(v -> v instanceof Number n ? (Object) n.longValue() : v)
                .toList()).toList()).containsExactly(Arrays.asList("Sachsen", "Elbfähren Ost", 95L),
                        Arrays.asList("Sachsen", "Elbfähren West", null),
                        Arrays.asList("Sachsen-Anhalt", "Elbfähren Ost", null),
                        Arrays.asList("Sachsen-Anhalt", "Elbfähren West", 35L));
    }

    @Test
    void theirBlankRowsTieInTopN() throws Exception {
        assertThat(rows("GENERATE(VALUES('Station'[Line]), TOPN(1, VALUES('Station'[Station]), [Passengers]))"))
                .containsExactly(List.of(BROCKEN, "Brocken"), List.of(SELKETAL, "Gernrode"));
        assertThat(rows("GENERATE(VALUES('Station'[Line]), TOPN(1, VALUES('Station'[Station]), [Passengers], ASC))"))
                .containsExactly(List.of(BROCKEN, "Alexisbad"), List.of(BROCKEN, "Gernrode"),
                        List.of(SELKETAL, "Alexisbad"), List.of(SELKETAL, "Brocken"), List.of(SELKETAL, "Schierke"));
    }
}
