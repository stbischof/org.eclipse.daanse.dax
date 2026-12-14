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
 * Represents a LET expression with VAR declarations and RETURN.
 *
 * <pre>
 * Example:
 * VAR x = 10
 * VAR y = 20
 * RETURN x + y
 * </pre>
 */
public non-sealed interface LetExpression extends DaxExpression {

    /**
     * @return the list of variable declarations
     */
    List<VariableDeclaration> variableDeclarations();

    /**
     * @return the return expression
     */
    DaxExpression returnExpression();
}
