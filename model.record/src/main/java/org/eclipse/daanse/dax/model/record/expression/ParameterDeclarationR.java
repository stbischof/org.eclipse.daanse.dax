/*
 * Copyright (c) 2025 Contributors to the Eclipse Foundation.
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
package org.eclipse.daanse.dax.model.record.expression;

import java.util.Objects;
import java.util.Optional;

import org.eclipse.daanse.dax.model.api.expression.ParameterDeclaration;

/**
 * Record implementation of {@link ParameterDeclaration}.
 *
 * @param name the parameter name
 * @param typeName the parameter type name
 */
public record ParameterDeclarationR(
    String name,
    Optional<String> typeName
) implements ParameterDeclaration {

    public ParameterDeclarationR {
        Objects.requireNonNull(name, "name must not be null");
        Objects.requireNonNull(typeName, "typeName must not be null");
    }
}
