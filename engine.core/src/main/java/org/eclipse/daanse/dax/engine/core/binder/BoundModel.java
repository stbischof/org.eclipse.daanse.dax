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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.eclipse.daanse.cwm.model.cwm.resource.relational.Column;
import org.eclipse.daanse.cwm.model.cwm.resource.relational.NamedColumnSet;
import org.eclipse.daanse.cwm.model.cwmx.tabular.ColumnInfo;
import org.eclipse.daanse.cwm.model.cwmx.tabular.TableInfo;
import org.eclipse.daanse.dax.engine.api.DaxEngineErrorCodes;
import org.eclipse.daanse.dax.engine.api.DaxEngineException;

/**
 * Gebundenes Metadatenmodell einer Anfrage: Tabellen und Spalten aus
 * CWM+Tabular, case-insensitiv adressierbar (DAX vergleicht Namen ohne
 * Beachtung der Schreibweise), plus die aktiven Beziehungen.
 */
public final class BoundModel {

    /** Gebundene Tabelle. */
    public static final class BoundTable {
        private final String name;
        private final TableInfo info;
        private final NamedColumnSet cwmTable;
        private final Optional<String> schemaName;
        private final Map<String, BoundColumn> columnsByLowerName = new LinkedHashMap<>();

        BoundTable(String name, TableInfo info, NamedColumnSet cwmTable, Optional<String> schemaName) {
            this.name = name;
            this.info = info;
            this.cwmTable = cwmTable;
            this.schemaName = schemaName;
        }

        public String name() {
            return name;
        }

        public TableInfo info() {
            return info;
        }

        public NamedColumnSet cwmTable() {
            return cwmTable;
        }

        public Optional<String> schemaName() {
            return schemaName;
        }

        public List<BoundColumn> columns() {
            return List.copyOf(columnsByLowerName.values());
        }

        public Optional<BoundColumn> column(String columnName) {
            return Optional.ofNullable(columnsByLowerName.get(columnName.toLowerCase(Locale.ROOT)));
        }

        void addColumn(BoundColumn column) {
            columnsByLowerName.put(column.name().toLowerCase(Locale.ROOT), column);
        }

        /**
         * Schluesselspalte der Tabelle: erste Schluesselspalte des
         * Tabular-{@code TableKey}, sonst erste Spalte des CWM-Primaerschluessels.
         * Grundlage der Kontexttransition (Zeile → Filterkontext).
         */
        public Optional<BoundColumn> keyColumn() {
            if (info != null && info.getKey() != null && !info.getKey().getKeyColumns().isEmpty()) {
                var cwmKeyColumn = info.getKey().getKeyColumns().get(0).getCwmColumn();
                return columnsByLowerName.values().stream()
                        .filter(c -> c.cwmColumn() == cwmKeyColumn)
                        .findFirst();
            }
            if (!(cwmTable instanceof org.eclipse.daanse.cwm.model.cwm.resource.relational.Table t)) {
                return Optional.empty();
            }
            // CWM-Constraints ausschoepfen: PK, dann einspaltig eindeutige
            // Spalte (Unique-Constraint oder unique Index) — via cwm.util
            Optional<BoundColumn> primary = org.eclipse.daanse.cwm.util.resource.relational.Tables
                    .findPrimaryKey(t)
                    .filter(pk -> !pk.getFeature().isEmpty())
                    .flatMap(pk -> columnFor(pk.getFeature().get(0)));
            if (primary.isPresent()) {
                return primary;
            }
            return org.eclipse.daanse.cwm.util.resource.relational.Tables.findSingleColumnUniqueColumns(t)
                    .stream()
                    .flatMap(c -> columnFor(c).stream())
                    .findFirst();
        }

        private Optional<BoundColumn> columnFor(
                org.eclipse.daanse.cwm.model.cwm.objectmodel.core.StructuralFeature feature) {
            return columnsByLowerName.values().stream()
                    .filter(c -> c.cwmColumn() == feature)
                    .findFirst();
        }
    }

    /** Gebundene Spalte. */
    public static final class BoundColumn {
        private final BoundTable table;
        private final String name;
        private final ColumnInfo info;
        private final Column cwmColumn;

        BoundColumn(BoundTable table, String name, ColumnInfo info, Column cwmColumn) {
            this.table = table;
            this.name = name;
            this.info = info;
            this.cwmColumn = cwmColumn;
        }

        public BoundTable table() {
            return table;
        }

        public String name() {
            return name;
        }

        public ColumnInfo info() {
            return info;
        }

        public Column cwmColumn() {
            return cwmColumn;
        }

        /** @return DAX-Schreibweise {@code 'Tabelle'[Spalte]} */
        public String daxName() {
            return table.name() + "[" + name + "]";
        }
    }

    /**
     * Gebundene Beziehung (Many-/From-Seite zu One-/To-Seite,
     * positionsweise gepaarte Spaltenlisten — auch mehrspaltig).
     *
     * @param from       die Many-Seite
     * @param to         die One-Seite
     * @param active     ob die Beziehung aktiv ist
     * @param manyToMany ob die Beziehung *:* ist (publizierbar, aber fuer
     *                   Joins/RELATED nicht nutzbar)
     */
    public record BoundRelationship(List<BoundColumn> from, List<BoundColumn> to, boolean active,
            boolean manyToMany) {
        public BoundRelationship {
            from = List.copyOf(from);
            to = List.copyOf(to);
            if (from.isEmpty() || from.size() != to.size()) {
                throw new IllegalArgumentException("from/to muessen gleich lang und nicht leer sein");
            }
        }

        public BoundTable fromTable() {
            return from.get(0).table();
        }

        public BoundTable toTable() {
            return to.get(0).table();
        }
    }

    private final Map<String, BoundTable> tablesByLowerName = new LinkedHashMap<>();
    private final List<BoundRelationship> relationships = new ArrayList<>();

    void addTable(BoundTable table) {
        tablesByLowerName.put(table.name().toLowerCase(Locale.ROOT), table);
    }

    void addRelationship(BoundRelationship relationship) {
        relationships.add(relationship);
    }

    public List<BoundTable> tables() {
        return List.copyOf(tablesByLowerName.values());
    }

    public List<BoundRelationship> relationships() {
        return List.copyOf(relationships);
    }

    public Optional<BoundTable> table(String tableName) {
        return Optional.ofNullable(tablesByLowerName.get(tableName.toLowerCase(Locale.ROOT)));
    }

    /** @throws DaxEngineException DAXE-BIND-001, wenn unbekannt */
    public BoundTable requireTable(String tableName) {
        return table(tableName).orElseThrow(() -> new DaxEngineException(DaxEngineErrorCodes.BIND_TABLE,
                "Unbekannte Tabelle: '" + tableName + "'"));
    }

    /** @throws DaxEngineException DAXE-BIND-002, wenn unbekannt */
    public BoundColumn requireColumn(String tableName, String columnName) {
        BoundTable table = requireTable(tableName);
        return table.column(columnName).orElseThrow(() -> new DaxEngineException(DaxEngineErrorCodes.BIND_COLUMN,
                "Unbekannte Spalte: " + tableName + "[" + columnName + "]"));
    }

    /**
     * Sucht eine Spalte ohne Tabellenpraefix ueber alle Tabellen.
     *
     * @throws DaxEngineException DAXE-BIND-002 (keine) / DAXE-BIND-010 (mehrere)
     */
    public BoundColumn requireUniqueColumn(String columnName) {
        List<BoundColumn> matches = tablesByLowerName.values().stream()
                .flatMap(t -> t.column(columnName).stream())
                .toList();
        if (matches.isEmpty()) {
            throw new DaxEngineException(DaxEngineErrorCodes.BIND_COLUMN, "Unbekannte Spalte: [" + columnName + "]");
        }
        if (matches.size() > 1) {
            throw new DaxEngineException(DaxEngineErrorCodes.BIND_AMBIGUOUS,
                    "Spaltenname [" + columnName + "] ist mehrdeutig: "
                            + matches.stream().map(BoundColumn::daxName).toList());
        }
        return matches.get(0);
    }

    /**
     * @return die aktive, join-faehige (nicht *:*) Beziehung zwischen den
     *         beiden Tabellen, falls vorhanden
     */
    public Optional<BoundRelationship> activeRelationship(BoundTable from, BoundTable to) {
        return relationships.stream()
                .filter(BoundRelationship::active)
                .filter(r -> !r.manyToMany())
                .filter(r -> r.fromTable() == from && r.toTable() == to)
                .findFirst();
    }
}
