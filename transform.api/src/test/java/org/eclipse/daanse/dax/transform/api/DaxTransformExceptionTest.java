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

import java.util.List;

import org.junit.jupiter.api.Test;

class DaxTransformExceptionTest {

    @Test
    void functionRejectionDerivesItsCode() {
        DaxUnsupportedException e = DaxUnsupportedException.function("RankX");
        assertThat(e.code()).isEqualTo("DAX-UNSUP-RANKX");
        assertThat(e.getMessage()).contains("RankX");
    }

    @Test
    void plannedLevelAppearsInMessage() {
        DaxUnsupportedException e = DaxUnsupportedException.of(DaxErrorCodes.UNSUP_KEEPFILTERS,
                "KEEPFILTERS(...)", "L2");
        assertThat(e.plannedLevel()).contains("L2");
        assertThat(e.getMessage()).contains("planned: L2");
    }

    @Test
    void ambiguousBindListsCandidates() {
        DaxBindException e = DaxBindException.ambiguous("Markets", "Territory",
                List.of("[Markets].[Territory].[Territory]", "[Markets].[Geo].[Territory]"));
        assertThat(e.code()).isEqualTo(DaxErrorCodes.BIND_AMBIGUOUS);
        assertThat(e.getMessage()).contains("[Markets].[Geo].[Territory]");
    }

    @Test
    void bindMessagesUseDaxNotation() {
        assertThat(DaxBindException.unknownColumn("Product", "Lin").getMessage())
                .contains("'Product'[Lin]");
        assertThat(DaxBindException.unknownMeasure("Salse").getMessage()).contains("[Salse]");
    }
}
