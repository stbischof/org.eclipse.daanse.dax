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
import static org.eclipse.daanse.dax.transform.mdx.SteelWheelsFixture.normalize;

import java.util.LinkedHashMap;
import java.util.Map;

import org.eclipse.daanse.dax.transform.api.ColumnSource;
import org.eclipse.daanse.dax.transform.api.DaxTransformException;
import org.eclipse.daanse.dax.transform.api.DaxTransformationResult;
import org.eclipse.daanse.olap.api.element.LevelType;
import org.junit.jupiter.api.Test;

/**
 * Golden tests for the L2 rules R-13 (subtotals) and R-14 (basic time
 * intelligence), expected MDX from doc 04 sections 3.13/3.14.
 */
class L2GoldenTest {

    // --- R-13 ---------------------------------------------------------------

    @Test
    void r13RollupBecomesUnionWithAllMemberArm() {
        SteelWheelsFixture fixture = SteelWheelsFixture.standard();
        DaxTransformationResult result = fixture.convert("""
                EVALUATE SUMMARIZECOLUMNS(
                    ROLLUPADDISSUBTOTAL('Markets'[Territory], "IsGrandTotalRowTotal"),
                    'Product'[Line],
                    "Sales", [Sales])
                """);
        assertThat(normalize(result.mdx())).contains(normalize("""
                Union(
                  Crossjoin([Markets].[Territory].[Territory].Members, [Product].[Line].[Line].Members),
                  Crossjoin({ [Markets].[Territory].[All] }, [Product].[Line].[Line].Members))
                """));
        assertThat(result.columnPlans()).extracting("daxName")
                .containsExactly("Markets[Territory]", "Product[Line]", "[IsGrandTotalRowTotal]", "[Sales]");
        assertThat(result.columnPlans().get(2).source()).isEqualTo(new ColumnSource.SubtotalFlag(0));
        assertThat(result.columnPlans().get(2).xsdType()).isEqualTo("xsd:boolean");
    }

    @Test
    void r13OrderByFlagColumnIsCarriedByUnionOrder() {
        SteelWheelsFixture fixture = SteelWheelsFixture.standard();
        DaxTransformationResult result = fixture.convert("""
                EVALUATE SUMMARIZECOLUMNS(
                    ROLLUPADDISSUBTOTAL('Markets'[Territory], "IsGrandTotalRowTotal"),
                    "Sales", [Sales])
                ORDER BY [IsGrandTotalRowTotal] DESC, [Sales] DESC
                """);
        // the flag is no MDX measure: it must not appear as an Order criterion
        assertThat(result.mdx()).doesNotContain("IsGrandTotalRowTotal], BDESC");
        assertThat(normalize(result.mdx())).contains(normalize("[Measures].[Sales], BDESC"));
    }

    @Test
    void r13TwoDifferentFlagsRejected() {
        SteelWheelsFixture fixture = SteelWheelsFixture.standard();
        assertThatThrownBy(() -> fixture.convert("""
                EVALUATE SUMMARIZECOLUMNS(
                    ROLLUPADDISSUBTOTAL('Markets'[Territory], "T1"),
                    ROLLUPADDISSUBTOTAL('Product'[Line], "T2"),
                    "Sales", [Sales])
                """))
                .isInstanceOfSatisfying(DaxTransformException.class,
                        e -> assertThat(e.code()).isEqualTo("DAX-UNSUP-ROLLUPADDISSUBTOTAL"));
    }

    // --- R-14 ---------------------------------------------------------------

    private SteelWheelsFixture timeFixture() {
        SteelWheelsFixture fixture = new SteelWheelsFixture();
        fixture.attributeDimension("Product", "Line");
        Map<String, LevelType> levels = new LinkedHashMap<>();
        levels.put("Years", LevelType.TIME_YEARS);
        levels.put("Quarters", LevelType.TIME_QUARTERS);
        levels.put("Months", LevelType.TIME_MONTHS);
        levels.put("Date", LevelType.TIME_DAYS);
        fixture.drillTimeDimension("Time", levels);
        fixture.measure("Sales");
        return fixture;
    }

    @Test
    void r14TotalYtdBecomesPeriodsToDate() {
        DaxTransformationResult result = timeFixture().convert("""
                DEFINE MEASURE 'Sales'[Sales YTD] = TOTALYTD([Sales], 'Time'[Date])
                EVALUATE SUMMARIZECOLUMNS('Product'[Line], "YTD", [Sales YTD])
                """);
        assertThat(normalize(result.mdx())).contains(normalize("""
                MEMBER [Measures].[Sales YTD] AS
                    Aggregate(
                      PeriodsToDate([Time].[Years], [Time].CurrentMember),
                      [Measures].[Sales])
                """));
    }

    @Test
    void r14SamePeriodLastYearBecomesParallelPeriod() {
        DaxTransformationResult result = timeFixture().convert("""
                DEFINE MEASURE 'Sales'[PY] = CALCULATE([Sales], SAMEPERIODLASTYEAR('Time'[Date]))
                EVALUATE SUMMARIZECOLUMNS('Product'[Line], "PY", [PY])
                """);
        assertThat(normalize(result.mdx())).contains(normalize(
                "Aggregate(ParallelPeriod([Time].[Years], 1, [Time].CurrentMember), [Measures].[Sales])"));
    }

    @Test
    void r14DateAddMinusOneYear() {
        DaxTransformationResult result = timeFixture().convert("""
                DEFINE MEASURE 'Sales'[PY] = CALCULATE([Sales], DATEADD('Time'[Date], -1, YEAR))
                EVALUATE SUMMARIZECOLUMNS('Product'[Line], "PY", [PY])
                """);
        assertThat(normalize(result.mdx())).contains(normalize(
                "Aggregate(ParallelPeriod([Time].[Years], 1, [Time].CurrentMember), [Measures].[Sales])"));
    }

    @Test
    void r14NonTimeColumnRejected() {
        SteelWheelsFixture fixture = timeFixture();
        assertThatThrownBy(() -> fixture.convert("""
                DEFINE MEASURE 'Sales'[X] = TOTALYTD([Sales], 'Product'[Line])
                EVALUATE SUMMARIZECOLUMNS('Product'[Line], "X", [X])
                """))
                .isInstanceOfSatisfying(DaxTransformException.class,
                        e -> assertThat(e.code()).isEqualTo("DAX-BIND-TIMEDIM"));
    }

    @Test
    void r14FiscalYearRejected() {
        assertThatThrownBy(() -> timeFixture().convert("""
                DEFINE MEASURE 'Sales'[X] = TOTALYTD([Sales], 'Time'[Date], "06-30")
                EVALUATE SUMMARIZECOLUMNS('Product'[Line], "X", [X])
                """))
                .isInstanceOfSatisfying(DaxTransformException.class,
                        e -> assertThat(e.code()).isEqualTo("DAX-UNSUP-FISCALYEAR"));
    }

    @Test
    void r14OtherTimeIntelligenceRejected() {
        assertThatThrownBy(() -> timeFixture().convert("""
                DEFINE MEASURE 'Sales'[X] = CALCULATE([Sales], DATESINPERIOD('Time'[Date], 1, -1, YEAR))
                EVALUATE SUMMARIZECOLUMNS('Product'[Line], "X", [X])
                """))
                .isInstanceOfSatisfying(DaxTransformException.class,
                        e -> assertThat(e.code()).isEqualTo("DAX-UNSUP-TIMEINTEL"));
    }
}
