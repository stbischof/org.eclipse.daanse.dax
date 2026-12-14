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
package org.eclipse.daanse.dax.unparser.api.base;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import org.eclipse.daanse.dax.model.api.DaxStatement;
import org.eclipse.daanse.dax.model.api.DefineClause;
import org.eclipse.daanse.dax.model.api.DefineColumnClause;
import org.eclipse.daanse.dax.model.api.DefineMeasureClause;
import org.eclipse.daanse.dax.model.api.DefineTableClause;
import org.eclipse.daanse.dax.model.api.DefineVarClause;
import org.eclipse.daanse.dax.model.api.EvaluateStatement;
import org.eclipse.daanse.dax.model.api.OrderByItem;
import org.eclipse.daanse.dax.model.api.StartAtClause;
import org.eclipse.daanse.dax.model.api.expression.BinaryExpression;
import org.eclipse.daanse.dax.model.api.expression.BooleanLiteral;
import org.eclipse.daanse.dax.model.api.expression.DateTimeLiteral;
import org.eclipse.daanse.dax.model.api.expression.DaxExpression;
import org.eclipse.daanse.dax.model.api.expression.FunctionCall;
import org.eclipse.daanse.dax.model.api.expression.Identifier;
import org.eclipse.daanse.dax.model.api.expression.LambdaExpression;
import org.eclipse.daanse.dax.model.api.expression.LetExpression;
import org.eclipse.daanse.dax.model.api.expression.Literal;
import org.eclipse.daanse.dax.model.api.expression.NumericLiteral;
import org.eclipse.daanse.dax.model.api.expression.ParameterDeclaration;
import org.eclipse.daanse.dax.model.api.expression.ParameterReference;
import org.eclipse.daanse.dax.model.api.expression.RowConstructor;
import org.eclipse.daanse.dax.model.api.expression.StartAtValue;
import org.eclipse.daanse.dax.model.api.expression.StringLiteral;
import org.eclipse.daanse.dax.model.api.expression.TableConstructor;
import org.eclipse.daanse.dax.model.api.expression.UnaryExpression;
import org.eclipse.daanse.dax.model.api.expression.VariableDeclaration;
import org.eclipse.daanse.dax.unparser.api.UnParser;

/**
 * Template base class for {@link UnParser} implementations.
 * <p>
 * This class contains the complete, exhaustive traversal of the DAX model
 * ({@link DaxStatement} query root, sealed {@link DefineClause} and
 * {@link DaxExpression} hierarchies) implemented with pattern-matching
 * {@code switch} statements, so the compiler enforces that every permitted
 * subtype is handled. It also centralizes DAX lexical concerns:
 * </p>
 * <ul>
 * <li>identifier quoting by the written form of each part: quoted table
 * references as {@code 'table'} (with {@code '} escaped as {@code ''}),
 * bracketed member references as {@code [part]} (with {@code ]} escaped as
 * {@code ]]}), bare names verbatim,</li>
 * <li>string literal escaping ({@code "} as {@code ""}),</li>
 * <li>deterministic date/time literal rendering as
 * {@code dt"yyyy-MM-dd"} or {@code dt"yyyy-MM-dd HH:mm:ss"},</li>
 * <li>precedence-aware minimal parenthesization of nested binary and unary
 * expressions.</li>
 * </ul>
 * <p>
 * Subclasses customize the output through protected hook methods (for
 * example {@link #beforeStatement(StringBuilder)},
 * {@link #beforeDefineClause(StringBuilder, DefineClause)},
 * {@link #orderByItemSeparator()}) or by overriding the protected
 * {@code append*} rendering methods. The rendering methods receive an
 * optional {@code context} string describing the surrounding construct that
 * decorating implementations may use for generated comments; it may be
 * {@code null}.
 * </p>
 * <p>
 * Note: names of {@code DEFINE} clauses ({@code MEASURE}, {@code TABLE},
 * {@code VAR}) are stored pre-rendered in the model and are emitted verbatim.
 * </p>
 */
public abstract class AbstractUnParser implements UnParser {

    private static final DateTimeFormatter DATE_ONLY_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT);
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss",
            Locale.ROOT);

    @Override
    public final String unparseDaxStatement(DaxStatement daxStatement) {
        StringBuilder sb = new StringBuilder();
        beforeStatement(sb);
        boolean needsSeparator = false;
        if (!daxStatement.defineClauses().isEmpty()) {
            unparseDefineBlock(sb, daxStatement.defineClauses());
            needsSeparator = true;
        }
        for (EvaluateStatement evaluate : daxStatement.evaluateStatements()) {
            if (needsSeparator) {
                sb.append('\n');
            }
            unparseEvaluateStatement(sb, evaluate);
            needsSeparator = true;
        }
        return sb.toString();
    }

    /**
     * Hook invoked before the statement is rendered. Implementations may
     * reset internal state or emit a header. The default does nothing.
     *
     * @param sb the output buffer
     */
    protected void beforeStatement(StringBuilder sb) {
        // no-op by default
    }

    /**
     * Renders the {@code DEFINE} block. The default lays out each clause on
     * its own line indented by four spaces.
     *
     * @param sb      the output buffer
     * @param clauses the clauses of the block; never empty
     */
    protected void unparseDefineBlock(StringBuilder sb, List<DefineClause> clauses) {
        sb.append("DEFINE");
        for (DefineClause clause : clauses) {
            sb.append("\n    ");
            unparseDefineClause(sb, clause);
        }
    }

    /**
     * Renders a single {@code DEFINE} clause; dispatch is exhaustive over the
     * sealed {@link DefineClause} hierarchy.
     *
     * @param sb     the output buffer
     * @param clause the clause to render
     */
    protected final void unparseDefineClause(StringBuilder sb, DefineClause clause) {
        beforeDefineClause(sb, clause);
        switch (clause) {
            case DefineMeasureClause mc -> {
                sb.append("MEASURE ");
                appendTableName(sb, mc.tableName());
                appendBracketSegment(sb, mc.measureName());
                sb.append(" = ");
                unparseExpression(sb, mc.expression(), "measure calculation");
            }
            case DefineTableClause tc -> {
                sb.append("TABLE ").append(tc.name()).append(" = ");
                unparseExpression(sb, tc.expression(), "table expression");
            }
            case DefineColumnClause cc -> {
                sb.append("COLUMN ");
                appendTableName(sb, cc.tableName());
                appendBracketSegment(sb, cc.columnName());
                sb.append(" = ");
                unparseExpression(sb, cc.expression(), "column calculation");
            }
            case DefineVarClause vc -> {
                sb.append("VAR ").append(vc.name()).append(" = ");
                unparseExpression(sb, vc.expression(), "variable value");
            }
        }
    }

    /**
     * Hook invoked before each {@code DEFINE} clause body (for example to
     * emit a comment). The default does nothing.
     *
     * @param sb     the output buffer
     * @param clause the clause about to be rendered
     */
    protected void beforeDefineClause(StringBuilder sb, DefineClause clause) {
        // no-op by default
    }

    /**
     * Renders an {@code EVALUATE} statement including the optional
     * {@code ORDER BY} clause (with its optional {@code START AT}
     * sub-clause).
     *
     * @param sb the output buffer
     * @param es the statement to render
     */
    protected void unparseEvaluateStatement(StringBuilder sb, EvaluateStatement es) {
        sb.append("EVALUATE ");
        unparseExpression(sb, es.tableExpression(), "table to evaluate");
        appendOrderByClause(sb, es);
    }

    /**
     * Appends the {@code ORDER BY} clause of the given statement (including
     * its {@code START AT} sub-clause), if present.
     *
     * @param sb the output buffer
     * @param es the surrounding statement
     */
    protected final void appendOrderByClause(StringBuilder sb, EvaluateStatement es) {
        es.orderByClause().ifPresent(orderBy -> {
            beforeOrderByClause(sb);
            sb.append("ORDER BY ");
            sb.append(orderBy.orderByItems().stream()
                    .map(this::unparseOrderByItem)
                    .collect(Collectors.joining(orderByItemSeparator())));
            orderBy.startAtClause().ifPresent(startAt -> appendStartAtClause(sb, startAt));
        });
    }

    /**
     * Hook invoked before the {@code ORDER BY} keyword. The default starts a
     * new line.
     *
     * @param sb the output buffer
     */
    protected void beforeOrderByClause(StringBuilder sb) {
        sb.append('\n');
    }

    /**
     * @return the separator between {@code ORDER BY} items; defaults to
     *         {@code ", "}
     */
    protected String orderByItemSeparator() {
        return ", ";
    }

    /**
     * Appends a {@code START AT} sub-clause with its comma-separated values.
     *
     * @param sb      the output buffer
     * @param startAt the clause to render
     */
    protected final void appendStartAtClause(StringBuilder sb, StartAtClause startAt) {
        beforeStartAtClause(sb, startAt);
        sb.append("START AT ");
        List<StartAtValue> values = startAt.values();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            appendStartAtValue(sb, values.get(i));
        }
    }

    /**
     * Renders a single {@code START AT} value; dispatch is exhaustive over
     * the sealed {@link StartAtValue} hierarchy.
     *
     * @param sb    the output buffer
     * @param value the value to render
     */
    protected void appendStartAtValue(StringBuilder sb, StartAtValue value) {
        switch (value) {
            case Literal literal -> unparseExpression(sb, literal, null);
            case ParameterReference parameter -> appendParameterReference(sb, parameter, null);
        }
    }

    /**
     * Hook invoked before the {@code START AT} keyword. The default starts a
     * new line.
     *
     * @param sb      the output buffer
     * @param startAt the clause about to be rendered
     */
    protected void beforeStartAtClause(StringBuilder sb, StartAtClause startAt) {
        sb.append('\n');
    }

    /**
     * Renders a single {@code ORDER BY} item.
     *
     * @param item the item to render
     * @return the rendered item
     */
    protected final String unparseOrderByItem(OrderByItem item) {
        StringBuilder sb = new StringBuilder();
        unparseExpression(sb, item.expression(), null);

        item.sortDirection().ifPresent(
                dir -> sb.append(' ').append(dir == OrderByItem.SortDirection.ASC ? "ASC" : "DESC"));

        return sb.toString();
    }

    /**
     * Renders an expression; dispatch is exhaustive over the sealed
     * {@link DaxExpression} hierarchy (including the sealed {@link Literal}
     * sub-hierarchy), so adding a new permitted subtype causes a compile
     * error here instead of silent data loss.
     *
     * @param sb      the output buffer
     * @param expr    the expression to render
     * @param context optional description of the surrounding construct for
     *                decorating implementations; may be {@code null}
     */
    protected final void unparseExpression(StringBuilder sb, DaxExpression expr, String context) {
        switch (expr) {
            case NumericLiteral nl -> appendNumericLiteral(sb, nl, context);
            case StringLiteral sl -> appendStringLiteral(sb, sl, context);
            case BooleanLiteral bl -> appendBooleanLiteral(sb, bl, context);
            case DateTimeLiteral dtl -> appendDateTimeLiteral(sb, dtl, context);
            case Identifier id -> appendIdentifier(sb, id, context);
            case FunctionCall fc -> appendFunctionCall(sb, fc, context);
            case BinaryExpression be -> appendBinaryExpression(sb, be, context);
            case UnaryExpression ue -> appendUnaryExpression(sb, ue, context);
            case LetExpression le -> appendLetExpression(sb, le, context);
            case LambdaExpression le -> appendLambdaExpression(sb, le, context);
            case TableConstructor tc -> appendTableConstructor(sb, tc, context);
            case ParameterReference pr -> appendParameterReference(sb, pr, context);
        }
    }

    /**
     * Renders an XMLA parameter reference as {@code @Name}.
     *
     * @param sb        the output buffer
     * @param parameter the reference to render
     * @param context   optional context description; may be {@code null}
     */
    protected void appendParameterReference(StringBuilder sb, ParameterReference parameter, String context) {
        sb.append('@').append(parameter.name());
    }

    /**
     * Renders a numeric literal.
     *
     * @param sb      the output buffer
     * @param literal the literal to render
     * @param context optional context description; may be {@code null}
     */
    protected void appendNumericLiteral(StringBuilder sb, NumericLiteral literal, String context) {
        sb.append(literal.value());
    }

    /**
     * Renders a string literal with {@code ""} escaping.
     *
     * @param sb      the output buffer
     * @param literal the literal to render
     * @param context optional context description; may be {@code null}
     */
    protected void appendStringLiteral(StringBuilder sb, StringLiteral literal, String context) {
        sb.append('"').append(escapeStringValue(literal.value())).append('"');
    }

    /**
     * Renders a boolean literal as {@code TRUE} or {@code FALSE}.
     *
     * @param sb      the output buffer
     * @param literal the literal to render
     * @param context optional context description; may be {@code null}
     */
    protected void appendBooleanLiteral(StringBuilder sb, BooleanLiteral literal, String context) {
        sb.append(literal.value() ? "TRUE" : "FALSE");
    }

    /**
     * Renders a date/time literal as a valid DAX literal
     * {@code dt"yyyy-MM-dd"} (when the time part is midnight) or
     * {@code dt"yyyy-MM-dd HH:mm:ss"}.
     *
     * @param sb      the output buffer
     * @param literal the literal to render
     * @param context optional context description; may be {@code null}
     */
    protected void appendDateTimeLiteral(StringBuilder sb, DateTimeLiteral literal, String context) {
        sb.append("dt\"").append(formatDateTime(literal.value())).append('"');
    }

    /**
     * Renders an identifier using the written form of each part: quoted
     * table references as {@code 'table'}, bracketed member references as
     * {@code [part]}, bare names verbatim, dot separators preserved. This
     * keeps a bare table reference {@code 'Sales'} distinguishable from a
     * measure reference {@code [Sales]} - they are semantically different in
     * DAX.
     *
     * @param sb      the output buffer
     * @param id      the identifier to render
     * @param context optional context description; may be {@code null}
     */
    protected void appendIdentifier(StringBuilder sb, Identifier id, String context) {
        boolean first = true;
        for (Identifier.Part part : id.structuredParts()) {
            if (!first && part.dotSeparated()) {
                sb.append('.');
            }
            switch (part.kind()) {
                case TABLE -> appendTableName(sb, part.name());
                case BRACKETED -> appendBracketSegment(sb, part.name());
                case BARE -> sb.append(part.name());
            }
            first = false;
        }
    }

    /**
     * Renders a function call with comma-separated arguments.
     *
     * @param sb      the output buffer
     * @param fc      the function call to render
     * @param context optional context description; may be {@code null}
     */
    protected void appendFunctionCall(StringBuilder sb, FunctionCall fc, String context) {
        sb.append(fc.functionName()).append('(');
        List<DaxExpression> arguments = fc.arguments();
        for (int i = 0; i < arguments.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            unparseExpression(sb, arguments.get(i), null);
        }
        sb.append(')');
    }

    /**
     * Renders a binary expression with precedence-aware minimal
     * parenthesization: an operand is parenthesized only when its precedence
     * is lower than the operator's (or equal, for the right operand of a
     * left-associative operator).
     *
     * @param sb      the output buffer
     * @param be      the expression to render
     * @param context optional context description; may be {@code null}
     */
    protected void appendBinaryExpression(StringBuilder sb, BinaryExpression be, String context) {
        int precedence = precedenceOf(be.operator());
        appendOperand(sb, be.left(), precedence, false);
        sb.append(' ').append(be.operator().getSymbol()).append(' ');
        appendOperand(sb, be.right(), precedence, true);
    }

    /**
     * Renders a unary expression; the operand is parenthesized when it binds
     * looser than the unary operator.
     *
     * @param sb      the output buffer
     * @param ue      the expression to render
     * @param context optional context description; may be {@code null}
     */
    protected void appendUnaryExpression(StringBuilder sb, UnaryExpression ue, String context) {
        sb.append(ue.operator().getSymbol()).append(' ');
        appendOperand(sb, ue.operand(), UNARY_PRECEDENCE, false);
    }

    /**
     * Renders a {@code LET} expression as
     * {@code VAR name = expr ... RETURN expr}.
     *
     * @param sb      the output buffer
     * @param le      the expression to render
     * @param context optional context description; may be {@code null}
     */
    protected void appendLetExpression(StringBuilder sb, LetExpression le, String context) {
        for (VariableDeclaration declaration : le.variableDeclarations()) {
            sb.append("VAR ").append(declaration.name()).append(" = ");
            unparseExpression(sb, declaration.expression(), null);
            sb.append('\n');
        }
        sb.append("RETURN ");
        unparseExpression(sb, le.returnExpression(), null);
    }

    /**
     * Renders a lambda expression as {@code (p1, p2 : TYPE) => body}.
     *
     * @param sb      the output buffer
     * @param le      the expression to render
     * @param context optional context description; may be {@code null}
     */
    protected void appendLambdaExpression(StringBuilder sb, LambdaExpression le, String context) {
        sb.append('(');
        List<ParameterDeclaration> parameters = le.parameters();
        for (int i = 0; i < parameters.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            ParameterDeclaration parameter = parameters.get(i);
            sb.append(parameter.name());
            parameter.typeName().ifPresent(type -> sb.append(" : ").append(type));
        }
        sb.append(") => ");
        unparseExpression(sb, le.body(), null);
    }

    /**
     * Renders a table constructor as {@code {row, row}}; multi-column rows
     * are rendered as {@code (a, b)}, single-column rows as the bare value.
     *
     * @param sb      the output buffer
     * @param tc      the constructor to render
     * @param context optional context description; may be {@code null}
     */
    protected void appendTableConstructor(StringBuilder sb, TableConstructor tc, String context) {
        sb.append('{');
        List<RowConstructor> rows = tc.rows();
        for (int i = 0; i < rows.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            appendRowConstructor(sb, rows.get(i));
        }
        sb.append('}');
    }

    /**
     * Renders a single row of a table constructor.
     *
     * @param sb  the output buffer
     * @param row the row to render
     */
    protected void appendRowConstructor(StringBuilder sb, RowConstructor row) {
        List<DaxExpression> columns = row.columns();
        if (columns.size() == 1) {
            unparseExpression(sb, columns.get(0), null);
            return;
        }
        sb.append('(');
        for (int i = 0; i < columns.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            unparseExpression(sb, columns.get(i), null);
        }
        sb.append(')');
    }

    // ------------------------------------------------------------------
    // Central quoting and formatting helpers
    // ------------------------------------------------------------------

    /**
     * Appends a bracketed identifier segment, escaping {@code ]} as
     * {@code ]]}.
     *
     * @param sb   the output buffer
     * @param part the raw segment text
     */
    protected final void appendBracketSegment(StringBuilder sb, String part) {
        sb.append('[').append(part.replace("]", "]]")).append(']');
    }

    /**
     * Appends a quoted table name, escaping {@code '} as {@code ''}.
     *
     * @param sb   the output buffer
     * @param name the raw table name
     */
    protected final void appendTableName(StringBuilder sb, String name) {
        sb.append('\'').append(name.replace("'", "''")).append('\'');
    }

    /**
     * Escapes a string literal value ({@code "} as {@code ""}).
     *
     * @param value the raw value
     * @return the escaped value
     */
    protected static String escapeStringValue(String value) {
        return value.replace("\"", "\"\"");
    }

    /**
     * Formats a date/time value deterministically as {@code yyyy-MM-dd} when
     * the time part is midnight, otherwise {@code yyyy-MM-dd HH:mm:ss}. A
     * literal written {@code dt"2024-01-15 00:00:00"} therefore intentionally
     * normalizes to {@code dt"2024-01-15"} - the same DAX value.
     *
     * @param value the value to format
     * @return the formatted text
     */
    protected static String formatDateTime(LocalDateTime value) {
        if (LocalTime.MIDNIGHT.equals(value.toLocalTime())) {
            return DATE_ONLY_FORMAT.format(value);
        }
        return DATE_TIME_FORMAT.format(value);
    }

    // ------------------------------------------------------------------
    // Precedence handling
    // ------------------------------------------------------------------

    /** Precedence of {@code VAR ... RETURN} and lambda bodies: always parenthesized inside operators. */
    private static final int LOWEST_PRECEDENCE = 0;
    /** Precedence of unary {@code +}, {@code -} and {@code NOT}. */
    private static final int UNARY_PRECEDENCE = 7;
    /** Precedence of literals, identifiers, function calls and table constructors. */
    private static final int PRIMARY_PRECEDENCE = 9;

    private void appendOperand(StringBuilder sb, DaxExpression operand, int parentPrecedence, boolean rightOperand) {
        int operandPrecedence = precedenceOf(operand);
        boolean needsParentheses = operandPrecedence < parentPrecedence
                || (rightOperand && operandPrecedence == parentPrecedence);
        if (needsParentheses) {
            sb.append('(');
            unparseExpression(sb, operand, null);
            sb.append(')');
        } else {
            unparseExpression(sb, operand, null);
        }
    }

    /**
     * Precedence of a binary operator, keyed by its DAX symbol rather than by
     * the enum constant, so that operators added to
     * {@link BinaryExpression.BinaryOperator} in the future still compile and
     * receive a sane (multiplicative) default.
     *
     * @param operator the operator
     * @return its precedence; higher binds tighter
     */
    protected static int precedenceOf(BinaryExpression.BinaryOperator operator) {
        return switch (operator.getSymbol()) {
            case "||" -> 1;
            case "&&" -> 2;
            case "=", "<>", "<", "<=", ">", ">=", "IN" -> 3;
            case "&" -> 4;
            case "+", "-" -> 5;
            case "*", "/" -> 6;
            case "^" -> 8;
            default -> 6;
        };
    }

    private static int precedenceOf(DaxExpression expr) {
        return switch (expr) {
            case LetExpression le -> LOWEST_PRECEDENCE;
            case LambdaExpression le -> LOWEST_PRECEDENCE;
            case BinaryExpression be -> precedenceOf(be.operator());
            case UnaryExpression ue -> UNARY_PRECEDENCE;
            case Literal l -> PRIMARY_PRECEDENCE;
            case Identifier id -> PRIMARY_PRECEDENCE;
            case FunctionCall fc -> PRIMARY_PRECEDENCE;
            case TableConstructor tc -> PRIMARY_PRECEDENCE;
            case ParameterReference pr -> PRIMARY_PRECEDENCE;
        };
    }
}
