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

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.eclipse.daanse.dax.model.api.DaxStatement;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.eclipse.daanse.dax.parser.ccc.CCCDaxParserProvider;
import org.eclipse.daanse.dax.unparser.api.UnParser;
import org.eclipse.daanse.dax.unparser.api.base.AbstractUnParser;

/**
 * Shared plumbing of the committed DAX statement corpus: file enumeration
 * (deterministically sorted), parsing and a plain unparser.
 * <p>
 * The corpus lives in {@code src/test/resources/corpus}; surefire runs in the
 * module directory, so the files are read straight from the source tree.
 * </p>
 */
final class CorpusSupport {

    static final UnParser UNPARSER = new AbstractUnParser() {
    };

    private CorpusSupport() {
    }

    static Stream<Path> corpusFiles(String tier) {
        Path directory = Path.of("src", "test", "resources", "corpus", tier);
        try (Stream<Path> paths = Files.list(directory)) {
            List<Path> files = paths.filter(path -> path.getFileName().toString().endsWith(".dax")).sorted().toList();
            if (files.isEmpty()) {
                throw new IllegalStateException("corpus directory is empty: " + directory.toAbsolutePath());
            }
            return files.stream();
        } catch (IOException e) {
            throw new UncheckedIOException("cannot list corpus directory " + directory.toAbsolutePath(), e);
        }
    }

    static DaxStatement parse(String dax) throws DaxParserException {
        return new CCCDaxParserProvider().newParser(dax).parseDaxStatement();
    }

    static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read corpus file " + file.toAbsolutePath(), e);
        }
    }
}
