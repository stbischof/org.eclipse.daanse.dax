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

import org.eclipse.daanse.olap.api.catalog.CatalogReader;
import org.eclipse.daanse.olap.api.element.Cube;

/**
 * Creates {@link DaxModelBinder} instances for a concrete request context.
 * <p>
 * The binder is per-request state (it carries the role-filtered
 * {@link CatalogReader} of the current connection), while the converter is
 * a stateless service. Callers such as the XMLA bridge obtain this factory
 * and the {@link DaxToMdxConverter} as services and need no knowledge of
 * the implementation.
 * </p>
 */
public interface DaxModelBinderFactory {

    /**
     * Creates a binder that resolves names against the given role-filtered
     * catalog reader within the given cube.
     */
    DaxModelBinder create(CatalogReader catalogReader, Cube cube);
}
