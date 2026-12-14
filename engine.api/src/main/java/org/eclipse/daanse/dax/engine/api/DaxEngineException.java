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

import java.util.Objects;

/**
 * Fehler der DAX-Engine mit stabilem {@link DaxEngineErrorCodes Fehlercode}.
 */
public class DaxEngineException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String code;

    public DaxEngineException(String code, String message) {
        super("[" + code + "] " + message);
        this.code = Objects.requireNonNull(code, "code");
    }

    public DaxEngineException(String code, String message, Throwable cause) {
        super("[" + code + "] " + message, cause);
        this.code = Objects.requireNonNull(code, "code");
    }

    /** @return der stabile Fehlercode ({@code DAXE-*}) */
    public String code() {
        return code;
    }

    public static DaxEngineException unsupportedFunction(String functionName) {
        return new DaxEngineException(DaxEngineErrorCodes.UNSUPPORTED_FUNCTION,
                "Funktion nicht unterstuetzt: " + functionName);
    }

    public static DaxEngineException unsupportedConstruct(String detail) {
        return new DaxEngineException(DaxEngineErrorCodes.UNSUPPORTED_CONSTRUCT,
                "Konstrukt nicht unterstuetzt: " + detail);
    }
}
