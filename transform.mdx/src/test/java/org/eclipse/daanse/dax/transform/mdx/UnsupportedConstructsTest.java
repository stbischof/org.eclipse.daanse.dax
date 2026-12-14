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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.eclipse.daanse.dax.model.api.DaxStatement;
import org.eclipse.daanse.dax.parser.ccc.CCCDaxParserProvider;
import org.eclipse.daanse.dax.transform.api.DaxToMdxConverter;
import org.eclipse.daanse.dax.transform.api.DaxTransformException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Rejection tests: every recognized-but-untranslatable construct faults
 * with its precise {@code DAX-*} code - never with a misleading MDX parse
 * error (doc 04, section 3.17).
 */
class UnsupportedConstructsTest {

    private final SteelWheelsFixture fixture = SteelWheelsFixture.standard();

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {
            "EVALUATE TREATAS({\"EMEA\"}, 'Markets'[Territory]) ; DAX-UNSUP-TREATAS",
            "EVALUATE GENERATE('Product', VALUES('Markets'[Country])) ; DAX-UNSUP-GENERATE",
            "EVALUATE CROSSFILTER('Product', 'Markets', BOTH) ; DAX-UNSUP-CROSSFILTER",
            "EVALUATE { 1, 2 } ; DAX-UNSUP-INLINE-TABLE",
            "EVALUATE VALUES('Product') ; DAX-UNSUP-TABLEVALUES",
            "EVALUATE 'Product' EVALUATE 'Markets' ; DAX-UNSUP-MULTI-EVALUATE",
            "EVALUATE SUMMARIZECOLUMNSX('Markets'[Country]) ; DAX-UNSUP-SUMMARIZECOLUMNSX",
    })
    void rejectedTableConstructs(String dax, String code) {
        assertThatThrownBy(() -> fixture.convert(dax))
                .isInstanceOfSatisfying(DaxTransformException.class,
                        e -> assertThat(e.code()).isEqualTo(code));
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {
            "USERELATIONSHIP('Time'[Years], 'Markets'[Country]) ; DAX-UNSUP-USERELATIONSHIP",
            "CROSSFILTER('Time'[Years], 'Markets'[Country], BOTH) ; DAX-UNSUP-CROSSFILTER",
            "FILTER('Markets', [Sales] > 1) ; DAX-UNSUP-CALCULATE-FILTER",
    })
    void rejectedCalculateFilters(String filter, String code) {
        String dax = """
                DEFINE MEASURE 'Sales'[X] = CALCULATE([Sales], %s)
                EVALUATE SUMMARIZECOLUMNS('Product'[Line], "X", [X])
                """.formatted(filter);
        assertThatThrownBy(() -> fixture.convert(dax))
                .isInstanceOfSatisfying(DaxTransformException.class,
                        e -> assertThat(e.code()).isEqualTo(code));
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {
            "RANKX(ALL('Product'[Line]), [Sales]) ; DAX-UNSUP-RANKX",
            "TREATAS({\"EMEA\"}, 'Markets'[Territory]) ; DAX-UNSUP-TREATAS",
            "MINX('Product', [Sales]) ; DAX-UNSUP-MINX",
    })
    void rejectedScalarFunctions(String expression, String code) {
        String dax = """
                DEFINE MEASURE 'Sales'[X] = %s
                EVALUATE SUMMARIZECOLUMNS('Product'[Line], "X", [X])
                """.formatted(expression);
        assertThatThrownBy(() -> fixture.convert(dax))
                .isInstanceOfSatisfying(DaxTransformException.class,
                        e -> assertThat(e.code()).isEqualTo(code));
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {
            "'Produkt' ; DAX-BIND-TABLE",
            "SUMMARIZECOLUMNS('Product'[Lin]) ; DAX-BIND-COLUMN",
            "SUMMARIZECOLUMNS('Product'[Line], \"S\", [Salse]) ; DAX-BIND-MEASURE",
    })
    void bindErrors(String tableExpression, String code) {
        assertThatThrownBy(() -> fixture.convert("EVALUATE " + tableExpression))
                .isInstanceOfSatisfying(DaxTransformException.class,
                        e -> assertThat(e.code()).isEqualTo(code));
    }

    @org.junit.jupiter.api.Test
    void unparsableStatementFaultsGenerically() {
        assertThatThrownBy(() -> fixture.convert("EVALUATE 'Product' START AT \"SO123\""))
                .isInstanceOfSatisfying(DaxTransformException.class,
                        e -> assertThat(e.code()).isEqualTo("DAX-UNSUP-STATEMENT"));
    }

    /**
     * A DEFINE block may carry several EVALUATE statements (Power BI matrix
     * visuals send that). The parser accepts the batch; one MDX SELECT yields
     * one result table, so the transformer rejects it - on the text path and
     * on the pre-parsed entry point alike.
     */
    @org.junit.jupiter.api.Test
    void severalEvaluatesInOneDefineBlockAreRejectedOnTheTextPath() {
        assertThatThrownBy(() -> fixture.convert(SEVERAL_EVALUATES))
                .isInstanceOfSatisfying(DaxTransformException.class,
                        e -> assertThat(e.code()).isEqualTo("DAX-UNSUP-MULTI-EVALUATE"));
    }

    @org.junit.jupiter.api.Test
    void severalEvaluatesAreAlsoRejectedFromTheParsedModel() throws Exception {
        DaxStatement parsed = new CCCDaxParserProvider().newParser(SEVERAL_EVALUATES).parseDaxStatement();
        assertThat(parsed.evaluateStatements()).hasSize(2);

        DaxToMdxConverter converter = new DaxToMdxConverterService(new CCCDaxParserProvider());
        assertThatThrownBy(() -> converter.convert(parsed, fixture.context()))
                .isInstanceOfSatisfying(DaxTransformException.class, e -> {
                    assertThat(e.code()).isEqualTo("DAX-UNSUP-MULTI-EVALUATE");
                    assertThat(e.construct()).contains("2 EVALUATE");
                });
    }

    private static final String SEVERAL_EVALUATES = """
            DEFINE MEASURE 'Sales'[X] = [Sales] + 1
            EVALUATE SUMMARIZECOLUMNS('Product'[Line], "X", [X])
            EVALUATE SUMMARIZECOLUMNS('Markets'[Country], "X", [X])
            """;
}
