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

/**
 * Beantwortet eine DAX-Anfrage (EVALUATE, optional DEFINE MEASURE) gegen die
 * relationalen Daten der Session.
 *
 * <p>
 * Nicht unterstuetzte Konstrukte werden deterministisch mit einer
 * {@link DaxEngineException} und stabilem {@link DaxEngineErrorCodes
 * Fehlercode} abgelehnt — nie still falsch beantwortet.
 * </p>
 */
public interface DaxQueryEngine {

    /**
     * Fuehrt eine Anfrage mit genau einem {@code EVALUATE} aus.
     *
     * @param daxText die DAX-Anfrage als Text
     * @param session Metadaten- und Ausfuehrungskontext
     * @return das Ergebnis als Zeilenmenge mit Spalten-Deskriptoren
     * @throws DaxEngineException bei Syntax-, Bindungs-, Typ- oder
     *                            Ausfuehrungsfehlern, fuer nicht
     *                            unterstuetzte Konstrukte sowie fuer
     *                            Anfragen mit mehr als einem EVALUATE
     */
    DaxEngineResult executeQuery(String daxText, DaxEngineSession session);

    /**
     * Fuehrt einen Anfrage-Batch aus: je {@code EVALUATE} ein Ergebnis, in
     * Anfrage-Reihenfolge. Die Definitionen eines vorangestellten
     * {@code DEFINE}-Blocks gelten fuer alle {@code EVALUATE}-Statements
     * (Power-BI-Matrix-Visuals senden solche Batches).
     *
     * @param daxText die DAX-Anfrage als Text
     * @param session Metadaten- und Ausfuehrungskontext
     * @return ein Ergebnis je EVALUATE; nie leer
     * @throws DaxEngineException bei Syntax-, Bindungs-, Typ- oder
     *                            Ausfuehrungsfehlern sowie fuer nicht
     *                            unterstuetzte Konstrukte
     */
    List<DaxEngineResult> executeQueryBatch(String daxText, DaxEngineSession session);
}
