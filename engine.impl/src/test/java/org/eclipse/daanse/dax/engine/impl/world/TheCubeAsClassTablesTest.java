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
import org.eclipse.daanse.olap.testkit.world.World;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

/**
 * The cube asked as a table per member class, a context set to {@code tableView=Classes}: the punts of the Spreewald
 * and the boats of the Lusatian lakes, each class of each use of a dimension a table of its members.
 */
class TheCubeAsClassTablesTest {

    private static final World SPREEWALD = TheCubeAsTablesTest.spreewald();

    private static final World SPREEWALD_BY_CLASSES = TheCubeAsTablesTest.spreewald().config("tableView", "Classes");

    private static final World LAKES_BY_CLASSES = EveryNameDaxBindsIsANameOfTheCsdlTest.lakes().config("tableView",
            "Classes");

    private final Dax dax = new Dax();

    @AfterAll
    static void close() {
        SPREEWALD.close();
        SPREEWALD_BY_CLASSES.close();
        LAKES_BY_CLASSES.close();
    }

    private Dax.Answer byClasses(World world, String query) throws Exception {
        return dax.ask(world.connection(), query);
    }

    @Test
    void aClassTableHasARowForEachOfItsMembersAndNamesWhatEachRefersTo() throws Exception {
        Dax.Answer villages = byClasses(SPREEWALD_BY_CLASSES,
                "EVALUATE 'Village (Boarding)' ORDER BY 'Village (Boarding)'[Village]");
        assertThat(villages.columns()).containsExactly("Village (Boarding)[Village]");
        assertThat(villages.rows()).containsExactly(List.of("Burg"), List.of("Lübbenau"));

        Dax.Answer harbours = byClasses(SPREEWALD_BY_CLASSES,
                "EVALUATE 'Harbour (Landing)' ORDER BY 'Harbour (Landing)'[Key0]");
        assertThat(harbours.columns()).containsExactly("Harbour (Landing)[Key0]", "Harbour (Landing)[Harbour]",
                "Harbour (Landing)[Value]", "Harbour (Landing)[Waterway]", "Harbour (Landing)[Punts]",
                "Harbour (Landing)[Village]");
        assertThat(harbours.rows()).containsExactly(List.of(11L, "Altstadt", 40L, "Hauptspree", 30L, "Lübbenau"),
                List.of(12L, "Lehde", 25L, "Lehder Fließ", 12L, "Lübbenau"),
                List.of(21L, "Kauper", 18L, "Südumfluter", 8L, "Burg"));
    }

    @Test
    void aMeasureByTheSameAttributeGivesTheSameNumbersInBothViews() throws Exception {
        List<List<Object>> byDimensions = dax.ask(SPREEWALD.connection(), """
                EVALUATE SUMMARIZECOLUMNS('Boarding'[Village], 'Landing'[Harbour], "Passengers", [Passengers])
                ORDER BY 'Boarding'[Village], 'Landing'[Harbour]
                """).rows();
        List<List<Object>> byClasses = byClasses(SPREEWALD_BY_CLASSES, """
                EVALUATE SUMMARIZECOLUMNS('Village (Boarding)'[Village], 'Harbour (Landing)'[Harbour],
                    "Passengers", [Passengers])
                ORDER BY 'Village (Boarding)'[Village], 'Harbour (Landing)'[Harbour]
                """).rows();
        assertThat(byClasses).isEqualTo(byDimensions).containsExactly(List.of("Burg", "Kauper", 60.0),
                List.of("Lübbenau", "Altstadt", 95.0), List.of("Lübbenau", "Lehde", 340.0));
    }

    @Test
    void aColumnIsAggregatedOverTheMembersOfItsClassNotOverTheRowsOfItsDimension() throws Exception {
        // a dimension's rows are its harbours: a village counts once for each of its harbours
        assertThat(dax.ask(SPREEWALD.connection(), """
                EVALUATE ROW("villages", COUNTA('Boarding'[Village]), "rows", COUNTROWS('Boarding'),
                    "berths", SUM('Boarding'[Harbour.Value]))
                """).rows()).containsExactly(List.of(3L, 3L, 83L));
        // a class's rows are its members, each once
        assertThat(byClasses(SPREEWALD_BY_CLASSES, """
                EVALUATE ROW("villages", COUNTA('Village (Boarding)'[Village]),
                    "rows", COUNTROWS('Village (Boarding)'), "berths", SUM('Harbour (Boarding)'[Value]))
                """).rows()).containsExactly(List.of(2L, 2L, 83L));
    }

    @Test
    void theLusatianLakesByTheirClasses() throws Exception {
        assertThat(byClasses(LAKES_BY_CLASSES, """
                EVALUATE SUMMARIZECOLUMNS('Lake (Finish)'[Lake], 'Month'[Month], "Boats", [Boats])
                """).rows()).containsExactly(List.of("Bärwalder See", "Jul", 7.0));
        assertThat(byClasses(LAKES_BY_CLASSES, """
                EVALUATE ROW("berths", SUM('Pier (Finish)'[Berths]), "piers", COUNTROWS('Pier (Finish)'),
                    "lakes", COUNTROWS('Lake (Finish)'))
                """).rows()).containsExactly(List.of(20L, 2L, 2L));
        assertThat(byClasses(LAKES_BY_CLASSES, "EVALUATE 'Pier (Finish)' ORDER BY 'Pier (Finish)'[Key0]").rows())
                .containsExactly(List.of(101L, "Großkoschen", 120L, "south", 14L, "Senftenberger See"),
                        List.of(201L, "Uhyst", 60L, "east", 6L, "Bärwalder See"));
    }

    @Test
    void theViewsAreNeverMixed() {
        assertThatExceptionOfType(DaxSemanticException.class)
                .isThrownBy(() -> byClasses(SPREEWALD_BY_CLASSES, "EVALUATE 'Boarding'"))
                .withMessageContaining("'Boarding' does not exist");
        assertThatExceptionOfType(DaxSemanticException.class)
                .isThrownBy(() -> dax.ask(SPREEWALD.connection(), "EVALUATE 'Village (Boarding)'"))
                .withMessageContaining("does not exist");
    }

    @Test
    void aPropertyOfTheStatementChoosesNoView() {
        assertThatExceptionOfType(DaxSemanticException.class)
                .isThrownBy(() -> dax.ask(SPREEWALD.connection(), Map.of("TableView", "Classes"),
                        "EVALUATE 'Village (Boarding)'"))
                .withMessageContaining("does not exist");
    }
}
