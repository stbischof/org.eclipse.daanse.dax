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

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DaxDialectSnifferTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "EVALUATE 'Product'",
            "evaluate 'Product'",
            "  \n\t EVALUATE 'Product'",
            "DEFINE MEASURE 'S'[x] = 1 EVALUATE 'S'",
            "// comment\nEVALUATE 'Product'",
            "-- comment\nEVALUATE 'Product'",
            "/* block */ EVALUATE 'Product'",
            "/* multi\nline */\n-- more\nDEFINE VAR x = 1 EVALUATE 'T'",
    })
    void recognizesDax(String statement) {
        assertThat(DaxDialectSniffer.isDax(statement)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT {} ON COLUMNS FROM [Cube]",
            "WITH MEMBER [Measures].[x] AS 1 SELECT {} ON 0 FROM [C]",
            "DRILLTHROUGH SELECT {} ON 0 FROM [C]",
            "EVALUATED x",
            "DEFINED y",
            "/* broken comment EVALUATE",
            "",
            "   ",
    })
    void passesEverythingElseToTheMdxPath(String statement) {
        assertThat(DaxDialectSniffer.isDax(statement)).isFalse();
    }

    @Test
    void keywordAtEndOfInput() {
        assertThat(DaxDialectSniffer.isDax("EVALUATE")).isTrue();
    }
}
