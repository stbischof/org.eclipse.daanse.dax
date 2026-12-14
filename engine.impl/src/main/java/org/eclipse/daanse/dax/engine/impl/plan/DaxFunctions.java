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
package org.eclipse.daanse.dax.engine.impl.plan;

import java.util.Locale;
import java.util.Set;

/**
 * The names of the functions of DAX, to tell a function the engine does not bind yet from a name that is no function
 * at all. Names starting with {@code INFO.} are the functions over the server's metadata.
 */
final class DaxFunctions {

    private static final Set<String> NAMES = Set.of(
            // aggregation
            "APPROXIMATEDISTINCTCOUNT", "AVERAGE", "AVERAGEA", "AVERAGEX", "COUNT", "COUNTA", "COUNTAX", "COUNTBLANK",
            "COUNTROWS", "COUNTX", "DISTINCTCOUNT", "DISTINCTCOUNTNOBLANK", "MAX", "MAXA", "MAXX", "MIN", "MINA",
            "MINX", "PRODUCT", "PRODUCTX", "SUM", "SUMX",
            // date and time
            "CALENDAR", "CALENDARAUTO", "DATE", "DATEDIFF", "DATEVALUE", "DAY", "EDATE", "EOMONTH", "HOUR", "MINUTE",
            "MONTH", "NETWORKDAYS", "NOW", "QUARTER", "SECOND", "TIME", "TIMEVALUE", "TODAY", "UTCNOW", "UTCTODAY",
            "WEEKDAY", "WEEKNUM", "YEAR", "YEARFRAC",
            // filter
            "ALL", "ALLCROSSFILTERED", "ALLEXCEPT", "ALLNOBLANKROW", "ALLSELECTED", "CALCULATE", "CALCULATETABLE",
            "EARLIER", "EARLIEST", "FILTER", "INDEX", "KEEPFILTERS", "LOOKUPVALUE", "MATCHBY", "OFFSET", "ORDERBY",
            "PARTITIONBY", "RANK", "REMOVEFILTERS", "ROWNUMBER", "SELECTEDVALUE", "WINDOW", "EVALUATEANDLOG",
            // financial
            "ACCRINT", "ACCRINTM", "AMORDEGRC", "AMORLINC", "COUPDAYBS", "COUPDAYS", "COUPDAYSNC", "COUPNCD",
            "COUPNUM", "COUPPCD", "CUMIPMT", "CUMPRINC", "DB", "DDB", "DISC", "DOLLARDE", "DOLLARFR", "DURATION",
            "EFFECT", "FV", "INTRATE", "IPMT", "ISPMT", "MDURATION", "NOMINAL", "NPER", "ODDFPRICE", "ODDFYIELD",
            "ODDLPRICE", "ODDLYIELD", "PDURATION", "PMT", "PPMT", "PRICE", "PRICEDISC", "PRICEMAT", "PV", "RATE",
            "RECEIVED", "RRI", "SLN", "SYD", "TBILLEQ", "TBILLPRICE", "TBILLYIELD", "VDB", "XIRR", "XNPV", "YIELD",
            "YIELDDISC", "YIELDMAT",
            // information
            "COLUMNSTATISTICS", "CONTAINS", "CONTAINSROW", "CONTAINSSTRING", "CONTAINSSTRINGEXACT", "CUSTOMDATA",
            "HASONEFILTER", "HASONEVALUE", "ISAFTER", "ISBLANK", "ISCROSSFILTERED", "ISEMPTY", "ISERROR", "ISEVEN",
            "ISFILTERED", "ISINSCOPE", "ISLOGICAL", "ISNONTEXT", "ISNUMBER", "ISODD", "ISONORAFTER",
            "ISSELECTEDMEASURE", "ISSUBTOTAL", "ISTEXT", "NONVISUAL", "SELECTEDMEASURE",
            "SELECTEDMEASUREFORMATSTRING", "SELECTEDMEASURENAME", "USERCULTURE", "USERNAME", "USEROBJECTID",
            "USERPRINCIPALNAME",
            // logical
            "AND", "BITAND", "BITLSHIFT", "BITOR", "BITRSHIFT", "BITXOR", "COALESCE", "FALSE", "IF", "IF.EAGER",
            "IFERROR", "NOT", "OR", "SWITCH", "TRUE",
            // mathematical and trigonometric
            "ABS", "ACOS", "ACOSH", "ACOT", "ACOTH", "ASIN", "ASINH", "ATAN", "ATANH", "CEILING", "COMBIN", "COMBINA",
            "CONVERT", "COS", "COSH", "COT", "COTH", "CURRENCY", "DEGREES", "DIVIDE", "EVEN", "EXP", "FACT", "FLOOR",
            "GCD", "INT", "ISO.CEILING", "LCM", "LN", "LOG", "LOG10", "MOD", "MROUND", "ODD", "PI", "POWER",
            "QUOTIENT", "RADIANS", "RAND", "RANDBETWEEN", "ROUND", "ROUNDDOWN", "ROUNDUP", "SIGN", "SIN", "SINH",
            "SQRT", "SQRTPI", "TAN", "TANH", "TRUNC",
            // other
            "BLANK", "ERROR", "TOCSV", "TOJSON",
            // parent and child
            "PATH", "PATHCONTAINS", "PATHITEM", "PATHITEMREVERSE", "PATHLENGTH",
            // relationship
            "CROSSFILTER", "RELATED", "RELATEDTABLE", "USERELATIONSHIP",
            // statistical
            "BETA.DIST", "BETA.INV", "CHISQ.DIST", "CHISQ.DIST.RT", "CHISQ.INV", "CHISQ.INV.RT", "CONFIDENCE.NORM",
            "CONFIDENCE.T", "EXPON.DIST", "GEOMEAN", "GEOMEANX", "LINEST", "LINESTX", "MEDIAN", "MEDIANX",
            "NORM.DIST", "NORM.INV", "NORM.S.DIST", "NORM.S.INV", "PERCENTILE.EXC", "PERCENTILE.INC",
            "PERCENTILEX.EXC", "PERCENTILEX.INC", "POISSON.DIST", "RANK.EQ", "RANKX", "SAMPLE", "STDEV.P", "STDEV.S",
            "STDEVX.P", "STDEVX.S", "T.DIST", "T.DIST.2T", "T.DIST.RT", "T.INV", "T.INV.2T", "VAR.P", "VAR.S",
            "VARX.P", "VARX.S",
            // table manipulation
            "ADDCOLUMNS", "ADDMISSINGITEMS", "CROSSJOIN", "CURRENTGROUP", "DATATABLE", "DETAILROWS", "DISTINCT",
            "EXCEPT", "FILTERS", "GENERATE", "GENERATEALL", "GENERATESERIES", "GROUPBY", "IGNORE", "INTERSECT",
            "NATURALINNERJOIN", "NATURALLEFTOUTERJOIN", "ROLLUP", "ROLLUPADDISSUBTOTAL", "ROLLUPGROUP",
            "ROLLUPISSUBTOTAL", "ROW", "SELECTCOLUMNS", "SUBSTITUTEWITHINDEX", "SUMMARIZE", "SUMMARIZECOLUMNS",
            "TOPN", "TOPNPERLEVEL", "TOPNSKIP", "TREATAS", "UNION", "VALUES",
            // text
            "COMBINEVALUES", "CONCATENATE", "CONCATENATEX", "EXACT", "FIND", "FIXED", "FORMAT", "LEFT", "LEN",
            "LOWER", "MID", "REPLACE", "REPT", "RIGHT", "SEARCH", "SUBSTITUTE", "TRIM", "UNICHAR", "UNICODE", "UPPER",
            "VALUE",
            // time intelligence
            "CLOSINGBALANCEMONTH", "CLOSINGBALANCEQUARTER", "CLOSINGBALANCEYEAR", "DATEADD", "DATESBETWEEN",
            "DATESINPERIOD", "DATESMTD", "DATESQTD", "DATESYTD", "ENDOFMONTH", "ENDOFQUARTER", "ENDOFYEAR",
            "FIRSTDATE", "FIRSTNONBLANK", "FIRSTNONBLANKVALUE", "LASTDATE", "LASTNONBLANK", "LASTNONBLANKVALUE",
            "NEXTDAY", "NEXTMONTH", "NEXTQUARTER", "NEXTYEAR", "OPENINGBALANCEMONTH", "OPENINGBALANCEQUARTER",
            "OPENINGBALANCEYEAR", "PARALLELPERIOD", "PREVIOUSDAY", "PREVIOUSMONTH", "PREVIOUSQUARTER",
            "PREVIOUSYEAR", "SAMEPERIODLASTYEAR", "STARTOFMONTH", "STARTOFQUARTER", "STARTOFYEAR", "TOTALMTD",
            "TOTALQTD", "TOTALYTD");

    private DaxFunctions() {
    }

    /** @return whether a name is a function of DAX, in any case */
    static boolean isFunction(String name) {
        String upper = name.toUpperCase(Locale.ROOT);
        return NAMES.contains(upper) || upper.startsWith("INFO.");
    }
}
