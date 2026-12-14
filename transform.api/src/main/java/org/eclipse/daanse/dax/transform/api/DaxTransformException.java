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

import java.util.Optional;

/**
 * Base class for all DAX transformation errors.
 * <p>
 * Every instance carries a stable error code (see {@link DaxErrorCodes})
 * and the textual form of the offending construct. The DAX model carries
 * no source offsets, so {@code construct()} is the closest available
 * pointer to the input.
 * </p>
 */
public abstract class DaxTransformException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String code;
    private final String construct;
    private final String plannedLevel;

    protected DaxTransformException(String code, String construct, String plannedLevel, String message) {
        super(message);
        this.code = code;
        this.construct = construct;
        this.plannedLevel = plannedLevel;
    }

    /** The stable error code, e.g. {@code DAX-UNSUP-RANKX}. */
    public String code() {
        return code;
    }

    /** Textual form of the offending construct (no source offsets available). */
    public String construct() {
        return construct;
    }

    /** The support level at which this construct is planned, e.g. {@code L2}, if any. */
    public Optional<String> plannedLevel() {
        return Optional.ofNullable(plannedLevel);
    }
}
