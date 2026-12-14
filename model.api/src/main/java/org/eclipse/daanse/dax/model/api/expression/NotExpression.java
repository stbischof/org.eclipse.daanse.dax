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
package org.eclipse.daanse.dax.model.api.expression;

/**
 * The negation of a truth value, {@code NOT [Done]} or {@code NOT([Done])}. It binds looser than a comparison and
 * tighter than {@code &&}: {@code NOT [A] = 1} is {@code NOT ([A] = 1)}.
 */
public non-sealed interface NotExpression extends DaxExpression {

    /** @return the expression negated */
    DaxExpression operand();
}
