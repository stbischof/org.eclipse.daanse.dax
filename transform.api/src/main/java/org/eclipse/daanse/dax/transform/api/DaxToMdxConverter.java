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

import java.util.List;

import org.eclipse.daanse.dax.model.api.DaxStatement;

/**
 * Converts DAX statements into MDX text executable by the Daanse OLAP
 * engine, together with the column plan needed to map the result back into
 * tabular form.
 * <p>
 * Implementations are stateless services; all per-request state travels in
 * the {@link DaxConversionContext}. All methods throw
 * {@link DaxTransformException} subtypes with stable {@code DAX-*} error
 * codes when the statement cannot be bound or translated.
 * </p>
 */
public interface DaxToMdxConverter {

    /**
     * Parses and converts the given DAX text; the query must carry exactly
     * one EVALUATE ({@code DAX-UNSUP-MULTI-EVALUATE} otherwise) - batches go
     * through {@link #convertBatch(CharSequence, DaxConversionContext)}.
     */
    DaxTransformationResult convert(CharSequence dax, DaxConversionContext context);

    /** Converts an already parsed single-EVALUATE DAX statement. */
    DaxTransformationResult convert(DaxStatement statement, DaxConversionContext context);

    /**
     * Parses and converts a query batch: one MDX result per EVALUATE, in
     * query order. The definitions of a leading DEFINE block apply to every
     * EVALUATE (Power BI matrix visuals send such batches).
     *
     * @return one result per EVALUATE; never empty
     */
    List<DaxTransformationResult> convertBatch(CharSequence dax, DaxConversionContext context);

    /** Converts an already parsed DAX statement, one result per EVALUATE. */
    List<DaxTransformationResult> convertBatch(DaxStatement statement, DaxConversionContext context);
}
