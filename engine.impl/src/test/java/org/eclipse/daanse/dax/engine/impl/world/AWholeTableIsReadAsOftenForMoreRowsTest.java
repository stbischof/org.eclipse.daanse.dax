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

import org.eclipse.daanse.olap.metadata.Olap;
import org.eclipse.daanse.olap.metadata.model.ValueKind;
import org.eclipse.daanse.olap.metadata.relational.LevelColumns;
import org.eclipse.daanse.olap.metadata.relational.PhysicalColumnDef;
import org.eclipse.daanse.olap.metadata.relational.RelationalSource;
import org.eclipse.daanse.olap.metadata.relational.TableDef;
import org.eclipse.daanse.olap.provider.api.spi.MemberSpec;
import org.eclipse.daanse.olap.testkit.world.MemberTrace;
import org.eclipse.daanse.olap.testkit.world.World;
import org.junit.jupiter.api.Test;

/**
 * A whole dimension table, as a client reads it before it shows anything, is one MDX statement that reads the rows of
 * the dimension as often for sixteen hundred rows as for four hundred: the parking lots at the trailheads of the Harz,
 * each in one of five towns, every fourth one gravel, the others paved.
 */
class AWholeTableIsReadAsOftenForMoreRowsTest {

    private static final String[] TOWNS = { "Wernigerode", "Thale", "Braunlage", "Ilsenburg", "Bad Harzburg" };

    private static final TableDef LOTS = new TableDef("lot", null, TableDef.Kind.TABLE, null);

    private static PhysicalColumnDef column(String name, ValueKind type) {
        return new PhysicalColumnDef(name, LOTS, type, null, null, true);
    }

    private static World harz(int count) {
        LevelColumns lot = new LevelColumns(List.of(column("lot_id", ValueKind.INTEGER)),
                column("lot_name", ValueKind.STRING), null, null, List.of(), null);
        return World.of(Olap.catalog("Harz").cube("Parking", c -> c
                .dimension("Lot", d -> d
                        .hierarchy("Lot", h -> h.allMember("All Lots")
                                .rows(RelationalSource.Table.of(LOTS), column("lot_id", ValueKind.INTEGER))
                                .level("Lot", l -> l.uniqueMembers().columns(lot)))
                        .hierarchy("Town", h -> h.allMember("All Towns").level("Town"))
                        .hierarchy("Surface", h -> h.allMember("All Surfaces").level("Surface")))
                .measure("Cars")).build(), store -> {
                    for (int id = 1; id <= count; id++) {
                        String town = TOWNS[id % TOWNS.length];
                        String surface = id % 4 == 0 ? "gravel" : "paved";
                        int key = id;
                        store.members("Lot", "Lot").addPath(MemberSpec.of(id, town + " " + id));
                        store.members("Lot", "Town").add(town);
                        store.members("Lot", "Surface").add(surface);
                        store.rows("Lot").row(r -> r.at("Lot", key).at("Town", town).at("Surface", surface));
                        store.fact("Parking").atHierarchy("Lot", "Lot", id).atHierarchy("Lot", "Town", town)
                                .atHierarchy("Lot", "Surface", surface).value("Cars", id % 50).add();
                    }
                }).tracing().recordingEvents();
    }

    /** The statements and reads of the rows a whole-table read makes, with its answer. */
    private record Read(Dax.Answer answer, long statements, long rowReads) {
    }

    private static Read read(int count, String dax) throws Exception {
        try (World world = harz(count)) {
            world.connection();
            int calls = world.memberTrace().calls().size();
            int events = world.events().sent().size();
            Dax.Answer answer = new Dax().ask(world.connection(), dax);
            long statements = world.events().sent().subList(events, world.events().sent().size()).stream()
                    .filter(sent -> sent.kind().equals("ExecutionStartEvent")).count();
            long rowReads = world.memberTrace().callsSince(calls).stream()
                    .filter(call -> call.ask() == MemberTrace.Ask.ROWS).count();
            return new Read(answer, statements, rowReads);
        }
    }

    @Test
    void theFirstRowIsTheLastLotWithItsTownAndSurface() throws Exception {
        Read read = read(400, "EVALUATE TOPN(1, 'Lot', 'Lot'[Lot.Key0])");
        assertThat(read.answer().rows()).containsExactly(List.of(400L, "Wernigerode 400", "Wernigerode", "gravel"));
        assertThat(read.statements()).as("MDX statements").isEqualTo(1);
    }

    @Test
    void moreLotsAreNoMoreReadsOfTheRows() throws Exception {
        Read few = read(400, "EVALUATE 'Lot'");
        Read many = read(1600, "EVALUATE 'Lot'");
        assertThat(few.answer().rows()).hasSize(400);
        assertThat(many.answer().rows()).hasSize(1600);
        assertThat(many.statements()).as("MDX statements").isEqualTo(1).isEqualTo(few.statements());
        assertThat(many.rowReads()).as("reads of the rows for 1600 lots against %d for 400", few.rowReads())
                .isEqualTo(few.rowReads());
    }
}
