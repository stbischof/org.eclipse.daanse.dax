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
package org.eclipse.daanse.dax.parser.ccc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.ServiceLoader;
import java.util.stream.Stream;

import org.eclipse.daanse.dax.parser.api.DaxParserProvider;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Every query of the corpus in {@code src/test/resources/corpus} parses: tier 1 the statements a client writes
 * most (EVALUATE, DEFINE, ORDER BY, START AT, VAR), tier 2 the rarer forms (window functions, omitted arguments,
 * comments, literals, precedence).
 */
class TheCorpusOfDaxQueriesParsesTest {

    private static final DaxParserProvider PARSERS = ServiceLoader.load(DaxParserProvider.class).findFirst()
            .orElseThrow();

    static Stream<Path> queries() throws IOException {
        try (Stream<Path> files = Files.walk(Path.of("src", "test", "resources", "corpus"))) {
            List<Path> found = files.filter(f -> f.getFileName().toString().endsWith(".dax")).sorted().toList();
            assertThat(found).as("the corpus").isNotEmpty();
            return found.stream();
        }
    }

    @ParameterizedTest
    @MethodSource("queries")
    void theQueryParses(Path query) throws IOException {
        String dax = Files.readString(query);
        assertThatCode(() -> PARSERS.newParser(dax).parseDaxStatement()).as("%s parses", query.getFileName())
                .doesNotThrowAnyException();
    }
}
