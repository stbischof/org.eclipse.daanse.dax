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
import org.eclipse.daanse.olap.testkit.world.World;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

/**
 * The rows of a parent-child table are the members of every level, each with the names and keys of the path down to
 * it: the staff of a district office in Görlitz, asked through the memory way.
 */
class TheRowsOfAParentChildTableTest {

    private static final World OFFICE = World.of(Olap.catalog("District").cube("Hours", c -> c
            .dimension("Staff", d -> d.hierarchy(h -> h.parentChild().levelNames("Staff Level *")
                    .level("Staff", l -> l.property("Room", ValueKind.STRING))))
            .measure("Hours")).build(), store -> store
                    .fact("Hours").at("Staff", "Berger").value("Hours", 40).add()
                    .fact("Hours").at("Staff", "Berger", "Kowalski").value("Hours", 38).add()
                    .fact("Hours").at("Staff", "Berger", "Kowalski", "Nowak").value("Hours", 20).add()
                    .fact("Hours").at("Staff", "Lehmann").value("Hours", 30).add());

    private final Dax dax = new Dax();

    @AfterAll
    static void close() {
        OFFICE.close();
    }

    @Test
    void everyMemberIsARowWithTheNamesOfItsPath() throws Exception {
        Dax.Answer answer = dax.ask(OFFICE.connection(), "EVALUATE 'Staff'");

        assertThat(answer.columns()).as("the row number tells the rows apart, no column of the answer")
                .containsExactly("Staff[Staff Level 02.Key0]", "Staff[Staff Level 02]", "Staff[Staff Level 02.Room]",
                        "Staff[Staff Level 03.Key0]", "Staff[Staff Level 03]", "Staff[Staff Level 03.Room]",
                        "Staff[Staff Level 04.Key0]", "Staff[Staff Level 04]", "Staff[Staff Level 04.Room]");
        List<List<Object>> names = new ArrayList<>();
        for (List<Object> row : answer.rows()) {
            names.add(Arrays.asList(row.get(1), row.get(4), row.get(7)));
        }
        assertThat(names).containsExactlyInAnyOrder(Arrays.asList("Berger", null, null),
                Arrays.asList("Berger", "Kowalski", null), Arrays.asList("Berger", "Kowalski", "Nowak"),
                Arrays.asList("Lehmann", null, null));
        assertThat(answer.rows()).doesNotHaveDuplicates();
    }

    @Test
    void theRowsAreCountedAndTheirHoursSummedByTheTopLevel() throws Exception {
        assertThat(dax.ask(OFFICE.connection(), "EVALUATE ROW(\"staff\", COUNTROWS('Staff'))").rows())
                .containsExactly(List.of(4L));
        assertThat(dax.ask(OFFICE.connection(), """
                EVALUATE SUMMARIZECOLUMNS('Staff'[Staff Level 02], "Hours", [Hours])
                ORDER BY 'Staff'[Staff Level 02]
                """).rows()).containsExactly(List.of("Berger", 98.0), List.of("Lehmann", 30.0));
    }
}
