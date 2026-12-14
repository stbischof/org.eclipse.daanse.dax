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
 * API for transforming DAX statements into other query languages.
 * <p>
 * This package defines the DAX dialect sniffer, the converter service
 * contract, the model binder contract that resolves tabular DAX names
 * ({@code 'Table'[Column]}, {@code [Measure]}) against the Daanse OLAP
 * catalog, the transformation result types including the column plan
 * needed to map multidimensional results back to tabular rowsets, and
 * the stable DAX error code catalog ({@code DAX-UNSUP-*},
 * {@code DAX-BIND-*}, {@code DAX-TYPE-*}).
 * </p>
 *
 * @since 1.0
 */
@org.osgi.annotation.bundle.Export
package org.eclipse.daanse.dax.transform.api;
