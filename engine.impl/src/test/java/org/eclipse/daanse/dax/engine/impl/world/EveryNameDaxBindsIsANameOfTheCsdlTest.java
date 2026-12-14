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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.eclipse.daanse.dax.engine.impl.model.ModelColumn;
import org.eclipse.daanse.dax.engine.impl.model.ModelTable;
import org.eclipse.daanse.dax.engine.impl.model.TabularModel;
import org.eclipse.daanse.dax.engine.impl.model.TabularModelBuilder;
import org.eclipse.daanse.olap.api.catalog.CatalogReader;
import org.eclipse.daanse.olap.api.tabular.TableView;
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
import org.eclipse.daanse.olap.xmla.connector.discover.csdl.CsdlEmitterImpl;
import org.eclipse.daanse.olap.xmla.connector.discover.csdl.CsdlRequest;
import org.eclipse.daanse.olap.xmla.connector.discover.csdl.CsdlVersion;
import org.eclipse.daanse.olap.xmla.connector.discover.csdl.LocalePolicy;
import org.eclipse.daanse.xmla.model.csdl.v2.edm.EntitySetType;
import org.eclipse.daanse.xmla.model.csdl.v2.edm.TEntityProperty;
import org.eclipse.daanse.xmla.model.csdl.v2.edm.TEntityType;
import org.eclipse.daanse.xmla.model.csdl.v2.edm.TSchema;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

/**
 * Every name DAX binds, of a table, a column or a measure, is a name the CSDL writes for the same catalog, so that a
 * client asks with the names it was told: the punt rides of the Spreewald and the boats of the Lusatian lakes, as the
 * root and as a role sees them. The world testkit asks through the memory way only.
 */
class EveryNameDaxBindsIsANameOfTheCsdlTest {

    private static final World SPREEWALD = TheCubeAsTablesTest.spreewald();

    private static final TableDef PIERS = new TableDef("pier", null, TableDef.Kind.TABLE, null);

    private static final World LAKES = lakes();

    /** A new world of the Lusatian lakes, for the tests that ask it otherwise. */
    static World lakes() {
        return World.of(Olap.catalog("Lusatian Lakes").cube("Boats", c -> c
            .dimension("Start", piers(true)).dimension("Finish", piers(false))
            .dimension("Time", d -> d.hierarchy(h -> h.allMember("All Times").level("Year").level("Month")))
            .measureGroup("Rentals", g -> g.dimension("Start").dimension("Finish").dimension("Time").factSet("rentals"))
            .measure("Rentals", "Boats", m -> m.formatString("#,0"))
            .measureGroup("Upkeep", g -> g.dimension("Start", "Lake").dimension("Time").factSet("upkeep"))
            .measure("Upkeep", "Hours", m -> { })
            .calculatedMember("Boats per Hour", "[Measures].[Boats] / [Measures].[Hours]"))
            .role("Staff", r -> r.catalog(Access.Catalog.CUSTOM).cube("Boats", Access.Cube.ALL,
                    g -> g.property("[Start].[Start].[Pier]", "Berths", Access.Property.NONE)))
            .build(), store -> {
                for (String use : List.of("Start", "Finish")) {
                    store.members(use).addPath(MemberSpec.of("Senftenberger See"), MemberSpec.of(101, "Großkoschen")
                            .properties(Map.of("Shore", "south", "Berths", 14)).value(120));
                    store.members(use).addPath(MemberSpec.of("Bärwalder See"), MemberSpec.of(201, "Uhyst")
                            .properties(Map.of("Shore", "east", "Berths", 6)).value(60));
                }
                store.fact("rentals").at("Start", "Senftenberger See", 101).at("Finish", "Bärwalder See", 201)
                        .at("Time", "2026", "Jul").value("Boats", 7).add();
                store.fact("upkeep").at("Start", "Bärwalder See").at("Time", "2026", "Jul").value("Hours", 3).add();
            });
    }

    private static Consumer<DimensionBuilder> piers(boolean unknown) {
        return d -> {
            if (unknown) {
                d.unknownMember("Unknown", true);
            }
            d.hierarchy(h -> h.allMember("All Piers").rows(RelationalSource.Table.of(PIERS), column("pier_id",
                    ValueKind.INTEGER)).level("Lake", l -> l.columns(LevelColumns.of(column("lake", ValueKind.STRING))))
                    .level("Pier", l -> l.uniqueMembers().columns(new LevelColumns(
                            List.of(column("pier_id", ValueKind.INTEGER)), column("pier_name", ValueKind.STRING),
                            null, column("length_m", ValueKind.INTEGER), List.of(), null))
                            .property("Shore", ValueKind.STRING).property("Berths", ValueKind.INTEGER)));
        };
    }

    private static PhysicalColumnDef column(String name, ValueKind type) {
        return new PhysicalColumnDef(name, PIERS, type, null, null, true);
    }

    @AfterAll
    static void close() {
        SPREEWALD.close();
        LAKES.close();
    }

    /** The names DAX binds: {@code 'Table'}, {@code 'Table'[Column]} and {@code [Measure]}. */
    private static TreeSet<String> daxNames(CatalogReader reader, World world, String cube, TableView view) {
        TabularModel model = TabularModelBuilder.build(reader, world.cube(cube), view);
        TreeSet<String> names = new TreeSet<>();
        for (ModelTable table : model.tables().values()) {
            names.add("'" + table.name() + "'");
            for (ModelColumn column : table.columns()) {
                names.add("'" + column.daxName().replaceFirst("\\[", "'["));
            }
        }
        model.measures().keySet().forEach(measure -> names.add("[" + measure + "]"));
        return names;
    }

    /** The names the CSDL writes for DAX: a reference name where it gives one, else the identifier. */
    private static TreeSet<String> csdlNames(CatalogReader reader, String cube, TableView view,
            List<String> rowNumbers) {
        TSchema schema = new CsdlEmitterImpl().emit(reader, new CsdlRequest(CsdlVersion.V2_0, Optional.of(cube),
                new LocalePolicy.FromConnection(Locale.US), view));
        TreeSet<String> names = new TreeSet<>();
        for (EntitySetType set : schema.getEntityContainer().get(0).getEntitySet()) {
            String table = set.getBiEntitySet() != null && set.getBiEntitySet().getReferenceName() != null
                    ? set.getBiEntitySet().getReferenceName()
                    : set.getName();
            names.add("'" + table + "'");
            TEntityType type = schema.getEntityType().stream().filter(t -> t.getName().equals(set.getName()))
                    .findFirst().orElseThrow();
            for (TEntityProperty property : type.getProperty()) {
                if (property.getBiMeasure() != null) {
                    String reference = property.getBiMeasure().getReferenceName();
                    names.add("[" + (reference != null ? reference : property.getName()) + "]");
                } else {
                    String reference = property.getBiProperty() != null
                            ? property.getBiProperty().getReferenceName()
                            : null;
                    String name = "'" + table + "'[" + (reference != null ? reference : property.getName()) + "]";
                    if ("RowNumber".equals(property.getName()) && property.getBiProperty() != null
                            && property.getBiProperty().isSetStability()) {
                        // the hidden row number of a table of measures holds no value DAX reads
                        rowNumbers.add(name);
                        continue;
                    }
                    names.add(name);
                }
            }
        }
        return names;
    }

    private static Stream<Object[]> askings() {
        return Stream.of(
                new Object[] { "the Spreewald", SPREEWALD, "Punts", null, TableView.DIMENSION_TABLES,
                        List.of("'Boarding'[Harbour.Key0]", "'Landing'[Harbour.Value]", "'Boarding'[Harbour.Punts]",
                                "[Passengers]"), null },
                new Object[] { "the Lusatian lakes", LAKES, "Boats", null, TableView.DIMENSION_TABLES,
                        List.of("'Start'[Pier.Berths]", "[Boats per Hour]", "[Boats.FormatString]"), null },
                new Object[] { "the Lusatian lakes as the staff", LAKES, "Boats", "Staff", TableView.DIMENSION_TABLES,
                        List.of("'Finish'[Pier.Berths]", "[Hours]"), "'Start'[Pier.Berths]" },
                new Object[] { "the Spreewald by its classes", SPREEWALD, "Punts", null, TableView.CLASS_TABLES,
                        List.of("'Harbour (Boarding)'[Key0]", "'Harbour (Landing)'[Value]",
                                "'Harbour (Boarding)'[Punts]", "'Harbour (Boarding)'[Village]",
                                "'Village (Landing)'[Village]", "'Month'[Year]", "[Passengers]"), null },
                new Object[] { "the Lusatian lakes by their classes", LAKES, "Boats", null, TableView.CLASS_TABLES,
                        List.of("'Pier (Start)'[Berths]", "[Boats per Hour]", "[Boats.FormatString]"), null },
                new Object[] { "the Lusatian lakes by their classes as the staff", LAKES, "Boats", "Staff",
                        TableView.CLASS_TABLES, List.of("'Pier (Finish)'[Berths]", "[Hours]"),
                        "'Pier (Start)'[Berths]" });
    }

    @Test
    void everyNameDaxBindsIsWrittenByTheCsdlAndNoOther() {
        for (Object[] asking : askings().toList()) {
            World world = (World) asking[1];
            String cube = (String) asking[2];
            CatalogReader reader = asking[3] == null ? world.reader() : world.reader((String) asking[3]);
            TableView view = (TableView) asking[4];
            List<String> rowNumbers = new ArrayList<>();
            TreeSet<String> dax = daxNames(reader, world, cube, view);
            TreeSet<String> csdl = csdlNames(reader, cube, view, rowNumbers);
            // the format companions are measures DAX reads as constants, not in the model's measures
            TreeSet<String> companions = new TreeSet<>(csdl);
            companions.removeIf(name -> !name.endsWith(".FormatString]"));
            TreeSet<String> withCompanions = new TreeSet<>(dax);
            withCompanions.addAll(companions);

            @SuppressWarnings("unchecked")
            List<String> some = (List<String>) asking[5];
            assertThat(csdl).as("some names of %s", asking[0]).containsAll(some);
            assertThat(withCompanions).as("the names of %s", asking[0]).isEqualTo(csdl);
            if (asking[6] != null) {
                assertThat(dax).as("a property the role may not see").doesNotContain((String) asking[6]);
            }
            assertThat(companions).as("the companions of %s bind", asking[0])
                    .allSatisfy(name -> assertThat(TabularModelBuilder.build(reader, world.cube(cube), view)
                            .formatString(name.substring(1, name.length() - 1))).isPresent());
        }
    }
}
