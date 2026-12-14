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

/**
 * Result of a DAX-to-MDX transformation: the generated MDX text and the
 * plan describing how to map the multidimensional result back into the
 * tabular column layout the DAX client expects.
 */
public record DaxTransformationResult(String mdx, List<ColumnPlan> columnPlans) {
}
