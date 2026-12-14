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
package org.eclipse.daanse.dax.engine.impl;

import java.util.ServiceLoader;

import org.eclipse.daanse.dax.parser.api.DaxParserProvider;

/** The DAX parser of the tests, found through its api as the engine finds it, never made by its class. */
public final class Parsers {

    /** The provider the service loader finds. */
    public static final DaxParserProvider DAX = ServiceLoader.load(DaxParserProvider.class).findFirst()
            .orElseThrow(() -> new IllegalStateException("No DaxParserProvider on the class path"));

    private Parsers() {
    }
}
