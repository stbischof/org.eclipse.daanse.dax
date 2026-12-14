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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.eclipse.daanse.dax.engine.api.DaxColumn;
import org.eclipse.daanse.dax.engine.api.DaxQueryStatement;
import org.eclipse.daanse.dax.engine.api.DaxResult;
import org.eclipse.daanse.dax.engine.api.DaxSemanticException;
import org.eclipse.daanse.dax.engine.api.DaxTable;
import org.eclipse.daanse.dax.engine.impl.OlapDaxEngine;
import org.eclipse.daanse.dax.engine.impl.Parsers;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * DAX reads a cube as the tables Analysis Services shows of it: punt rides in the Spreewald, boarded at one harbour
 * and left at another, asked through the memory way.
 */
class TheCubeAsTablesTest {

    private static final TableDef HARBOURS = new TableDef("harbour", null, TableDef.Kind.TABLE, null);

    private static final LevelColumns HARBOUR = new LevelColumns(List.of(column("harbour_id", ValueKind.INTEGER)),
            column("harbour_name", ValueKind.STRING), null, column("jetty_m", ValueKind.INTEGER), List.of(), null);

    private static final World SPREEWALD = World.of(Olap.catalog("Spreewald").cube("Punts", c -> c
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

    private final OlapDaxEngine engine = new OlapDaxEngine(Parsers.DAX);

    @AfterEach
    void closeEngine() {
        engine.close();
    }

    @AfterAll
    static void close() {
        SPREEWALD.close();
    }

    /** The column names and the rows of the first table the statement gives. */
    private Answer ask(Connection connection, String dax) throws Exception {
        try (DaxQueryStatement statement = engine.createStatement(connection, Map.of());
                DaxResult result = statement.execute(dax)) {
            DaxTable table = result.nextTable();
            List<String> columns = table.columns().stream().map(DaxColumn::name).toList();
            List<List<Object>> rows = new ArrayList<>();
            while (table.next()) {
                List<Object> row = new ArrayList<>();
                for (int c = 0; c < columns.size(); c++) {
                    row.add(table.getObject(c));
                }
                rows.add(row);
            }
            return new Answer(columns, rows);
        }
    }

    private Answer ask(String dax) throws Exception {
        return ask(SPREEWALD.connection(), dax);
    }

    private record Answer(List<String> columns, List<List<Object>> rows) {
    }

    @Test
    void aWholeTableGivesTheKeysAndTheNamesOfItsAttributes() throws Exception {
        Answer answer = ask("EVALUATE 'Boarding' ORDER BY 'Boarding'[Harbour.Key0]");

        assertThat(answer.columns()).containsExactly("Boarding[Village]", "Boarding[Harbour.Key0]",
                "Boarding[Harbour]");
        assertThat(answer.rows()).containsExactly(List.of("Lübbenau", 11L, "Altstadt"),
                List.of("Lübbenau", 12L, "Lehde"), List.of("Burg", 21L, "Kauper"));
    }

    @Test
    void theKeyTheValueAndAPropertyOfAMemberAreColumnsOfItsTable() throws Exception {
        Answer answer = ask("""
                EVALUATE SUMMARIZECOLUMNS('Boarding'[Harbour.Key0], 'Boarding'[Harbour.Value],
                    'Boarding'[Harbour.Waterway], "Passengers", [Passengers])
                ORDER BY 'Boarding'[Harbour.Key0]
                """);

        assertThat(answer.rows()).containsExactly(List.of(11L, 40L, "Hauptspree", 340.0),
                List.of(12L, 25L, "Lehder Fließ", 95.0), List.of(21L, 18L, "Südumfluter", 60.0));
    }

    @Test
    void aRowIsFoundByItsKey() throws Exception {
        Answer answer = ask("""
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
