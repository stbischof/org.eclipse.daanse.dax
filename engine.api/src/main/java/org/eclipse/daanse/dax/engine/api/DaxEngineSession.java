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
package org.eclipse.daanse.dax.engine.api;

import java.util.List;

import org.eclipse.daanse.cwm.model.cwm.resource.relational.Schema;
import org.eclipse.daanse.cwm.model.cwmx.tabular.TabularModel;
import org.eclipse.daanse.sql.dialect.api.Dialect;
import org.eclipse.daanse.sql.statement.api.exec.StatementExecutor;

/**
 * Metadaten- und Ausfuehrungskontext einer DAX-Anfrage — bewusst ohne
 * olap-/xmla-Typen: die Engine bindet Namen gegen CWM+Tabular und fuehrt
 * das erzeugte SQL ueber den Executor des sql-Repos aus.
 */
public interface DaxEngineSession {

    /** @return die CWM-relationalen Schemas (Tabellen, Spalten, Schluessel) */
    List<Schema> cwmSchemas();

    /**
     * @return das Tabular-Side-Car (Sichtbarkeit, Beziehungen, Kennzahlen,
     *         Standard-Aggregationen)
     */
    TabularModel tabularModel();

    /** @return Executor, ueber den das gerenderte SQL laeuft */
    StatementExecutor executor();

    /** @return SQL-Dialekt der Zieldatenbank */
    Dialect dialect();

    /**
     * Zugriffsfilter auf Tabellenebene (Rollenfilterung): nur Tabellen,
     * deren Name den Filter passiert, werden gebunden — gefilterte Tabellen
     * sind fuer die Anfrage schlicht unbekannt. Standard: alles erlaubt.
     *
     * @return Praedikat ueber dem Tabellennamen
     */
    default java.util.function.Predicate<String> tableFilter() {
        return tableName -> true;
    }

    /**
     * XMLA-Anfrageparameter fuer {@code @Name}-Referenzen in der Anfrage:
     * Schluessel ist der Parametername ohne {@code @}, Wert ein Skalar
     * (Zahl, Text, Wahrheitswert oder Datum/Zeit). Eine {@code @Name}-
     * Referenz ohne passenden Eintrag fuehrt zu
     * {@link DaxEngineErrorCodes#PARAMETER}. Standard: keine Parameter.
     *
     * @return die Parameter der Anfrage
     */
    default java.util.Map<String, Object> parameters() {
        return java.util.Map.of();
    }
}
