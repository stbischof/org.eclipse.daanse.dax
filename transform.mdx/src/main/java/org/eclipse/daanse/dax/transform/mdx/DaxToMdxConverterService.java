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
package org.eclipse.daanse.dax.transform.mdx;

import org.eclipse.daanse.dax.model.api.DaxStatement;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.eclipse.daanse.dax.parser.api.DaxParserProvider;
import org.eclipse.daanse.dax.transform.api.DaxConversionContext;
import org.eclipse.daanse.dax.transform.api.DaxErrorCodes;
import org.eclipse.daanse.dax.transform.api.DaxToMdxConverter;
import org.eclipse.daanse.dax.transform.api.DaxTransformationResult;
import org.eclipse.daanse.dax.transform.api.DaxUnsupportedException;
import org.eclipse.daanse.dax.transform.mdx.internal.DaxToMdxTransformer;
import org.eclipse.daanse.dax.transform.mdx.internal.TransformContext;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * Stateless converter service: parses DAX via the {@link DaxParserProvider}
 * service and delegates to the internal transformer. Multi-EVALUATE batches
 * parse fine but are rejected by the transformer with
 * {@code DAX-UNSUP-MULTI-EVALUATE}, because one MDX SELECT yields one result
 * table.
 */
@Component(service = DaxToMdxConverter.class)
public class DaxToMdxConverterService implements DaxToMdxConverter {

    @Reference
    private DaxParserProvider parserProvider;

    public DaxToMdxConverterService() {
    }

    public DaxToMdxConverterService(DaxParserProvider parserProvider) {
        this.parserProvider = parserProvider;
    }

    @Override
    public DaxTransformationResult convert(CharSequence dax, DaxConversionContext context) {
        return convert(parse(dax), context);
    }

    @Override
    public DaxTransformationResult convert(DaxStatement statement, DaxConversionContext context) {
        TransformContext transformContext = new TransformContext(context.binder(), context.cubeName(),
                context.parameters());
        return new DaxToMdxTransformer(transformContext).transform(statement);
    }

    @Override
    public java.util.List<DaxTransformationResult> convertBatch(CharSequence dax, DaxConversionContext context) {
        return convertBatch(parse(dax), context);
    }

    @Override
    public java.util.List<DaxTransformationResult> convertBatch(DaxStatement statement,
            DaxConversionContext context) {
        java.util.List<DaxTransformationResult> results = new java.util.ArrayList<>(
                statement.evaluateStatements().size());
        for (org.eclipse.daanse.dax.model.api.EvaluateStatement evaluate : statement.evaluateStatements()) {
            // je EVALUATE eine eigene Konversion (frischer TransformContext);
            // die DEFINE-Klauseln gelten fuer jedes EVALUATE des Batches
            results.add(convert(new SingleEvaluateView(statement.defineClauses(), java.util.List.of(evaluate)),
                    context));
        }
        return java.util.List.copyOf(results);
    }

    private DaxStatement parse(CharSequence dax) {
        try {
            return parserProvider.newParser(dax).parseDaxStatement();
        } catch (DaxParserException e) {
            throw DaxUnsupportedException.of(DaxErrorCodes.UNSUP_STATEMENT, e.getMessage(), null);
        }
    }

    /** Sicht auf ein einzelnes EVALUATE eines Batches, DEFINE-Klauseln geteilt. */
    private record SingleEvaluateView(java.util.List<org.eclipse.daanse.dax.model.api.DefineClause> defineClauses,
            java.util.List<org.eclipse.daanse.dax.model.api.EvaluateStatement> evaluateStatements)
            implements DaxStatement {
    }
}
