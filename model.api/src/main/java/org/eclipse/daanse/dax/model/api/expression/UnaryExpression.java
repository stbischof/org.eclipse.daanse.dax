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
 * A unary prefix expression, e.g. {@code -[Amount]} or {@code NOT [Flag]}.
 */
public non-sealed interface UnaryExpression extends DaxExpression {

    /**
     * @return the unary operator
     */
    UnaryOperator operator();

    /**
     * @return the operand expression
     */
    DaxExpression operand();

    /**
     * The unary prefix operators of DAX.
     */
    enum UnaryOperator {
        PLUS("+"), MINUS("-"), NOT("NOT");

        private final String symbol;

        UnaryOperator(String symbol) {
            this.symbol = symbol;
        }

        public String getSymbol() {
            return symbol;
        }
    }
}
