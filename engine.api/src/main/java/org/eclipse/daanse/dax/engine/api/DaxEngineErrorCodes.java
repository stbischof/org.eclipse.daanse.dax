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

/**
 * Stabile Fehlercodes der DAX-Engine (Familie {@code DAXE-*}, eigenstaendig
 * gegenueber den {@code DAX-UNSUP-*}-Codes des DAX-&gt;MDX-Pfads).
 * Funktions-Semantik-Referenz: "data analysis expressions - dax -
 * reference.pdf" im Repository-Wurzelverzeichnis.
 */
public final class DaxEngineErrorCodes {

    /** Syntaxfehler des Parsers. */
    public static final String PARSE = "DAXE-PARSE-001";

    /** Unbekannte Tabelle. */
    public static final String BIND_TABLE = "DAXE-BIND-001";
    /** Unbekannte Spalte. */
    public static final String BIND_COLUMN = "DAXE-BIND-002";
    /** Unbekannte Kennzahl. */
    public static final String BIND_MEASURE = "DAXE-BIND-003";
    /** Mehrdeutiger Name. */
    public static final String BIND_AMBIGUOUS = "DAXE-BIND-010";

    /** Unbekannter oder untypbarer XMLA-Parameter ({@code @Name}). */
    public static final String PARAMETER = "DAXE-PARAM-001";

    /** Funktion nicht unterstuetzt (Meldung nennt den Funktionsnamen). */
    public static final String UNSUPPORTED_FUNCTION = "DAXE-UNSUP-001";
    /** Konstrukt/Argumentform nicht unterstuetzt. */
    public static final String UNSUPPORTED_CONSTRUCT = "DAXE-UNSUP-002";

    /** Typkonflikt. */
    public static final String TYPE = "DAXE-TYPE-001";

    /** RELATED ohne nutzbare aktive Beziehung. */
    public static final String RELATIONSHIP = "DAXE-REL-001";

    /** SQL-Ausfuehrungsfehler (gerenderte SQL im Log). */
    public static final String SQL = "DAXE-SQL-001";

    /** Interner Fehler. */
    public static final String INTERNAL = "DAXE-INT-001";

    private DaxEngineErrorCodes() {
    }
}
