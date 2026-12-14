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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.eclipse.daanse.olap.metadata.Olap;
import org.eclipse.daanse.olap.metadata.model.ValueKind;
import org.eclipse.daanse.olap.metadata.relational.LevelColumns;
import org.eclipse.daanse.olap.metadata.relational.PhysicalColumnDef;
import org.eclipse.daanse.olap.metadata.relational.RelationalSource;
import org.eclipse.daanse.olap.metadata.relational.TableDef;
import org.eclipse.daanse.olap.provider.api.spi.MemberKeys;
import org.eclipse.daanse.olap.provider.api.spi.MemberSpec;
import org.eclipse.daanse.olap.testkit.world.World;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

/**
 * The unknown member of a dimension and the calculated members of an attribute are rows of its table, with a blank
 * key and their name, told apart by their unique name: bicycles rented at the stations along the Neiße, asked through
 * the memory way.
 */
class TheUnknownAndTheCalculatedMembersAreRowsTest {

    private static final TableDef STATIONS = new TableDef("station", null, TableDef.Kind.TABLE, null);

    private static final World NEISSE = World.of(Olap.catalog("Neisse").cube("Bicycles", c -> c
            .dimension("Station", d -> d.unknownMember("Unknown station", true)
                    .hierarchy(h -> h.allMember("All Stations").rows(RelationalSource.Table.of(STATIONS),
                            column("station_id", ValueKind.INTEGER))
                            .level("Town", l -> l.columns(LevelColumns.of(column("town", ValueKind.STRING))))
                            .level("Station", l -> l.uniqueMembers().columns(new LevelColumns(
                                    List.of(column("station_id", ValueKind.INTEGER)),
                                    column("station_name", ValueKind.STRING), null, null, List.of(), null)))))
            .measure("Rentals")
            .calculatedMember("Görlitz together",
                    "Aggregate({[Station].[Station].[Görlitz].[Bahnhof], [Station].[Station].[Görlitz].[Altstadtbrücke]})",
                    m -> m.hierarchy("[Station].[Station]").parent("[Station].[Station].[Görlitz]")))
            .build(), store -> {
                store.members("Station").addPath(MemberSpec.of("Görlitz"), MemberSpec.of(1, "Bahnhof"));
                store.members("Station").addPath(MemberSpec.of("Görlitz"), MemberSpec.of(2, "Altstadtbrücke"));
                store.members("Station").addPath(MemberSpec.of("Zittau"), MemberSpec.of(3, "Markt"));
                store.fact("Bicycles").at("Station", "Görlitz", 1).value("Rentals", 12).add();
                store.fact("Bicycles").at("Station", "Zittau", 3).value("Rentals", 5).add();
                store.fact("Bicycles").at("Station", MemberKeys.UNKNOWN, MemberKeys.UNKNOWN).value("Rentals", 2).add();
            });

    private static PhysicalColumnDef column(String name, ValueKind type) {
        return new PhysicalColumnDef(name, STATIONS, type, null, null, true);
    }

    private final Dax dax = new Dax();

    @AfterAll
    static void close() {
        NEISSE.close();
    }

    @Test
    void theUnknownMemberAndACalculatedMemberAreRowsWithABlankKeyAndTheirName() throws Exception {
        Dax.Answer answer = dax.ask(NEISSE.connection(), "EVALUATE 'Station'");

        assertThat(answer.columns()).containsExactly("Station[Town]", "Station[Station.Key0]", "Station[Station]",
                "Station[Station.UniqueName]");
        List<List<Object>> withoutUniqueNames = new ArrayList<>();
        for (List<Object> row : answer.rows()) {
            assertThat(row.get(3)).as("the unique name tells the rows apart").isNotNull();
            withoutUniqueNames.add(row.subList(0, 3));
        }
        assertThat(answer.rows()).extracting(row -> row.get(3)).doesNotHaveDuplicates();
        assertThat(withoutUniqueNames).containsExactlyInAnyOrder(List.of("Görlitz", 1L, "Bahnhof"),
                List.of("Görlitz", 2L, "Altstadtbrücke"), Arrays.asList("Görlitz", null, "Görlitz together"),
                List.of("Zittau", 3L, "Markt"), Arrays.asList("Unknown station", null, "Unknown station"));
    }

    @Test
    void aBlankKeyIsNotCountedButItsRowIs() throws Exception {
        Dax.Answer answer = dax.ask(NEISSE.connection(), """
                EVALUATE ROW("rows", COUNTROWS('Station'), "keys", COUNT('Station'[Station.Key0]),
                    "names", COUNTA('Station'[Station]), "towns", DISTINCTCOUNT('Station'[Town]))
                """);

        assertThat(answer.rows()).containsExactly(List.of(5L, 3L, 5L, 3L));
    }

    @Test
    void theRentalsOfTheUnknownStationAndOfTheStationsTogetherAreRows() throws Exception {
        Dax.Answer answer = dax.ask(NEISSE.connection(), """
                EVALUATE SUMMARIZECOLUMNS('Station'[Station], "Rentals", [Rentals])
                ORDER BY 'Station'[Station]
                """);

        assertThat(answer.rows()).containsExactly(List.of("Bahnhof", 12.0), List.of("Görlitz together", 12.0),
                List.of("Markt", 5.0), List.of("Unknown station", 2.0));
    }
}
