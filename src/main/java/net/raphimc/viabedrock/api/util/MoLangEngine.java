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
import java.util.List;
import java.util.Map;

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
        return MoLangParser.parse(expression).stream().map(MoLangEngine::bindComparisons).toList();
    }

    public static List<Expression> parse(final Reader reader) throws IOException {
        final StringBuilder source = new StringBuilder();
        final char[] buffer = new char[1024];
        int length;
        while ((length = reader.read(buffer)) != -1) {
            source.append(buffer, 0, length);
        }
        return parse(source.toString());
    }

    private static Expression bindComparisons(final Expression expression) {
        if (expression instanceof BinaryExpression binary) {
            final Expression left = bindComparisons(binary.left());
            final Expression right = bindComparisons(binary.right());
            if (binary.op() == BinaryExpression.Op.EQ || binary.op() == BinaryExpression.Op.NEQ) {
                final Expression equality = new CallExpression(new IdentifierExpression("viabedrock_equal"), List.of(left, right));
                return binary.op() == BinaryExpression.Op.EQ ? equality : new UnaryExpression(UnaryExpression.Op.LOGICAL_NEGATION, equality);
            }
            return new BinaryExpression(binary.op(), left, right);
        } else if (expression instanceof UnaryExpression unary) {
            return new UnaryExpression(unary.op(), bindComparisons(unary.expression()));
        } else if (expression instanceof TernaryConditionalExpression ternary) {
            return new TernaryConditionalExpression(bindComparisons(ternary.condition()), bindComparisons(ternary.trueExpression()), bindComparisons(ternary.falseExpression()));
        } else if (expression instanceof ExecutionScopeExpression scope) {
            return new ExecutionScopeExpression(scope.expressions().stream().map(child -> bindComparisons(child)).toList());
        } else if (expression instanceof CallExpression call) {
            return new CallExpression(bindComparisons(call.function()), call.arguments().stream().map(child -> bindComparisons(child)).toList());
        } else if (expression instanceof AccessExpression access) {
            return new AccessExpression(bindComparisons(access.object()), access.property());
        } else if (expression instanceof ArrayAccessExpression array) {
            return new ArrayAccessExpression(bindComparisons(array.array()), bindComparisons(array.index()));
        }
        return expression;
    }

    private MoLangEngine() {
    }

}
