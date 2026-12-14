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

/**
 * Optional binder capability: distinguishes fact tables (measures-only
 * "tables") from dimension tables, so table scans over them can be rejected
 * with {@code DAX-UNSUP-FACTTABLE-SCAN} instead of a misleading bind error.
 */
public interface TableIntrospection {

    boolean isFactTable(String tableName);
}
