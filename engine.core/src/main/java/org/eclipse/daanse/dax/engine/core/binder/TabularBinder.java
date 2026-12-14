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
package org.eclipse.daanse.dax.engine.core.binder;

import java.util.Optional;

import org.eclipse.daanse.cwm.model.cwm.objectmodel.core.Namespace;
import org.eclipse.daanse.cwm.model.cwm.resource.relational.Column;
import org.eclipse.daanse.cwm.model.cwm.resource.relational.NamedColumnSet;
import org.eclipse.daanse.cwm.model.cwm.resource.relational.Schema;
import org.eclipse.daanse.cwm.model.cwmx.tabular.ColumnInfo;
import org.eclipse.daanse.cwm.model.cwmx.tabular.Relationship;
import org.eclipse.daanse.cwm.model.cwmx.tabular.TableInfo;
import org.eclipse.daanse.dax.engine.api.DaxEngineSession;
import org.eclipse.daanse.dax.engine.core.binder.BoundModel.BoundColumn;
import org.eclipse.daanse.dax.engine.core.binder.BoundModel.BoundRelationship;
import org.eclipse.daanse.dax.engine.core.binder.BoundModel.BoundTable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Baut das {@link BoundModel} aus der Session: primaer aus dem
 * Tabular-Side-Car (das die publizierten Tabellen kennt), CWM liefert die
 * physischen Namen und Typen. Tabellen ohne Side-Car-Eintrag werden direkt
 * aus den CWM-Schemas gebunden, damit {@code EVALUATE 'Tabelle'} auch ohne
 * gepflegtes Modell funktioniert.
 *
 * <p>
 * DAX-Namen sind die Tabellen-/Spaltennamen (nicht die Captions); der
 * Vergleich ist case-insensitiv.
 * </p>
 */
public final class TabularBinder {

    private static final Logger LOGGER = LoggerFactory.getLogger(TabularBinder.class);

    public BoundModel bind(DaxEngineSession session) {
        BoundModel model = new BoundModel();
        java.util.function.Predicate<String> tableFilter = session.tableFilter();

        for (TableInfo tableInfo : session.tabularModel().getTables()) {
            NamedColumnSet cwmTable = tableInfo.getCwmTable();
            if (cwmTable == null) {
                LOGGER.warn("TableInfo ohne cwmTable uebersprungen: {}", tableInfo.getCaption());
                continue;
            }
            if (!tableFilter.test(cwmTable.getName())) {
                // Rollenfilterung: Tabelle ist fuer diese Anfrage unsichtbar
                continue;
            }
            BoundTable table = new BoundTable(cwmTable.getName(), tableInfo, cwmTable, schemaNameOf(cwmTable));
            for (ColumnInfo columnInfo : tableInfo.getColumns()) {
                Column cwmColumn = columnInfo.getCwmColumn();
                if (cwmColumn == null) {
                    continue;
                }
                table.addColumn(new BoundColumn(table, cwmColumn.getName(), columnInfo, cwmColumn));
            }
            model.addTable(table);
        }

        // CWM-Tabellen ohne Side-Car-Eintrag nachbinden
        for (Schema schema : session.cwmSchemas()) {
            schema.getOwnedElement().stream()
                    .filter(NamedColumnSet.class::isInstance)
                    .map(NamedColumnSet.class::cast)
                    .filter(t -> model.table(t.getName()).isEmpty())
                    .filter(t -> tableFilter.test(t.getName()))
                    .forEach(cwmTable -> {
                        BoundTable table = new BoundTable(cwmTable.getName(), null, cwmTable,
                                schemaNameOf(cwmTable));
                        cwmTable.getFeature().stream()
                                .filter(Column.class::isInstance)
                                .map(Column.class::cast)
                                .forEach(c -> table.addColumn(new BoundColumn(table, c.getName(), null, c)));
                        model.addTable(table);
                    });
        }

        // Beziehungen: ZUERST die in CWM definierten Fremdschluessel-
        // Constraints (einspaltig) als aktive *:1-Basis; Tabular-Beziehungen
        // uebersteuern passende Eintraege (z. B. inaktiv, *:*) oder ergaenzen.
        java.util.List<BoundRelationship> relationships = new java.util.ArrayList<>(deriveFromCwmForeignKeys(model));
        for (Relationship relationship : session.tabularModel().getRelationships()) {
            java.util.List<BoundColumn> from = boundColumnsOf(model, relationship.getFromColumns());
            java.util.List<BoundColumn> to = boundColumnsOf(model, relationship.getToColumns());
            if (from.size() != relationship.getFromColumns().size() || to.size() != from.size() || from.isEmpty()) {
                LOGGER.warn("Beziehung {} nicht bindbar, uebersprungen", relationship.getName());
                continue;
            }
            BoundRelationship bound = new BoundRelationship(from, to, relationship.isActive(),
                    relationship.getCardinality() == org.eclipse.daanse.cwm.model.cwmx.tabular.Cardinality.MANY_TO_MANY);
            relationships.removeIf(existing -> sameCwmColumns(existing.from(), bound.from())
                    && sameCwmColumns(existing.to(), bound.to()));
            relationships.add(bound);
        }
        relationships.forEach(model::addRelationship);
        return model;
    }

    /** Aktive *:1-Beziehungen aus den CWM-Fremdschluesseln (auch mehrspaltig). */
    private java.util.List<BoundRelationship> deriveFromCwmForeignKeys(BoundModel model) {
        java.util.List<BoundRelationship> derived = new java.util.ArrayList<>();
        for (BoundTable table : model.tables()) {
            if (!(table.cwmTable() instanceof org.eclipse.daanse.cwm.model.cwm.resource.relational.Table t)) {
                continue;
            }
            org.eclipse.daanse.cwm.util.resource.relational.Tables.foreignKeyStream(t)
                    .forEach(fk -> {
                        var targetKey = fk.getUniqueKey();
                        if (targetKey == null || fk.getFeature().isEmpty()
                                || fk.getFeature().size() != targetKey.getFeature().size()) {
                            return;
                        }
                        java.util.List<BoundColumn> from = new java.util.ArrayList<>();
                        java.util.List<BoundColumn> to = new java.util.ArrayList<>();
                        for (int i = 0; i < fk.getFeature().size(); i++) {
                            Optional<BoundColumn> f = boundCwmColumn(model, fk.getFeature().get(i));
                            Optional<BoundColumn> g = boundCwmColumn(model, targetKey.getFeature().get(i));
                            if (f.isEmpty() || g.isEmpty()) {
                                return;
                            }
                            from.add(f.get());
                            to.add(g.get());
                        }
                        derived.add(new BoundRelationship(from, to, true, false));
                    });
        }
        return derived;
    }

    private static boolean sameCwmColumns(java.util.List<BoundColumn> left, java.util.List<BoundColumn> right) {
        if (left.size() != right.size()) {
            return false;
        }
        for (int i = 0; i < left.size(); i++) {
            if (left.get(i).cwmColumn() != right.get(i).cwmColumn()) {
                return false;
            }
        }
        return true;
    }

    private Optional<BoundColumn> boundCwmColumn(BoundModel model,
            org.eclipse.daanse.cwm.model.cwm.objectmodel.core.StructuralFeature feature) {
        return model.tables().stream()
                .flatMap(t -> t.columns().stream())
                .filter(c -> c.cwmColumn() == feature)
                .findFirst();
    }

    private java.util.List<BoundColumn> boundColumnsOf(BoundModel model, java.util.List<ColumnInfo> infos) {
        java.util.List<BoundColumn> result = new java.util.ArrayList<>();
        for (ColumnInfo info : infos) {
            if (info == null || info.getCwmColumn() == null) {
                continue;
            }
            model.tables().stream()
                    .flatMap(t -> t.columns().stream())
                    .filter(c -> c.cwmColumn() == info.getCwmColumn())
                    .findFirst()
                    .ifPresent(result::add);
        }
        return result;
    }

    private Optional<String> schemaNameOf(NamedColumnSet cwmTable) {
        Namespace namespace = cwmTable.getNamespace();
        return namespace instanceof Schema schema ? Optional.ofNullable(schema.getName()) : Optional.empty();
    }
}
