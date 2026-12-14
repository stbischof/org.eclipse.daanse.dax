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
 * {@code EVALUATE} of a whole table answers every column of the table, hidden ones too, as Analysis Services answers
 * it: a member's value and its properties beside its key and name, each level of a parent-child tree with its values;
 * only the row number of a parent-child table is no column of the answer. The castles above the Saale near Bad Kösen
 * and the keepers who guard them.
 */
class AWholeTableIsEveryColumnButTheRowNumberTest {

    private static final TableDef CASTLES = new TableDef("castles", null, TableDef.Kind.TABLE, null);

    private static final World SAALE = World.of(Olap.catalog("Bad Kösen").cube("Visits", c -> c
            .dimension("Castle", d -> d.hierarchy(h -> h.rows(RelationalSource.Table.of(CASTLES), column("castle_id",
                    ValueKind.INTEGER)).level("Castle", l -> l.uniqueMembers().columns(new LevelColumns(
                            List.of(column("castle_id", ValueKind.INTEGER)), column("castle", ValueKind.STRING), null,
                            column("first_named", ValueKind.INTEGER), List.of(), null))
                            .property("Hill", ValueKind.STRING))))
            .dimension("Keeper", d -> d.hierarchy(h -> h.parentChild().levelNames("Keeper Level *")
                    .level("Keeper", l -> l.property("Tower", ValueKind.STRING))))
            .measure("Visitors")).build(), store -> {
                store.members("Castle").addPath(MemberSpec.of(1, "Rudelsburg")
                        .properties(Map.of("Hill", "Saalehang")).value(1171));
                store.members("Castle").addPath(MemberSpec.of(2, "Saaleck")
                        .properties(Map.of("Hill", "Saalecker Berg")).value(1140));
                store.fact("Visits").at("Castle", 1).at("Keeper", "Wenzel").value("Visitors", 120).add()
                        .fact("Visits").at("Castle", 2).at("Keeper", "Wenzel", "Hanke").value("Visitors", 80).add();
            });

    private final Dax dax = new Dax();

    private static PhysicalColumnDef column(String name, ValueKind type) {
        return new PhysicalColumnDef(name, CASTLES, type, null, null, true);
    }

    @AfterAll
    static void close() {
        SAALE.close();
    }

    @Test
    void aCastleIsItsKeyItsNameItsValueAndItsHill() throws Exception {
        Dax.Answer answer = dax.ask(SAALE.connection(), "EVALUATE 'Castle' ORDER BY 'Castle'[Castle.Key0]");
        assertThat(answer.columns()).containsExactly("Castle[Castle.Key0]", "Castle[Castle]", "Castle[Castle.Value]",
                "Castle[Castle.Hill]");
        assertThat(answer.rows()).containsExactly(List.of(1L, "Rudelsburg", 1171L, "Saalehang"),
                List.of(2L, "Saaleck", 1140L, "Saalecker Berg"));
    }

    @Test
    void aKeeperIsEveryLevelOfTheTreeWithItsTowerButNoRowNumber() throws Exception {
        Dax.Answer answer = dax.ask(SAALE.connection(), "EVALUATE 'Keeper'");
        assertThat(answer.columns()).containsExactly("Keeper[Keeper Level 02.Key0]", "Keeper[Keeper Level 02]",
                "Keeper[Keeper Level 02.Tower]", "Keeper[Keeper Level 03.Key0]", "Keeper[Keeper Level 03]",
                "Keeper[Keeper Level 03.Tower]");
        assertThat(answer.rows()).as("one row per keeper").hasSize(2);
    }
}
