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
package org.eclipse.daanse.dax.transform.api;

/**
 * Stable DAX transformation error codes.
 * <p>
 * Three families: {@code DAX-UNSUP-*} marks constructs that were recognized
 * but cannot (yet) be translated, {@code DAX-BIND-*} marks failed name
 * resolution against the catalog, {@code DAX-TYPE-*} marks type errors.
 * Function-specific rejection codes are derived dynamically as
 * {@code DAX-UNSUP-<FUNCTION>}; this class lists the static codes.
 * </p>
 */
public final class DaxErrorCodes {

    private DaxErrorCodes() {
    }

    public static final String UNSUP_PREFIX = "DAX-UNSUP-";
    public static final String BIND_PREFIX = "DAX-BIND-";
    public static final String TYPE_PREFIX = "DAX-TYPE-";

    // --- DAX-UNSUP-*: recognized, not translatable (at this level) ---
    public static final String UNSUP_STATEMENT = "DAX-UNSUP-STATEMENT";
    public static final String UNSUP_MULTI_EVALUATE = "DAX-UNSUP-MULTI-EVALUATE";
    public static final String UNSUP_FACTTABLE_SCAN = "DAX-UNSUP-FACTTABLE-SCAN";
    public static final String UNSUP_MULTIHIERARCHY_SCAN = "DAX-UNSUP-MULTIHIERARCHY-SCAN";
    public static final String UNSUP_UNBOUNDED_SCAN = "DAX-UNSUP-UNBOUNDED-SCAN";
    public static final String UNSUP_IGNORE = "DAX-UNSUP-IGNORE";
    public static final String UNSUP_STARTAT = "DAX-UNSUP-STARTAT";
    public static final String UNSUP_VAR_IN_CALCULATE = "DAX-UNSUP-VAR-IN-CALCULATE";
    public static final String UNSUP_TABLEVAR = "DAX-UNSUP-TABLEVAR";
    public static final String UNSUP_KEEPFILTERS = "DAX-UNSUP-KEEPFILTERS";
    public static final String UNSUP_CALCULATE_FILTER = "DAX-UNSUP-CALCULATE-FILTER";
    public static final String UNSUP_ROWITERATION = "DAX-UNSUP-ROWITERATION";
    public static final String UNSUP_CONTEXTTRANSITION = "DAX-UNSUP-CONTEXTTRANSITION";
    public static final String UNSUP_TABLEVALUES = "DAX-UNSUP-TABLEVALUES";
    public static final String UNSUP_ROLLUPADDISSUBTOTAL = "DAX-UNSUP-ROLLUPADDISSUBTOTAL";
    public static final String UNSUP_FISCALYEAR = "DAX-UNSUP-FISCALYEAR";
    public static final String UNSUP_TIMEINTEL = "DAX-UNSUP-TIMEINTEL";
    public static final String UNSUP_ITERATOR = "DAX-UNSUP-ITERATOR";
    public static final String UNSUP_TREATAS = "DAX-UNSUP-TREATAS";
    public static final String UNSUP_USERELATIONSHIP = "DAX-UNSUP-USERELATIONSHIP";
    public static final String UNSUP_CROSSFILTER = "DAX-UNSUP-CROSSFILTER";
    public static final String UNSUP_GENERATE = "DAX-UNSUP-GENERATE";
    public static final String UNSUP_RANKX = "DAX-UNSUP-RANKX";
    public static final String UNSUP_LAMBDA = "DAX-UNSUP-LAMBDA";
    public static final String UNSUP_DEFINE_TABLE = "DAX-UNSUP-DEFINE-TABLE";
    public static final String UNSUP_DEFINE_COLUMN = "DAX-UNSUP-DEFINE-COLUMN";
    public static final String UNSUP_INLINE_TABLE = "DAX-UNSUP-INLINE-TABLE";
    public static final String UNSUP_MULTISET = "DAX-UNSUP-MULTISET";
    public static final String UNSUP_LEVEL = "DAX-UNSUP-LEVEL";

    // --- DAX-BIND-*: name resolution failed (client fault) ---
    public static final String BIND_TABLE = "DAX-BIND-TABLE";
    public static final String BIND_COLUMN = "DAX-BIND-COLUMN";
    public static final String BIND_MEASURE = "DAX-BIND-MEASURE";
    public static final String BIND_AMBIGUOUS = "DAX-BIND-AMBIGUOUS";
    public static final String BIND_VARIANT = "DAX-BIND-VARIANT";
    public static final String BIND_TIMEDIM = "DAX-BIND-TIMEDIM";
    public static final String BIND_MEASURE_TABLE = "DAX-BIND-MEASURE-TABLE";
    /** {@code @Name}-Referenz ohne gebundenen XMLA-Parameter oder mit untypbarem Wert. */
    public static final String BIND_PARAMETER = "DAX-BIND-PARAMETER";

    // --- DAX-TYPE-*: type errors ---
    public static final String TYPE_FILTER = "DAX-TYPE-FILTER";
    public static final String TYPE_PREDICATE = "DAX-TYPE-PREDICATE";
    public static final String TYPE_CURRENCY = "DAX-TYPE-CURRENCY";
    public static final String TYPE_DATETIME = "DAX-TYPE-DATETIME";
    public static final String TYPE_TABLE_EXPECTED = "DAX-TYPE-TABLE-EXPECTED";
    public static final String TYPE_ARGCOUNT = "DAX-TYPE-ARGCOUNT";
}
