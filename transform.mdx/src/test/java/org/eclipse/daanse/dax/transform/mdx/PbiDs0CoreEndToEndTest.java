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
import static org.eclipse.daanse.dax.transform.mdx.SteelWheelsFixture.normalize;

import org.eclipse.daanse.dax.transform.api.DaxTransformationResult;
import org.junit.jupiter.api.Test;

/**
 * The canonical Power BI query shape: a windowed SUMMARIZECOLUMNS behind
 * the {@code __DS0Core}/{@code __DS0PrimaryWindowed} variable chain, with a
 * TREATAS filter, TOPN(501) window and final ORDER BY - all rules composed
 * into a single MDX statement.
 */
class PbiDs0CoreEndToEndTest {

    @Test
    void tableVisualQuery() {
        SteelWheelsFixture fixture = SteelWheelsFixture.standard();
        DaxTransformationResult result = fixture.convert("""
                DEFINE
                  VAR __DS0Core =
                    SUMMARIZECOLUMNS(
                        'Markets'[Country],
                        'Product'[Line],
                        "Sales", [Sales],
                        TREATAS({"EMEA"}, 'Markets'[Territory]))
                  VAR __DS0PrimaryWindowed = TOPN(501, __DS0Core, [Sales], 0)
                EVALUATE __DS0PrimaryWindowed
                ORDER BY [Sales] DESC
                """);
        assertThat(normalize(result.mdx())).isEqualTo(normalize("""
                SELECT
                  { [Measures].[Sales] } ON COLUMNS,
                  Order(
                    TopCount(
                      NonEmpty(
                        Crossjoin(
                          [Markets].[Country].[Country].Members,
                          [Product].[Line].[Line].Members),
                        { [Measures].[Sales] }),
                      501, [Measures].[Sales]),
                    [Measures].[Sales], BDESC)
                  PROPERTIES MEMBER_CAPTION ON ROWS
                FROM [SteelWheelsSales]
                WHERE ( [Markets].[Territory].[EMEA] )
                """));
        assertThat(result.columnPlans()).extracting("daxName")
                .containsExactly("Markets[Country]", "Product[Line]", "[Sales]");
    }

    @Test
    void matrixVisualWithRollup() {
        SteelWheelsFixture fixture = SteelWheelsFixture.standard();
        DaxTransformationResult result = fixture.convert("""
                DEFINE
                  VAR __DS0Core =
                    SUMMARIZECOLUMNS(
                        ROLLUPADDISSUBTOTAL('Markets'[Territory], "IsGrandTotalRowTotal"),
                        "Sales", [Sales])
                  VAR __DS0PrimaryWindowed = TOPN(502, __DS0Core, [IsGrandTotalRowTotal], 0)
                EVALUATE __DS0PrimaryWindowed
                ORDER BY [IsGrandTotalRowTotal] DESC, [Sales] DESC
                """);
        // the subtotal flag is no MDX measure: TOPN over it degrades to the
        // Union order, the Sales criterion still applies
        assertThat(normalize(result.mdx())).contains("Union(");
        assertThat(normalize(result.mdx())).contains(normalize("[Measures].[Sales], BDESC"));
        assertThat(result.columnPlans()).extracting("daxName")
                .containsExactly("Markets[Territory]", "[IsGrandTotalRowTotal]", "[Sales]");
    }

    @org.junit.jupiter.api.Test
    void startAtOverSubtotalFlagIsRejected() {
        // the subtotal flag has no MDX order criterion, so a START AT value
        // on it cannot be expressed as a Filter predicate
        SteelWheelsFixture fixture = SteelWheelsFixture.standard();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> fixture.convert("""
                DEFINE
                  VAR __DS0Core =
                    SUMMARIZECOLUMNS(
                        ROLLUPADDISSUBTOTAL('Markets'[Territory], "IsGrandTotalRowTotal"),
                        "Sales", [Sales])
                EVALUATE __DS0Core
                ORDER BY [IsGrandTotalRowTotal] DESC
                START AT TRUE
                """))
                .isInstanceOfSatisfying(org.eclipse.daanse.dax.transform.api.DaxTransformException.class,
                        e -> assertThat(e.code()).isEqualTo("DAX-UNSUP-STARTAT"));
    }
}
