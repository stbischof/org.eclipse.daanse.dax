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
/**
 * Implementation of the DAX transform API targeting MDX text.
 * <p>
 * Exported are the pieces other layers may reuse directly: the catalog-backed
 * {@code DaxModelBinder} and its factory, the default tabular name projection
 * (which must stay consistent with the CSDL publication of the model), the
 * MDX identifier quoting utility, and the converter service component. The
 * translation rules themselves live in the private {@code internal} package.
 * </p>
 *
 * @since 1.0
 */
@org.osgi.annotation.bundle.Export
package org.eclipse.daanse.dax.transform.mdx;
