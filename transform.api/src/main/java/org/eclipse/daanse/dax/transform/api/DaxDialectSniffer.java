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
 * Recognizes DAX statements by their first keyword. Lexical only, no parse.
 * <p>
 * A statement is considered DAX when, after skipping whitespace and leading
 * comments ({@code //}, {@code --}, {@code /* ... *}{@code /}), it starts
 * with the keyword {@code EVALUATE} or {@code DEFINE} (case-insensitive,
 * word boundary). No MDX, DMX or SQL statement starts with these words, so
 * false positives are practically impossible; false negatives simply fall
 * through to the MDX path and fail there as they do today.
 * </p>
 */
public final class DaxDialectSniffer {

    private DaxDialectSniffer() {
    }

    public static boolean isDax(String statement) {
        int i = 0;
        int n = statement.length();
        while (i < n) {
            char c = statement.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
            } else if (c == '/' && i + 1 < n && statement.charAt(i + 1) == '/') {
                i = skipToLineEnd(statement, i + 2);
            } else if (c == '-' && i + 1 < n && statement.charAt(i + 1) == '-') {
                i = skipToLineEnd(statement, i + 2);
            } else if (c == '/' && i + 1 < n && statement.charAt(i + 1) == '*') {
                int end = statement.indexOf("*/", i + 2);
                if (end < 0) {
                    // unterminated block comment: not decidable, use the MDX path
                    return false;
                }
                i = end + 2;
            } else {
                break;
            }
        }
        return startsWithKeyword(statement, i, "EVALUATE") || startsWithKeyword(statement, i, "DEFINE");
    }

    private static boolean startsWithKeyword(String s, int at, String kw) {
        int end = at + kw.length();
        return s.regionMatches(true, at, kw, 0, kw.length())
                && (end == s.length() || !Character.isLetterOrDigit(s.charAt(end)));
    }

    private static int skipToLineEnd(String s, int from) {
        int nl = s.indexOf('\n', from);
        return nl < 0 ? s.length() : nl + 1;
    }
}
