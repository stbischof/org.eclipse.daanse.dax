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

import org.junit.jupiter.api.Test;

class MdxIdentifierQuoterTest {

    @Test
    void quotesPlainSegment() {
        assertThat(MdxIdentifierQuoter.quote("Sales")).isEqualTo("[Sales]");
    }

    @Test
    void escapesClosingBracketsAgainstInjection() {
        assertThat(MdxIdentifierQuoter.quote("USA].[x")).isEqualTo("[USA]].[x]");
    }

    @Test
    void joinsSegmentsWithDots() {
        assertThat(MdxIdentifierQuoter.quote("Measures", "Avg Price")).isEqualTo("[Measures].[Avg Price]");
    }
}
