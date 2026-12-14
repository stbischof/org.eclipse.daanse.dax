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

/**
 * One measure column of the result: its DAX-facing column name and the MDX
 * measure reference that goes on the COLUMNS axis.
 */
public record MeasureColumn(String daxName, String mdxMeasureRef) {
}
