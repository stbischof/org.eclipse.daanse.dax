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
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.eclipse.daanse.dax.engine.api.DaxSemanticException;
import org.eclipse.daanse.olap.api.connection.Connection;
import org.eclipse.daanse.olap.metadata.Olap;
import org.eclipse.daanse.olap.metadata.builder.DimensionBuilder;
import org.eclipse.daanse.olap.metadata.model.Access;
import org.eclipse.daanse.olap.metadata.model.ValueKind;
import org.eclipse.daanse.olap.metadata.relational.LevelColumns;
import org.eclipse.daanse.olap.metadata.relational.PhysicalColumnDef;
import org.eclipse.daanse.olap.metadata.relational.RelationalSource;
import org.eclipse.daanse.olap.metadata.relational.TableDef;
import org.eclipse.daanse.olap.provider.api.spi.MemberSpec;
import org.eclipse.daanse.olap.testkit.world.World;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

/**
 * DAX reads a cube as the tables Analysis Services shows of it: punt rides in the Spreewald, boarded at one harbour
 * and left at another, asked through the memory way.
 */
class TheCubeAsTablesTest {

    private static final TableDef HARBOURS = new TableDef("harbour", null, TableDef.Kind.TABLE, null);

    private static final LevelColumns HARBOUR = new LevelColumns(List.of(column("harbour_id", ValueKind.INTEGER)),
            column("harbour_name", ValueKind.STRING), null, column("jetty_m", ValueKind.INTEGER), List.of(), null);

    private static final World SPREEWALD = spreewald();

    /** A new world of the punt rides, for the tests that ask it otherwise. */
    static World spreewald() {
        return World.of(Olap.catalog("Spreewald").cube("Punts", c -> c
            .dimension("Boarding", harbours()).dimension("Landing", harbours())
            .dimension("Time", d -> d.hierarchy(h -> h.allMember("All Times").level("Year").level("Month")))
            .measureGroup("Rides", g -> g.dimension("Boarding").dimension("Landing").dimension("Time").factSet("rides"))
            .measure("Rides", "Passengers", m -> { })
            .measureGroup("Upkeep", g -> g.dimension("Boarding", "Village").dimension("Time").factSet("upkeep"))
            .measure("Upkeep", "Hours", m -> { }))
            .role("Guide", r -> r.catalog(Access.Catalog.CUSTOM).cube("Punts", Access.Cube.ALL,
                    g -> g.property("[Boarding].[Boarding].[Harbour]", "Punts", Access.Property.NONE)))
            .build(), store -> {
                for (String use : List.of("Boarding", "Landing")) {
                    store.members(use).addPath(MemberSpec.of("Lübbenau"), MemberSpec.of(11, "Altstadt")
                            .properties(Map.of("Waterway", "Hauptspree", "Punts", 30)).value(40));
                    store.members(use).addPath(MemberSpec.of("Lübbenau"), MemberSpec.of(12, "Lehde")
                            .properties(Map.of("Waterway", "Lehder Fließ", "Punts", 12)).value(25));
                    store.members(use).addPath(MemberSpec.of("Burg"), MemberSpec.of(21, "Kauper")
                            .properties(Map.of("Waterway", "Südumfluter", "Punts", 8)).value(18));
                }
                store.fact("rides").at("Boarding", "Lübbenau", 11).at("Landing", "Lübbenau", 12)
                        .at("Time", "2026", "Jul").value("Passengers", 340).add();
                store.fact("rides").at("Boarding", "Lübbenau", 12).at("Landing", "Lübbenau", 11)
                        .at("Time", "2026", "Jul").value("Passengers", 95).add();
                store.fact("rides").at("Boarding", "Burg", 21).at("Landing", "Burg", 21)
                        .at("Time", "2026", "Aug").value("Passengers", 60).add();
                store.fact("upkeep").at("Boarding", "Burg").at("Time", "2026", "Aug").value("Hours", 6).add();
            });
    }

    private static Consumer<DimensionBuilder> harbours() {
        return d -> d.hierarchy(h -> h.allMember("All Harbours").rows(RelationalSource.Table.of(HARBOURS),
                column("harbour_id", ValueKind.INTEGER))
                .level("Village", l -> l.columns(LevelColumns.of(column("village", ValueKind.STRING))))
                .level("Harbour", l -> l.uniqueMembers().columns(HARBOUR).property("Waterway", ValueKind.STRING)
                        .property("Punts", ValueKind.INTEGER)));
    }

    private static PhysicalColumnDef column(String name, ValueKind type) {
        return new PhysicalColumnDef(name, HARBOURS, type, null, null, true);
    }

    private final Dax dax = new Dax();

    @AfterAll
    static void close() {
        SPREEWALD.close();
    }

    private Dax.Answer ask(Connection connection, String dax) throws Exception {
        return this.dax.ask(connection, dax);
    }

    private Dax.Answer ask(String dax) throws Exception {
        return ask(SPREEWALD.connection(), dax);
    }

    @Test
    void aWholeTableGivesEveryColumnOfItsAttributes() throws Exception {
        Dax.Answer answer = ask("EVALUATE 'Boarding' ORDER BY 'Boarding'[Harbour.Key0]");

        assertThat(answer.columns()).containsExactly("Boarding[Village]", "Boarding[Harbour.Key0]",
                "Boarding[Harbour]", "Boarding[Harbour.Value]", "Boarding[Harbour.Waterway]", "Boarding[Harbour.Punts]");
        assertThat(answer.rows()).containsExactly(List.of("Lübbenau", 11L, "Altstadt", 40L, "Hauptspree", 30L),
                List.of("Lübbenau", 12L, "Lehde", 25L, "Lehder Fließ", 12L),
                List.of("Burg", 21L, "Kauper", 18L, "Südumfluter", 8L));
    }

    @Test
    void theKeyTheValueAndAPropertyOfAMemberAreColumnsOfItsTable() throws Exception {
        Dax.Answer answer = ask("""
                EVALUATE SUMMARIZECOLUMNS('Boarding'[Harbour.Key0], 'Boarding'[Harbour.Value],
                    'Boarding'[Harbour.Waterway], "Passengers", [Passengers])
                ORDER BY 'Boarding'[Harbour.Key0]
                """);

        assertThat(answer.rows()).containsExactly(List.of(11L, 40L, "Hauptspree", 340.0),
                List.of(12L, 25L, "Lehder Fließ", 95.0), List.of(21L, 18L, "Südumfluter", 60.0));
    }

    @Test
    void aRowIsFoundByItsKey() throws Exception {
        Dax.Answer answer = ask("""
                EVALUATE FILTER(SUMMARIZECOLUMNS('Landing'[Harbour.Key0], 'Landing'[Harbour], "Passengers",
                    [Passengers]), 'Landing'[Harbour.Key0] = 11)
                """);

        assertThat(answer.rows()).containsExactly(List.of(11L, "Altstadt", 95.0));
    }

    @Test
    void theNamesOfDimensionHierarchyAndLevelNameNoColumn() {
        assertThatExceptionOfType(DaxSemanticException.class)
                .isThrownBy(() -> ask("EVALUATE VALUES('Boarding'[Boarding.Boarding.Harbour])"))
                .withMessageContaining("does not exist");
    }

    @Test
    void theTableOfAMeasureGroupHoldsMeasuresAndNoColumns() throws Exception {
        assertThatExceptionOfType(DaxSemanticException.class).isThrownBy(() -> ask("EVALUATE 'Rides'"))
                .withMessage("An Evaluate statement cannot return a table without columns.");
        assertThat(ask("EVALUATE ROW(\"Hours\", [Hours], \"Passengers\", 'Rides'[Passengers])").rows())
                .containsExactly(List.of(6.0, 495.0));
    }

    @Test
    void aPropertyTheRoleMayNotSeeIsNoColumn() throws Exception {
        assertThat(ask("EVALUATE VALUES('Boarding'[Harbour.Punts])").rows()).hasSize(3);
        assertThat(ask(SPREEWALD.connection("Guide"), "EVALUATE VALUES('Landing'[Harbour.Punts])").rows())
                .hasSize(3);
        assertThatExceptionOfType(DaxSemanticException.class)
                .isThrownBy(() -> ask(SPREEWALD.connection("Guide"), "EVALUATE VALUES('Boarding'[Harbour.Punts])"))
                .withMessageContaining("does not exist");
    }
}
