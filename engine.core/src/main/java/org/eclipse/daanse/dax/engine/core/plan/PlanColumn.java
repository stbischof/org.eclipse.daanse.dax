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

import java.sql.Types;
import java.util.Objects;

import org.eclipse.daanse.cwm.model.cwm.resource.relational.SQLSimpleType;
import org.eclipse.daanse.dax.engine.api.DaxColumnDescriptor;
import org.eclipse.daanse.dax.engine.api.DaxColumnDescriptor.ColumnOrigin;
import org.eclipse.daanse.dax.engine.api.DaxColumnDescriptor.ResultType;
import org.eclipse.daanse.dax.engine.core.binder.BoundModel.BoundColumn;

/**
 * Ausgabespalte eines Plan-Knotens.
 *
 * @param name   der DAX-Ausgabename
 * @param type   der Ergebnistyp
 * @param origin die Herkunft
 * @param source die Quellspalte, wenn die Spalte 1:1 aus einer Tabelle
 *               stammt; sonst {@code null}
 */
public record PlanColumn(String name, ResultType type, ColumnOrigin origin, BoundColumn source) {

    public PlanColumn {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(origin, "origin");
    }

    public DaxColumnDescriptor toDescriptor() {
        return new DaxColumnDescriptor(name, type, origin);
    }

    public static PlanColumn ofColumn(BoundColumn column) {
        return new PlanColumn(column.daxName(), resultTypeOf(column),
                new ColumnOrigin.TableColumn(column.table().name(), column.name()), column);
    }

    public static PlanColumn computed(String name, ResultType type) {
        return new PlanColumn(name, type, new ColumnOrigin.Computed(), null);
    }

    public static PlanColumn measure(String name, ResultType type) {
        return new PlanColumn(name, type, new ColumnOrigin.MeasureRef(name), null);
    }

    /** Leitet den Ergebnistyp aus dem CWM-Spaltentyp ab. */
    public static ResultType resultTypeOf(BoundColumn column) {
        if (!(column.cwmColumn().getType() instanceof SQLSimpleType simpleType)) {
            return ResultType.VARIANT;
        }
        int jdbcType = (int) simpleType.getTypeNumber();
        return switch (jdbcType) {
            case Types.TINYINT, Types.SMALLINT, Types.INTEGER, Types.BIGINT -> ResultType.INT64;
            case Types.NUMERIC, Types.DECIMAL -> {
                // Scale 0 mit bekannter Praezision = Ganzzahl (Oracle NUMBER)
                boolean precisionKnown = column.cwmColumn().getLength() > 0
                        || column.cwmColumn().getPrecision() > 0 || simpleType.getNumericPrecision() > 0;
                boolean scaleZero = column.cwmColumn().getScale() == 0 && simpleType.getNumericScale() <= 0;
                yield precisionKnown && scaleZero ? ResultType.INT64 : ResultType.DECIMAL;
            }
            case Types.DOUBLE, Types.FLOAT, Types.REAL -> ResultType.DOUBLE;
            case Types.BOOLEAN, Types.BIT -> ResultType.BOOLEAN;
            case Types.DATE, Types.TIMESTAMP, Types.TIMESTAMP_WITH_TIMEZONE, Types.TIME -> ResultType.DATE_TIME;
            case Types.CHAR, Types.NCHAR, Types.VARCHAR, Types.NVARCHAR, Types.LONGVARCHAR, Types.CLOB ->
                ResultType.STRING;
            default -> ResultType.VARIANT;
        };
    }
}
