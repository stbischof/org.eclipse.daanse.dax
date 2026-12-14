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

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.eclipse.daanse.dax.engine.api.DaxEngineErrorCodes;
import org.eclipse.daanse.dax.engine.api.DaxEngineException;
import org.eclipse.daanse.dax.model.api.expression.DaxExpression;

/**
 * Kennzahlen einer Anfrage, case-insensitiv adressierbar: Modell-Kennzahlen
 * aus dem Tabular-Side-Car plus {@code DEFINE MEASURE} der Anfrage
 * (letztere ueberschreiben erstere). Die Ruempfe bleiben ungebundene
 * DAX-Ausdruecke; gebunden wird am Verwendungsort (dort ist der
 * Tabellenkontext bekannt).
 */
public final class MeasureRegistry {

    /**
     * @param name der Kennzahlname (ohne Tabellenpraefix)
     * @param body der ungebundene DAX-Rumpf
     */
    public record MeasureDefinition(String name, DaxExpression body) {
    }

    private final Map<String, MeasureDefinition> byLowerName = new LinkedHashMap<>();

    public void register(String name, DaxExpression body) {
        byLowerName.put(name.toLowerCase(Locale.ROOT), new MeasureDefinition(name, body));
    }

    public Optional<MeasureDefinition> lookup(String name) {
        return Optional.ofNullable(byLowerName.get(name.toLowerCase(Locale.ROOT)));
    }

    /** @throws DaxEngineException DAXE-BIND-003, wenn unbekannt */
    public MeasureDefinition require(String name) {
        return lookup(name).orElseThrow(() -> new DaxEngineException(DaxEngineErrorCodes.BIND_MEASURE,
                "Unbekannte Kennzahl: [" + name + "]"));
    }

    public boolean contains(String name) {
        return byLowerName.containsKey(name.toLowerCase(Locale.ROOT));
    }
}
