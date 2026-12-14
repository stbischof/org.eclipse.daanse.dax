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

import java.util.Locale;

/**
 * A DAX construct was recognized but cannot (yet) be translated.
 * Codes use the {@code DAX-UNSUP-*} family.
 */
public class DaxUnsupportedException extends DaxTransformException {

    private static final long serialVersionUID = 1L;

    protected DaxUnsupportedException(String code, String construct, String plannedLevel, String message) {
        super(code, construct, plannedLevel, message);
    }

    public static DaxUnsupportedException of(String code, String construct) {
        return new DaxUnsupportedException(code, construct, null,
                code + ": construct not translatable: " + construct);
    }

    public static DaxUnsupportedException of(String code, String construct, String plannedLevel) {
        return new DaxUnsupportedException(code, construct, plannedLevel,
                code + ": construct not translatable (planned: " + plannedLevel + "): " + construct);
    }

    /** Rejection of a whole function by name, code {@code DAX-UNSUP-<FUNCTION>}. */
    public static DaxUnsupportedException function(String functionName) {
        String code = DaxErrorCodes.UNSUP_PREFIX + functionName.toUpperCase(Locale.ROOT);
        return new DaxUnsupportedException(code, functionName, null,
                code + ": function " + functionName + " is not translatable to MDX");
    }
}
