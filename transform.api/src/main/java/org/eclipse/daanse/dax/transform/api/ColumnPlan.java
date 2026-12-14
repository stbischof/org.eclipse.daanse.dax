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

/**
 * One column of the tabular DAX result and where its values come from in
 * the multidimensional result of the generated MDX.
 *
 * @param daxName the column name as DAX clients expect it, e.g.
 *     {@code Product[Line]} or {@code [Sales]}
 * @param source where the values come from
 * @param xsdType the XML schema type of the column, e.g. {@code xsd:string}
 */
public record ColumnPlan(String daxName, ColumnSource source, String xsdType) {
}
