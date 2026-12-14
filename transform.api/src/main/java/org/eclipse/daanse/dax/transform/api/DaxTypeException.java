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
 * A DAX expression is type-incompatible with its target, e.g. a string
 * literal filtered against a numeric column. Codes use the
 * {@code DAX-TYPE-*} family.
 */
public class DaxTypeException extends DaxTransformException {

    private static final long serialVersionUID = 1L;

    protected DaxTypeException(String code, String construct, String message) {
        super(code, construct, null, message);
    }

    public static DaxTypeException of(String code, String construct, String detail) {
        return new DaxTypeException(code, construct, code + ": " + detail + ": " + construct);
    }
}
