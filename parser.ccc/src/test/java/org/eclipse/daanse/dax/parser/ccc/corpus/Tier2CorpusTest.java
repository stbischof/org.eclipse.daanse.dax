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
package org.eclipse.daanse.dax.parser.ccc.corpus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.nio.file.Path;
import java.util.stream.Stream;

import org.eclipse.daanse.dax.model.api.DaxStatement;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Tier 2 of the committed DAX corpus: advanced constructs (window functions,
 * RANKX ties, TREATAS, multi-row constructors, XMLA parameters, a realistic
 * Power BI matrix batch, ...) that the parser must accept without error and
 * that must survive parse -&gt; unparse -&gt; re-parse. No structural AST
 * assertions here - that is tier 1.
 */
class Tier2CorpusTest {

    static Stream<Path> corpusFiles() {
        return CorpusSupport.corpusFiles("tier2");
    }

    @ParameterizedTest
    @MethodSource("corpusFiles")
    void parsesAndSurvivesUnparseReparse(Path file) throws Exception {
        String dax = CorpusSupport.read(file);

        DaxStatement statement = CorpusSupport.parse(dax);
        assertThat(statement.evaluateStatements()).as("EVALUATE statements of %s", file).isNotEmpty();

        String unparsed = CorpusSupport.UNPARSER.unparseDaxStatement(statement);
        assertThatCode(() -> CorpusSupport.parse(unparsed))
                .as("re-parsing the unparsed form of %s: <%s>", file, unparsed)
                .doesNotThrowAnyException();
    }
}
