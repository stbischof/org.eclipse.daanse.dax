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
 * One generated {@code WITH MEMBER} definition. Solve orders are staggered
 * (10, 20, ...) in definition order so measure-over-measure definitions
 * evaluate deterministically.
 */
public record WithMemberDef(String measureUniqueName, String expression, int solveOrder) {
}
