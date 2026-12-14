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

import org.eclipse.daanse.dax.transform.api.DaxModelBinder;
import org.eclipse.daanse.dax.transform.api.DaxModelBinderFactory;
import org.eclipse.daanse.olap.api.catalog.CatalogReader;
import org.eclipse.daanse.olap.api.element.Cube;
import org.osgi.service.component.annotations.Component;

/**
 * Creates {@link CatalogReaderDaxModelBinder} instances with the default
 * tabular name projection.
 */
@Component(service = DaxModelBinderFactory.class)
public class CatalogReaderDaxModelBinderFactory implements DaxModelBinderFactory {

    @Override
    public DaxModelBinder create(CatalogReader catalogReader, Cube cube) {
        return new CatalogReaderDaxModelBinder(catalogReader, cube, new CatalogTabularNameProjection());
    }
}
