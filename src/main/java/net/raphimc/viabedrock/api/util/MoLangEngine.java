/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.api.util;

import org.redlance.mocha.parser.MolangParser;
import org.redlance.mocha.parser.ast.Expression;
import org.redlance.mocha.parser.ast.BinaryExpression;
import org.redlance.mocha.parser.ast.CallExpression;
import org.redlance.mocha.parser.ast.IdentifierExpression;
import org.redlance.mocha.parser.ast.UnaryExpression;
import org.redlance.mocha.parser.ast.AccessExpression;
import org.redlance.mocha.parser.ast.ArrayAccessExpression;
import org.redlance.mocha.parser.ast.ExecutionScopeExpression;
import org.redlance.mocha.parser.ast.TernaryConditionalExpression;
import org.redlance.mocha.runtime.ExpressionInterpreter;
import org.redlance.mocha.runtime.Scope;
import org.redlance.mocha.runtime.value.MutableObjectBinding;
import org.redlance.mocha.runtime.value.NumberValue;
import org.redlance.mocha.runtime.value.Value;
import org.redlance.mocha.runtime.value.Function;
import org.redlance.mocha.runtime.value.ObjectValue;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;

@SuppressWarnings("UnstableApiUsage")
public final class MoLangEngine {

    public static void bindPropertyQueries(final MutableObjectBinding queries, final Map<String, Object> properties) {
        queries.set("has_property", (Function<Object>) (context, arguments) -> Value.of(arguments.length() > 0 && properties.containsKey(arguments.next().eval().getAsString())));
        queries.set("property", (Function<Object>) (context, arguments) -> arguments.length() == 0 ? NumberValue.zero() : Value.of(properties.getOrDefault(arguments.next().eval().getAsString(), 0)));
    }

    public static void runPreAnimation(final Scope scope, final List<String> expressions) throws IOException {
        for (String expression : expressions) {
            eval(scope, expression);
        }
    }

    public static Value eval(final Scope scope, final String expression) throws IOException {
        return eval(scope, parse(expression));
    }

    public static Value eval(final Scope scope, final List<Expression> expressions) {
        final Scope localScope = scope.copy();
        if (localScope.get("math") instanceof ObjectValue math) {
            localScope.set("math", MoLangMath.extend(math));
        }
        final MutableObjectBinding tempBinding = new MutableObjectBinding();
        localScope.set("temp", tempBinding);
        localScope.set("t", tempBinding);
        localScope.set("viabedrock_equal", (Function<Object>) (context, arguments) -> {
            final Value left = arguments.next().eval();
            final Value right = arguments.next().eval();
            final boolean equal = left != null && right != null && (left.isString() || right.isString()
                ? left.isString() && right.isString() && left.getAsString().equals(right.getAsString())
                : left.getAsNumber() == right.getAsNumber());
            return Value.of(equal);
        });
        localScope.readOnly(true);

        final ExpressionInterpreter<Void> evaluator = new ExpressionInterpreter<>(null, localScope);
        evaluator.warnOnReflectiveFunctionUsage(false);

        Value lastResult = NumberValue.zero();
        for (Expression expression : expressions) {
            lastResult = expression.visit(evaluator);
            final Value returnValue = evaluator.popReturnValue();
            if (returnValue != null) {
                lastResult = returnValue;
                break;
            }
        }

        return lastResult;
    }

    public static List<Expression> parse(final String expression) throws IOException {
        try (StringReader reader = new StringReader(expression)) {
            return parse(reader);
        }
    }

    public static List<Expression> parse(final Reader reader) throws IOException {
        final StringBuilder source = new StringBuilder();
        final char[] buffer = new char[1024];
        int length;
        while ((length = reader.read(buffer)) != -1) {
            source.append(buffer, 0, length);
        }
        return MolangParser.parser(new StringReader(normalizeAssignments(source.toString()))).parseAll().stream().map(expression -> normalizeOperators(expression, true)).toList();
    }

    /** Preserve Bedrock's lowest-precedence, right-associative assignments when parsing with Mocha. */
    public static String normalizeAssignments(final String expression) {
        final List<Integer> assignments = new ArrayList<>();
        char quote = 0;
        int position = 0;
        while (position < expression.length()) {
            final char current = expression.charAt(position);
            if (quote != 0) {
                if (current == '\\') {
                    position++;
                } else if (current == quote) {
                    quote = 0;
                }
            } else if (current == '\'' || current == '"') {
                quote = current;
            } else if (current == '=' && (position == 0 || "=!<>".indexOf(expression.charAt(position - 1)) < 0)
                && (position + 1 == expression.length() || expression.charAt(position + 1) != '=')) {
                assignments.add(position);
            }
            position++;
        }
        final StringBuilder result = new StringBuilder(expression);
        for (int index = assignments.size() - 1; index >= 0; index--) {
            final int assignment = assignments.get(index);
            final int start = assignmentStart(result, assignment);
            final int end = assignmentEnd(result, assignment + 1);
            result.insert(end, "))");
            result.insert(assignment + 1, '(');
            result.insert(start, '(');
        }
        return result.toString();
    }

    private static int assignmentStart(final CharSequence source, final int assignment) {
        int position = assignment - 1;
        int brackets = 0;
        int parentheses = 0;
        while (position >= 0) {
            final char current = source.charAt(position);
            if (current == ']') {
                brackets++;
            } else if (current == ')') {
                parentheses++;
            } else if (current == '[') {
                brackets--;
            } else if (current == '(') {
                if (parentheses == 0) {
                    break;
                }
                parentheses--;
            } else if (brackets == 0 && parentheses == 0 && ";,{}?:=+-*/!|&<>".indexOf(current) >= 0) {
                break;
            }
            position--;
        }
        return position + 1;
    }

    private static int assignmentEnd(final CharSequence source, final int start) {
        int end = start;
        int parentheses = 0;
        int brackets = 0;
        int braces = 0;
        int ternaries = 0;
        char quote = 0;
        while (end < source.length()) {
            final char current = source.charAt(end);
            if (quote != 0) {
                if (current == '\\') {
                    end++;
                } else if (current == quote) {
                    quote = 0;
                }
            } else if (current == '\'' || current == '"') {
                quote = current;
            } else if (current == '(') {
                parentheses++;
            } else if (current == '[') {
                brackets++;
            } else if (current == '{') {
                braces++;
            } else if (current == ')') {
                if (parentheses == 0) {
                    break;
                }
                parentheses--;
            } else if (current == ']') {
                if (brackets == 0) {
                    break;
                }
                brackets--;
            } else if (current == '}') {
                if (braces == 0) {
                    break;
                }
                braces--;
            } else if (parentheses == 0 && brackets == 0 && braces == 0) {
                if (current == ';' || current == ',') {
                    break;
                } else if (current == '?') {
                    if (end + 1 < source.length() && source.charAt(end + 1) == '?') {
                        end++;
                    } else {
                        ternaries++;
                    }
                } else if (current == ':') {
                    if (ternaries == 0) {
                        break;
                    }
                    ternaries--;
                }
            }
            end++;
        }
        return end;
    }

    /** Correct Mocha's unary/postfix binding before an evaluator adds its own query handling. */
    public static Expression normalizeOperators(final Expression expression) {
        return normalizeOperators(expression, false);
    }

    private static Expression normalizeOperators(final Expression expression, final boolean compareStrings) {
        if (expression instanceof BinaryExpression binary) {
            final Expression left = normalizeOperators(binary.left(), compareStrings);
            final Expression right = normalizeOperators(binary.right(), compareStrings);
            if (compareStrings && (binary.op() == BinaryExpression.Op.EQ || binary.op() == BinaryExpression.Op.NEQ)) {
                final Expression equality = new CallExpression(new IdentifierExpression("viabedrock_equal"), List.of(left, right));
                return binary.op() == BinaryExpression.Op.EQ ? equality : new UnaryExpression(UnaryExpression.Op.LOGICAL_NEGATION, equality);
            }
            return new BinaryExpression(binary.op(), left, right);
        } else if (expression instanceof UnaryExpression unary) {
            return new UnaryExpression(unary.op(), normalizeOperators(unary.expression(), compareStrings));
        } else if (expression instanceof TernaryConditionalExpression ternary) {
            return new TernaryConditionalExpression(normalizeOperators(ternary.condition(), compareStrings), normalizeOperators(ternary.trueExpression(), compareStrings), normalizeOperators(ternary.falseExpression(), compareStrings));
        } else if (expression instanceof ExecutionScopeExpression scope) {
            return new ExecutionScopeExpression(scope.expressions().stream().map(child -> normalizeOperators(child, compareStrings)).toList());
        } else if (expression instanceof CallExpression call) {
            if (call.function() instanceof UnaryExpression unary) {
                return new UnaryExpression(unary.op(), normalizeOperators(new CallExpression(unary.expression(), call.arguments()), compareStrings));
            }
            return new CallExpression(normalizeOperators(call.function(), compareStrings), call.arguments().stream().map(child -> normalizeOperators(child, compareStrings)).toList());
        } else if (expression instanceof AccessExpression access) {
            return new AccessExpression(normalizeOperators(access.object(), compareStrings), access.property());
        } else if (expression instanceof ArrayAccessExpression array) {
            if (array.array() instanceof UnaryExpression unary) {
                return new UnaryExpression(unary.op(), normalizeOperators(new ArrayAccessExpression(unary.expression(), array.index()), compareStrings));
            }
            return new ArrayAccessExpression(normalizeOperators(array.array(), compareStrings), normalizeOperators(array.index(), compareStrings));
        }
        return expression;
    }

    private MoLangEngine() {
    }

}
