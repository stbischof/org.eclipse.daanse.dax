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

import java.util.StringJoiner;

/**
 * Quotes MDX identifier segments. Bound catalog objects contribute their
 * {@code getUniqueName()} verbatim; this quoter is only for names that
 * originate from DAX text (filter values, measure names from DEFINE or
 * {@code "name"}/expression pairs, the cube name), so raw DAX text is never
 * concatenated into MDX unescaped.
 */
public final class MdxIdentifierQuoter {

    private MdxIdentifierQuoter() {
    }

    /** Quotes one segment: {@code a]b} becomes {@code [a]]b]}. */
    public static String quote(String segment) {
        return "[" + segment.replace("]", "]]") + "]";
    }

    /** Quotes segments and joins them with dots. */
    public static String quote(String... segments) {
        StringJoiner joiner = new StringJoiner(".");
        for (String segment : segments) {
            joiner.add(quote(segment));
        }
        return joiner.toString();
    }
}
