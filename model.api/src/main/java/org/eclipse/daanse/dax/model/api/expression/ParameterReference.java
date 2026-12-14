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
package org.eclipse.daanse.dax.model.api.expression;

/**
 * A reference to an XMLA query parameter, written {@code @Name} in DAX.
 * <p>
 * Per the DAX specification a parameter reference may appear any place in the
 * syntax where a value is allowed; the parameter values are supplied by the
 * XMLA request that carries the query.
 * </p>
 */
public non-sealed interface ParameterReference extends DaxExpression, StartAtValue {

    /**
     * @return the parameter name, without the leading {@code @}
     */
    String name();
}
