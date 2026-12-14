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
package org.eclipse.daanse.dax.transform.mdx.internal;

import org.eclipse.daanse.dax.model.api.expression.BooleanLiteral;
import org.eclipse.daanse.dax.model.api.expression.DateTimeLiteral;
import org.eclipse.daanse.dax.model.api.expression.Literal;
import org.eclipse.daanse.dax.model.api.expression.NumericLiteral;
import org.eclipse.daanse.dax.model.api.expression.StringLiteral;
import org.eclipse.daanse.dax.transform.api.DaxErrorCodes;
import org.eclipse.daanse.dax.transform.api.DaxModelBinder.BoundColumn;
import org.eclipse.daanse.dax.transform.api.DaxTypeException;
import org.eclipse.daanse.sql.model.type.Datatype;

/** Literal helpers shared by filter classification and scalar translation. */
final class Literals {

    private Literals() {
    }

    /** The comparison/lookup value of a filter literal as text. */
    static String text(Literal literal) {
        return switch (literal) {
            case NumericLiteral numeric -> numeric.value().stripTrailingZeros().toPlainString();
            case StringLiteral string -> string.value();
            case BooleanLiteral bool -> String.valueOf(bool.value());
            case DateTimeLiteral dateTime -> throw DaxTypeException.of(DaxErrorCodes.TYPE_DATETIME,
                    String.valueOf(dateTime), "datetime literals are not supported in filters yet");
        };
    }

    /** The literal as an MDX scalar expression. */
    static String mdx(Literal literal) {
        return switch (literal) {
            case NumericLiteral numeric -> numeric.value().stripTrailingZeros().toPlainString();
            case StringLiteral string -> "\"" + string.value().replace("\"", "\"\"") + "\"";
            case BooleanLiteral bool -> bool.value() ? "(1 = 1)" : "(1 = 0)";
            case DateTimeLiteral dateTime -> throw DaxTypeException.of(DaxErrorCodes.TYPE_DATETIME,
                    String.valueOf(dateTime), "datetime literals are not supported yet");
        };
    }

    /** A bound {@code @Name} parameter value as an MDX scalar expression. */
    static String mdxParameterValue(String parameterName, Object value) {
        return switch (value) {
            case java.math.BigDecimal decimal -> decimal.stripTrailingZeros().toPlainString();
            case Number number -> new java.math.BigDecimal(number.toString()).stripTrailingZeros().toPlainString();
            case String string -> "\"" + string.replace("\"", "\"\"") + "\"";
            case Boolean bool -> bool ? "(1 = 1)" : "(1 = 0)";
            default -> throw org.eclipse.daanse.dax.transform.api.DaxBindException
                    .untypableParameter(parameterName, value.getClass().getSimpleName());
        };
    }

    /**
     * Rejects the clearly incompatible pairing: a string literal filtered
     * against a numeric column ({@code DAX-TYPE-FILTER}).
     */
    static void checkFilterType(BoundColumn column, Literal literal) {
        if (literal instanceof StringLiteral string && isNumeric(column.level().getDatatype())) {
            throw DaxTypeException.of(DaxErrorCodes.TYPE_FILTER,
                    "\"" + string.value() + "\"",
                    "string literal filtered against numeric column " + column.mdxUniqueName());
        }
    }

    private static boolean isNumeric(Datatype datatype) {
        if (datatype == null) {
            return false;
        }
        return switch (datatype) {
            case NUMERIC, INTEGER, DECIMAL, FLOAT, REAL, BIGINT, SMALLINT, DOUBLE -> true;
            default -> false;
        };
    }
}
