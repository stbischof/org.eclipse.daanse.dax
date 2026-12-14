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
package org.eclipse.daanse.dax.unparser.simple;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import org.eclipse.daanse.dax.model.api.DaxStatement;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.eclipse.daanse.dax.parser.api.DaxParserProvider;
import org.eclipse.daanse.dax.parser.ccc.CCCDaxParserProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Round-trip test: parse -&gt; unparse -&gt; parse -&gt; unparse.
 * <p>
 * The unparsed text must parse again, and the second unparse must be identical
 * to the first one (fixpoint). The first unparse may normalize the input (for
 * example quoting), so the fixpoint is asserted on the unparsed form, not on
 * the original DAX text.
 * </p>
 */
class RoundTripTest {

    private final SimpleUnparser unparser = new SimpleUnparser();

    /**
     * The CCC parser lives in a package that the parser.ccc bundle does not
     * export; this is a plain surefire test, and {@code tests.bnd} keeps the
     * parser packages out of the OSGi test fragment's imports.
     */
    private final DaxParserProvider parserProvider = new CCCDaxParserProvider();

    private DaxStatement parse(String dax) throws DaxParserException {
        return parserProvider.newParser(dax).parseDaxStatement();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            // plain table reference
            "EVALUATE 'Sales'",
            // bare table reference (stays bare, never bracketed)
            "EVALUATE Sales",
            // function call with a qualified column
            "EVALUATE SUM('Sales'[Amount])",
            // nested function calls with a boolean condition
            "EVALUATE FILTER('Sales', 'Sales'[Amount] > 100 && 'Sales'[Region] <> \"north\")",
            // arithmetic precedence
            "EVALUATE 1 + 2 * 3 - 4 / 2",
            // string literal with embedded quotes
            "EVALUATE \"He said \"\"hi\"\"\"",
            // date/time literals
            "EVALUATE dt\"2024-01-15\"",
            "EVALUATE dt\"2024-01-15 10:30:05\"",
            // table constructor, single column
            "EVALUATE {1, 2}",
            // table constructor, multi column rows
            "EVALUATE {(1, \"a\"), (2, \"b\")}",
            // VAR ... RETURN (LetExpression)
            "EVALUATE VAR x = 1 VAR y = 2 RETURN [x] + [y]",
            // ORDER BY with START AT value list
            "EVALUATE 'Sales' ORDER BY 'Sales'[Year] DESC, 'Sales'[Region] START AT 2024, \"West\"",
            // START AT with an XMLA parameter
            "EVALUATE 'Sales' ORDER BY 'Sales'[Year] START AT @StartYear",
            // parameter reference inside an expression
            "EVALUATE FILTER('Sales', 'Sales'[Year] = @Year)",
            // several EVALUATE statements without DEFINE
            "EVALUATE 'Sales' EVALUATE 'Product'",
            // DEFINE with MEASURE and VAR clauses, two EVALUATE statements
            "DEFINE MEASURE Sales[Total] = SUM('Sales'[Amount]) VAR threshold = 10"
                    + " EVALUATE FILTER('Sales', 'Sales'[Amount] > 100) ORDER BY 'Sales'[Amount] ASC"
                    + " EVALUATE 'Sales'" })
    void testParseUnparseParseIsFixpoint(String dax) throws Exception {
        DaxStatement first = parse(dax);
        String firstUnparsed = unparser.unparseDaxStatement(first);

        assertThatCode(() -> parse(firstUnparsed))
                .as("re-parsing the unparsed statement <%s>", firstUnparsed)
                .doesNotThrowAnyException();

        String secondUnparsed = unparser.unparseDaxStatement(parse(firstUnparsed));

        assertThat(secondUnparsed)
                .as("unparsing is a fixpoint for <%s>", dax)
                .isEqualTo(firstUnparsed);
    }

    @Test
    void testUnparsedTextOfNestedExpression() throws Exception {
        String dax = "EVALUATE FILTER('Sales', 'Sales'[Amount] > 100 && 'Sales'[Region] <> \"north\")";

        String unparsed = unparser.unparseDaxStatement(parse(dax));

        // no redundant parentheses, quoting preserved by written form ('Sales'
        // stays a quoted table reference), string escaping preserved
        assertThat(unparsed)
                .isEqualTo("EVALUATE FILTER('Sales', 'Sales'[Amount] > 100 && 'Sales'[Region] <> \"north\")");
    }

    @Test
    void testIdentifierWrittenFormsSurviveUnparsing() throws Exception {
        String dax = "EVALUATE UNION(FILTER('Sales', [Total] > 0), FILTER(Sales, 'Sales'[Amount] > 1))";

        String unparsed = unparser.unparseDaxStatement(parse(dax));

        // quoted table 'Sales', measure [Total] and bare table Sales all keep
        // their written form - they are semantically different in DAX
        assertThat(unparsed)
                .isEqualTo("EVALUATE UNION(FILTER('Sales', [Total] > 0), FILTER(Sales, 'Sales'[Amount] > 1))");
    }
}
