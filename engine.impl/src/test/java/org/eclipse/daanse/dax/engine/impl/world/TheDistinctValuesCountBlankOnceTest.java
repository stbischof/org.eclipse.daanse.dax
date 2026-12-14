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
import java.util.Map;

import org.eclipse.daanse.olap.metadata.Olap;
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
 * A member without a value is BLANK, and DISTINCTCOUNT counts BLANK once, as a value of its own: the lighthouses of
 * the Baltic coast, some of which the catalog knows no height or colour of.
 */
class TheDistinctValuesCountBlankOnceTest {

    private static final TableDef LIGHTHOUSES = new TableDef("lighthouse", null, TableDef.Kind.TABLE, null);

    private static final World BALTIC = World.of(Olap.catalog("Baltic Lights").cube("Visits", c -> c
            .dimension("Lighthouse", d -> d.hierarchy(h -> h.allMember("All Lighthouses")
                    .rows(RelationalSource.Table.of(LIGHTHOUSES), column("lighthouse_id", ValueKind.INTEGER))
                    .level("Coast", l -> l.columns(LevelColumns.of(column("coast", ValueKind.STRING))))
                    .level("Lighthouse", l -> l.uniqueMembers().columns(new LevelColumns(
                            List.of(column("lighthouse_id", ValueKind.INTEGER)), column("name", ValueKind.STRING),
                            null, column("height_m", ValueKind.INTEGER), List.of(), null))
                            .property("Colour", ValueKind.STRING))))
            .measure("Visitors")).build(), store -> {
                lighthouse(store, "Rostock", 1, "Warnemünde", 37, "white");
                lighthouse(store, "Rostock", 2, "Buk", null, null);
                lighthouse(store, "Rügen", 3, "Kap Arkona", 35, "white");
                lighthouse(store, "Rügen", 4, "Dornbusch", null, null);
                lighthouse(store, "Fischland-Darß", 5, "Darßer Ort", 35, "red");
                lighthouse(store, "Vorpommern", 6, "Greifswalder Oie", null, null);
            });

    private static void lighthouse(org.eclipse.daanse.olap.provider.memory.MemoryStore store, String coast, int id,
            String name, Integer height, String colour) {
        MemberSpec member = MemberSpec.of(id, name);
        if (height != null) {
            member = member.value(height);
        }
        if (colour != null) {
            member = member.properties(Map.of("Colour", colour));
        }
        store.members("Lighthouse").addPath(MemberSpec.of(coast), member);
        store.fact("Visits").at("Lighthouse", coast, id).value("Visitors", 100 * id).add();
    }

    private static PhysicalColumnDef column(String name, ValueKind type) {
        return new PhysicalColumnDef(name, LIGHTHOUSES, type, null, null, true);
    }

    private final Dax dax = new Dax();

    @AfterAll
    static void close() {
        BALTIC.close();
    }

    @Test
    void blankIsOneValueOfItsOwnCountedOnce() throws Exception {
        assertThat(dax.ask(BALTIC.connection(), """
                EVALUATE ROW("heights", DISTINCTCOUNT('Lighthouse'[Lighthouse.Value]),
                    "colours", DISTINCTCOUNT('Lighthouse'[Lighthouse.Colour]))
                """).rows()).as("37, 35 and BLANK; white, red and BLANK").containsExactly(List.of(3L, 3L));
    }

    @Test
    void rowsWithoutAValueCountOneValueBlank() throws Exception {
        assertThat(dax.ask(BALTIC.connection(), """
                EVALUATE SUMMARIZECOLUMNS('Lighthouse'[Coast],
                    "heights", DISTINCTCOUNT('Lighthouse'[Lighthouse.Value]),
                    "colours", DISTINCTCOUNT('Lighthouse'[Lighthouse.Colour]))
                ORDER BY 'Lighthouse'[Coast]
                """).rows()).containsExactly(List.of("Fischland-Darß", 1L, 1L), List.of("Rostock", 2L, 2L),
                        List.of("Rügen", 2L, 2L), List.of("Vorpommern", 1L, 1L));
    }
}
