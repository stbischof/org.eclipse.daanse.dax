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
package org.eclipse.daanse.dax.transform.mdx.internal;

import org.eclipse.daanse.dax.model.api.expression.BinaryExpression;
import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.model.api.expression.FunctionCall;
import org.eclipse.daanse.dax.model.api.expression.Identifier;
import org.eclipse.daanse.dax.model.api.expression.Literal;
import org.eclipse.daanse.dax.model.api.expression.UnaryExpression;

/**
 * Short textual descriptions of DAX constructs for error messages. The DAX
 * model carries no source offsets, so this is the closest pointer to the
 * offending input.
 */
final class DaxConstructs {

    private DaxConstructs() {
    }

    static String describe(DaxExpression expression) {
        return switch (expression) {
            case FunctionCall call -> call.functionName() + "(...)";
            case Identifier identifier -> identifier.fullName();
            case BinaryExpression binary ->
                describe(binary.left()) + " " + binary.operator().getSymbol() + " " + describe(binary.right());
            case UnaryExpression unary -> unary.operator().getSymbol() + describe(unary.operand());
            case Literal literal -> literal.toString();
            case org.eclipse.daanse.dax.model.api.expression.ParameterReference parameter -> "@" + parameter.name();
            default -> expression.getClass().getSimpleName();
        };
    }
}
