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

import org.eclipse.daanse.dax.engine.api.DaxSemanticException;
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
 * The rows of a dimension's table are the members of its key attribute, and a column aggregate is computed over them:
 * the ferries across the Elbe, by state and by operator, asked through the memory way.
 */
class TheRowsOfADimensionTableTest {

    private static final TableDef FERRIES = new TableDef("ferry", null, TableDef.Kind.TABLE, null);

    private static final LevelColumns FERRY = new LevelColumns(List.of(column("ferry_id", ValueKind.INTEGER)),
            column("ferry_name", ValueKind.STRING), null, column("cars", ValueKind.INTEGER), List.of(), null);

    private static final World ELBE = elbe();

    /** A new world of the Elbe ferries, for the tests that ask it otherwise. */
    static World elbe() {
        return World.of(Olap.catalog("Elbe").cube("Ferries", c -> c
            .dimension("Ferry", d -> d
                    .hierarchy("Crossing", h -> h.allMember("All Ferries").rows(RelationalSource.Table.of(FERRIES),
                            column("ferry_id", ValueKind.INTEGER))
                            .level("State", l -> l.columns(LevelColumns.of(column("state", ValueKind.STRING)))
                                    .property("ElbeKm", ValueKind.INTEGER))
                            .level("Ferry", l -> l.uniqueMembers().columns(FERRY)))
                    .hierarchy("Operator", h -> h.allMember("All Operators").level("Operator")))
            .measure("Trips")).build(), store -> {
                ferry(store, "Sachsen", 179, 1, "Pillnitz", 12, "Elbfähren Ost", 40);
                ferry(store, "Sachsen", 179, 2, "Johannstadt", 0, "Elbfähren Ost", 55);
                ferry(store, "Sachsen-Anhalt", 302, 3, "Coswig", 8, "Elbfähren West", 20);
                ferry(store, "Sachsen-Anhalt", 302, 4, "Aken", 10, "Elbfähren West", 15);
            });
    }

    private static void ferry(org.eclipse.daanse.olap.provider.memory.MemoryStore store, String state, int elbeKm,
            int id, String name, int cars, String operator, int trips) {
        store.members("Ferry", "Crossing").addPath(MemberSpec.of(state).properties(Map.of("ElbeKm", elbeKm)),
                MemberSpec.of(id, name).value(cars));
        store.members("Ferry", "Operator").add(operator);
        store.rows("Ferry").row(r -> r.at("Crossing", state, id).at("Operator", operator));
        store.fact("Ferries").atHierarchy("Ferry", "Crossing", state, id).atHierarchy("Ferry", "Operator", operator)
                .value("Trips", trips).add();
    }

    private static PhysicalColumnDef column(String name, ValueKind type) {
        return new PhysicalColumnDef(name, FERRIES, type, null, null, true);
    }

    private final Dax dax = new Dax();

    @AfterAll
    static void close() {
        ELBE.close();
    }

    @Test
    void aWholeTableHasARowForEachMemberOfItsKeyAttribute() throws Exception {
        Dax.Answer answer = dax.ask(ELBE.connection(), "EVALUATE 'Ferry' ORDER BY 'Ferry'[Ferry.Key0]");

        assertThat(answer.columns()).containsExactly("Ferry[State]", "Ferry[State.ElbeKm]", "Ferry[Ferry.Key0]",
                "Ferry[Ferry]", "Ferry[Ferry.Value]", "Ferry[Operator]");
        assertThat(answer.rows()).containsExactly(List.of("Sachsen", 179L, 1L, "Pillnitz", 12L, "Elbfähren Ost"),
                List.of("Sachsen", 179L, 2L, "Johannstadt", 0L, "Elbfähren Ost"),
                List.of("Sachsen-Anhalt", 302L, 3L, "Coswig", 8L, "Elbfähren West"),
                List.of("Sachsen-Anhalt", 302L, 4L, "Aken", 10L, "Elbfähren West"));
    }

    @Test
    void aColumnIsCountedOverTheRowsNotOverItsDistinctValues() throws Exception {
        Dax.Answer answer = dax.ask(ELBE.connection(), """
                EVALUATE ROW("rows", COUNTROWS('Ferry'), "states", COUNTA('Ferry'[State]),
                    "keys", COUNT('Ferry'[Ferry.Key0]), "distinct states", DISTINCTCOUNT('Ferry'[State]),
                    "distinct operators", DISTINCTCOUNT('Ferry'[Operator]))
                """);

        assertThat(answer.rows()).containsExactly(List.of(4L, 4L, 4L, 2L, 2L));
    }

    @Test
    void aNumericColumnIsAggregatedOverTheRows() throws Exception {
        Dax.Answer answer = dax.ask(ELBE.connection(), """
                EVALUATE ROW("cars", SUM('Ferry'[Ferry.Value]), "average", AVERAGE('Ferry'[Ferry.Value]),
                    "least", MIN('Ferry'[Ferry.Value]), "most", MAX('Ferry'[Ferry.Value]),
                    "river", SUM('Ferry'[State.ElbeKm]))
                """);

        // the length of the river in a state counts once for each of its ferries
        assertThat(answer.rows()).containsExactly(List.of(30L, 7.5, 0L, 12L, 962L));
    }

    @Test
    void theRowsOfAGroupAreThoseOfItsMembers() throws Exception {
        Dax.Answer answer = dax.ask(ELBE.connection(), """
                EVALUATE SUMMARIZECOLUMNS('Ferry'[Operator], "ferries", COUNTROWS('Ferry'),
                    "cars", SUM('Ferry'[Ferry.Value]), "trips", [Trips])
                ORDER BY 'Ferry'[Operator]
                """);

        assertThat(answer.rows()).containsExactly(List.of("Elbfähren Ost", 2L, 12L, 95.0),
                List.of("Elbfähren West", 2L, 18L, 35.0));
    }

    /** Distinct values that no member stands for are counted over the rows too. */
    @Test
    void theDistinctValuesOfAValueOrAPropertyAreCountedOverTheRows() throws Exception {
        assertThat(dax.ask(ELBE.connection(), """
                EVALUATE ROW("lengths", DISTINCTCOUNT('Ferry'[State.ElbeKm]), "cars", DISTINCTCOUNT('Ferry'[Ferry.Value]))
                """).rows()).containsExactly(List.of(2L, 4L));
        assertThat(dax.ask(ELBE.connection(), """
                EVALUATE SUMMARIZECOLUMNS('Ferry'[Operator], "lengths", DISTINCTCOUNT('Ferry'[State.ElbeKm]))
                ORDER BY 'Ferry'[Operator]
                """).rows()).containsExactly(List.of("Elbfähren Ost", 1L), List.of("Elbfähren West", 1L));
    }

    @Test
    void aDistinctCountOfValuesWithinAnExpressionIsNotSupportedYet() {
        assertThatExceptionOfType(DaxSemanticException.class).isThrownBy(() -> dax.ask(ELBE.connection(),
                "EVALUATE ROW(\"x\", DISTINCTCOUNT('Ferry'[Ferry.Value]) > 3)"))
                .withMessageContaining("DISTINCTCOUNT of a value or property column within an expression");
    }

    @Test
    void aSumOfTextIsRefusedAsAnalysisServicesRefusesIt() {
        assertThatExceptionOfType(DaxSemanticException.class)
                .isThrownBy(() -> dax.ask(ELBE.connection(), "EVALUATE ROW(\"x\", SUM('Ferry'[Ferry]))"))
                .withMessage("The function SUM takes an argument that evaluates to numbers or dates and cannot work"
                        + " with values of type String.")
                .satisfies(e -> assertThat(e.code()).hasValue(3241803832L));
    }
}
