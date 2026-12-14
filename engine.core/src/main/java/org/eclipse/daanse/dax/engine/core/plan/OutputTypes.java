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
package org.eclipse.daanse.dax.engine.core.plan;

import org.eclipse.daanse.dax.engine.api.DaxColumnDescriptor.ResultType;
import org.eclipse.daanse.dax.engine.core.plan.BoundExpression.Aggregate;
import org.eclipse.daanse.dax.engine.core.plan.BoundExpression.Binary;
import org.eclipse.daanse.dax.engine.core.plan.BoundExpression.Calculate;
import org.eclipse.daanse.dax.engine.core.plan.BoundExpression.Call;
import org.eclipse.daanse.dax.engine.core.plan.BoundExpression.ColumnRef;
import org.eclipse.daanse.dax.engine.core.plan.BoundExpression.Lit;
import org.eclipse.daanse.dax.engine.core.plan.BoundExpression.RelatedColumnRef;

/**
 * Ergebnistyp-Ableitung fuer gebundene Ausdruecke (konservativ; im Zweifel
 * {@link ResultType#VARIANT}).
 */
final class OutputTypes {

    private OutputTypes() {
    }

    static ResultType of(BoundExpression expression) {
        return switch (expression) {
            case ColumnRef ref -> PlanColumn.resultTypeOf(ref.column());
            case RelatedColumnRef ref -> PlanColumn.resultTypeOf(ref.column());
            case Lit lit -> lit.type();
            case Aggregate agg -> switch (agg.kind()) {
                case COUNT, COUNTA, COUNTROWS, DISTINCTCOUNT -> ResultType.INT64;
                case AVERAGE -> ResultType.DOUBLE;
                case SUM, MIN, MAX -> agg.column() != null ? PlanColumn.resultTypeOf(agg.column())
                        : ResultType.VARIANT;
            };
            case Calculate calc -> of(calc.inner());
            case BoundExpression.MeasureCall call -> of(call.body());
            case BoundExpression.AggregateX aggX -> switch (aggX.kind()) {
                case COUNT, COUNTA, COUNTROWS, DISTINCTCOUNT -> ResultType.INT64;
                case AVERAGE -> ResultType.DOUBLE;
                default -> aggX.row() != null ? of(aggX.row()) : ResultType.VARIANT;
            };
            case BoundExpression.TimeAggregate time -> of(time.inner());
            case Binary binary -> switch (binary.operator()) {
                case EQUAL, NOT_EQUAL, LESS_THAN, LESS_THAN_OR_EQUAL, GREATER_THAN, GREATER_THAN_OR_EQUAL, AND, OR,
                        IN -> ResultType.BOOLEAN;
                case CONCATENATE -> ResultType.STRING;
                default -> ResultType.VARIANT;
            };
            case Call call -> switch (call.function().toUpperCase(java.util.Locale.ROOT)) {
                case "ISBLANK", "NOT" -> ResultType.BOOLEAN;
                case "DIVIDE" -> ResultType.DOUBLE;
                default -> ResultType.VARIANT;
            };
            default -> ResultType.VARIANT;
        };
    }
}
