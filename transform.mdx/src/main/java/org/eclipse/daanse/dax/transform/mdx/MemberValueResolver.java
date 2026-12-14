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

import java.util.Optional;

import org.eclipse.daanse.dax.transform.api.DaxModelBinder;
import org.eclipse.daanse.olap.api.element.Member;

/**
 * Resolves a DAX filter literal to a member of a bound column's level.
 * <p>
 * An unresolvable value is not an error: DAX filtering on a value that does
 * not exist simply yields an empty result, so the transformer substitutes an
 * empty set. Implemented by the catalog-backed binder; test fakes implement
 * it alongside {@link DaxModelBinder}.
 * </p>
 */
public interface MemberValueResolver {

    Optional<Member> lookupMemberByValue(DaxModelBinder.BoundColumn column, String value);
}
