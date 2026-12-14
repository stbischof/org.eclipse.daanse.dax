/*
 * Copyright (c) 2025 Contributors to the Eclipse Foundation.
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
import static org.assertj.core.api.Assertions.fail;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.stream.Stream;

import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.osgi.service.component.annotations.RequireServiceComponentRuntime;

/**
 * Tests parsing of real-world DAX expressions from sample files.
 * These samples come from PyDAXLexer resources and include:
 * - Calculated columns
 * - Measures
 * - Tables
 * - User-defined functions
 */
@RequireServiceComponentRuntime
@EnabledIfSystemProperty(named = "dax.sample.dir", matches = ".+")
class SampleDaxTest {

    /**
     * System property pointing at the directory holding the DAX sample files.
     * The samples are not part of this repository (unknown license), so the tests
     * are skipped when the property is not set or the directory is not available.
     */
    private static final String SAMPLE_DIR_PROPERTY = "dax.sample.dir";

    private static Path sampleDirectory() {
        return Paths.get(System.getProperty(SAMPLE_DIR_PROPERTY));
    }

    /**
     * Makes the absence of the sample files visible as a SKIPPED test, so that a
     * missing sample directory can never be mistaken for a green sample suite.
     */
    @Test
    void testSampleDirectoryAvailable() throws IOException {
        Path samplePath = sampleDirectory();
        Assumptions.assumeTrue(Files.isDirectory(samplePath),
                () -> "DAX sample directory not available: " + samplePath + " (set -D" + SAMPLE_DIR_PROPERTY + "=<dir>)");
        assertThat(provideSampleDaxFiles()).isNotEmpty();
    }

    /**
     * Provides all DAX sample files from the sample directory. When the directory is
     * missing, the test is skipped (never silently green).
     */
    static Stream<Path> provideSampleDaxFiles() throws IOException {
        Path samplePath = sampleDirectory();
        Assumptions.assumeTrue(Files.isDirectory(samplePath),
                () -> "DAX sample directory not available: " + samplePath + " (set -D" + SAMPLE_DIR_PROPERTY + "=<dir>)");
        return Files.list(samplePath)
                .filter(Files::isRegularFile)
                .filter(p -> p.toString().endsWith(".txt"))
                .sorted();
    }

    /**
     * Power BI stores measure expressions with a leading '=' (an Excel formula
     * heritage). That prefix is not part of the DAX expression grammar, so it is
     * stripped before parsing.
     */
    private static String normalize(String daxExpression) {
        String trimmed = daxExpression.stripLeading();
        if (trimmed.startsWith("=")) {
            return trimmed.substring(1);
        }
        return daxExpression;
    }

    /**
     * Provides calculated column sample files.
     */
    static Stream<Path> provideCalculatedColumnFiles() throws IOException {
        return provideSampleDaxFiles()
                .filter(p -> p.getFileName().toString().startsWith("calc_column_"));
    }

    /**
     * Provides measure sample files.
     */
    static Stream<Path> provideMeasureFiles() throws IOException {
        return provideSampleDaxFiles()
                .filter(p -> p.getFileName().toString().startsWith("measure_"));
    }

    /**
     * Provides table sample files.
     */
    static Stream<Path> provideTableFiles() throws IOException {
        return provideSampleDaxFiles()
                .filter(p -> p.getFileName().toString().startsWith("table_"));
    }

    /**
     * Provides user-defined function sample files.
     */
    static Stream<Path> provideUdfFiles() throws IOException {
        return provideSampleDaxFiles()
                .filter(p -> p.getFileName().toString().startsWith("udf_"));
    }

    @ParameterizedTest(name = "{index}: {0}")
    @MethodSource("provideSampleDaxFiles")
    void testParseSampleDaxFile(Path sampleFile ) throws IOException {
        // Read the DAX expression from file
        String daxExpression = normalize(Files.readString(sampleFile));

        // Skip empty files
        if (daxExpression.isBlank()) {
            return;
        }

        try {
            // Try parsing as expression first (most samples are expressions)
            // Expressions include: measures, calculated columns, tables, UDFs
            DaxExpression expr = new DaxParserWrapper(daxExpression).parseExpression();

            // Verify that parsing succeeded
            assertThat(expr)
                .withFailMessage("Failed to parse DAX expression from file: %s", sampleFile.getFileName())
                .isNotNull();

        } catch (DaxParserException e) {
            fail("Parse exception for file %s: %s\nContent:\n%s",
                 sampleFile.getFileName(),
                 e.getMessage(),
                 daxExpression.substring(0, Math.min(500, daxExpression.length())));
        } catch (Exception e) {
            fail("Unexpected exception for file %s: %s\nContent:\n%s",
                 sampleFile.getFileName(),
                 e.getMessage(),
                 daxExpression.substring(0, Math.min(500, daxExpression.length())));
        }
    }

    @ParameterizedTest(name = "{index}: {0}")
    @MethodSource("provideCalculatedColumnFiles")
    void testParseCalculatedColumnFiles(Path sampleFile ) throws IOException {
        String daxExpression = normalize(Files.readString(sampleFile));

        if (daxExpression.isBlank()) {
            return;
        }

        try {
            // Calculated columns are expressions, not complete statements
            DaxExpression expr = new DaxParserWrapper(daxExpression).parseExpression();
            assertThat(expr).isNotNull();
        } catch (DaxParserException e) {
            fail("Failed to parse calculated column from %s: %s", sampleFile.getFileName(), e.getMessage());
        }
    }

    @ParameterizedTest(name = "{index}: {0}")
    @MethodSource("provideMeasureFiles")
    void testParseMeasureFiles(Path sampleFile ) throws IOException {
        String daxExpression = normalize(Files.readString(sampleFile));

        if (daxExpression.isBlank()) {
            return;
        }

        try {
            // Measures are expressions, not complete statements
            DaxExpression expr = new DaxParserWrapper(daxExpression).parseExpression();
            assertThat(expr).isNotNull();
        } catch (DaxParserException e) {
            fail("Failed to parse measure from %s: %s", sampleFile.getFileName(), e.getMessage());
        }
    }

    @ParameterizedTest(name = "{index}: {0}")
    @MethodSource("provideTableFiles")
    void testParseTableFiles(Path sampleFile ) throws IOException {
        String daxExpression = normalize(Files.readString(sampleFile));

        if (daxExpression.isBlank()) {
            return;
        }

        try {
            // Tables are expressions, not complete statements
            DaxExpression expr = new DaxParserWrapper(daxExpression).parseExpression();
            assertThat(expr).isNotNull();
        } catch (DaxParserException e) {
            fail("Failed to parse table from %s: %s", sampleFile.getFileName(), e.getMessage());
        }
    }

    @ParameterizedTest(name = "{index}: {0}")
    @MethodSource("provideUdfFiles")
    void testParseUdfFiles(Path sampleFile ) throws IOException {
        String daxExpression = normalize(Files.readString(sampleFile));

        if (daxExpression.isBlank()) {
            return;
        }

        try {
            // UDFs are lambda expressions, not complete statements
            DaxExpression expr = new DaxParserWrapper(daxExpression).parseExpression();
            assertThat(expr).isNotNull();
        } catch (DaxParserException e) {
            fail("Failed to parse UDF from %s: %s", sampleFile.getFileName(), e.getMessage());
        }
    }
}
