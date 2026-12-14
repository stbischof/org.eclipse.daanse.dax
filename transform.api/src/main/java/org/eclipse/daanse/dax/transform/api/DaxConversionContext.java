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

import java.util.Map;
import java.util.Objects;

/**
 * Per-request context of a conversion: the (role-filtered) binder, the name
 * of the cube the generated MDX selects from and the XMLA request parameters
 * for {@code @Name} references (key = parameter name without the {@code @},
 * value = a scalar). An unresolved {@code @Name} reference faults with
 * {@link DaxErrorCodes#BIND_PARAMETER}.
 */
public record DaxConversionContext(DaxModelBinder binder, String cubeName, Map<String, Object> parameters) {

    public DaxConversionContext {
        Objects.requireNonNull(parameters, "parameters must not be null");
        parameters = Map.copyOf(parameters);
    }

    /** Context without XMLA parameters. */
    public DaxConversionContext(DaxModelBinder binder, String cubeName) {
        this(binder, cubeName, Map.of());
    }
}
