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

import java.util.List;

/**
 * Name resolution against the catalog failed. Codes use the
 * {@code DAX-BIND-*} family and are client faults: the caller sent a name
 * the (role-filtered) model does not know. Objects that are invisible to
 * the current role are reported as unknown, never as forbidden.
 */
public class DaxBindException extends DaxTransformException {

    private static final long serialVersionUID = 1L;

    protected DaxBindException(String code, String construct, String message) {
        super(code, construct, null, message);
    }

    public static DaxBindException unknownTable(String tableName) {
        return new DaxBindException(DaxErrorCodes.BIND_TABLE, quoteTable(tableName),
                "Table " + quoteTable(tableName) + " not found in model");
    }

    public static DaxBindException unknownColumn(String tableName, String columnName) {
        return new DaxBindException(DaxErrorCodes.BIND_COLUMN, ref(tableName, columnName),
                "Column " + ref(tableName, columnName) + " not found");
    }

    public static DaxBindException unknownMeasure(String measureName) {
        return new DaxBindException(DaxErrorCodes.BIND_MEASURE, "[" + measureName + "]",
                "Measure [" + measureName + "] not found");
    }

    public static DaxBindException ambiguous(String tableName, String columnName, List<String> candidates) {
        return new DaxBindException(DaxErrorCodes.BIND_AMBIGUOUS, ref(tableName, columnName),
                "Reference " + ref(tableName, columnName) + " is ambiguous; candidates: "
                        + String.join(", ", candidates));
    }

    public static DaxBindException variantNotSupported(String reference) {
        return new DaxBindException(DaxErrorCodes.BIND_VARIANT, reference,
                "Reference form not supported: " + reference);
    }

    public static DaxBindException unknownParameter(String parameterName) {
        return new DaxBindException(DaxErrorCodes.BIND_PARAMETER, "@" + parameterName,
                "No XMLA parameter bound under the name @" + parameterName);
    }

    public static DaxBindException untypableParameter(String parameterName, String valueType) {
        return new DaxBindException(DaxErrorCodes.BIND_PARAMETER, "@" + parameterName,
                "XMLA parameter @" + parameterName + " carries an unsupported scalar type: " + valueType);
    }

    public static DaxBindException noTimeDimension(String columnReference) {
        return new DaxBindException(DaxErrorCodes.BIND_TIMEDIM, columnReference,
                "Time intelligence requires a time dimension column, but " + columnReference
                        + " is not bound to a time hierarchy");
    }

    private static String quoteTable(String tableName) {
        return "'" + tableName + "'";
    }

    private static String ref(String tableName, String columnName) {
        return quoteTable(tableName) + "[" + columnName + "]";
    }
}
