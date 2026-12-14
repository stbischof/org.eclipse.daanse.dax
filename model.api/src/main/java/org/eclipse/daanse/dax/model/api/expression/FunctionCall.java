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

import java.util.List;

/**
 * A DAX function call, e.g. {@code SUM(Sales[Amount])}.
 * <p>
 * Function names are not restricted to a fixed list; any identifier can be
 * used as a function name.
 * </p>
 */
public non-sealed interface FunctionCall extends DaxExpression {

    /**
     * @return the name of the called function
     */
    String functionName();

    /**
     * @return the argument expressions, in source order (possibly empty)
     */
    List<DaxExpression> arguments();
}
