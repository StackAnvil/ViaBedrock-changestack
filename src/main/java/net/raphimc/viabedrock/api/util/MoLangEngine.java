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
import org.redlance.mocha.runtime.Scope;
import org.redlance.mocha.runtime.value.MutableObjectBinding;
import org.redlance.mocha.runtime.value.Value;
import org.redlance.mocha.runtime.value.NumberValue;
import org.redlance.mocha.runtime.value.Function;
import org.redlance.mocha.runtime.value.ObjectValue;

import java.io.IOException;
import java.io.Reader;
import java.util.List;
import java.util.HashMap;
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
        return createEvaluation(scope).eval(expressions);
    }

    /** Creates a caller-owned group sharing temporary variables and the VM result slot. */
    public static Evaluation createEvaluation(final Scope scope) {
        return new Evaluation(scope);
    }

    public static List<Expression> parse(final String expression) throws IOException {
        return compile(MoLangParser.parse(expression));
    }

    /** Compiles parsed source after consumer-specific validation and query binding. */
    public static List<Expression> compile(final List<Expression> expressions) throws IOException {
        return MoLangControlFlow.lower(expressions);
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

    private MoLangEngine() {
    }

    /** Caller-owned compiled source. Evaluation state always belongs to the supplied scope. */
    public static final class CompiledExpressions {

        private final Map<String, List<Expression>> expressions = new HashMap<>();

        public Value eval(final Scope scope, final String source) throws IOException {
            List<Expression> compiled = this.expressions.get(source);
            if (compiled == null) {
                compiled = List.copyOf(parse(source));
                this.expressions.put(source, compiled);
            }
            return MoLangEngine.eval(scope, compiled);
        }

        public void runPreAnimation(final Scope scope, final List<String> sources) throws IOException {
            for (String source : sources) {
                this.eval(scope, source);
            }
        }

    }

    public static final class Evaluation {

        private final Scope scope;
        private final MoLangControlFlow.Result result = new MoLangControlFlow.Result();

        private Evaluation(final Scope scope) {
            this.scope = scope.copy();
            if (this.scope.get("math") instanceof ObjectValue math) {
                this.scope.set("math", MoLangMath.extend(math));
            }
            final MutableObjectBinding tempBinding = new MutableObjectBinding();
            this.scope.set("temp", tempBinding);
            this.scope.set("t", tempBinding);
            this.scope.set(MoLangControlFlow.EQUAL, (Function<Object>) (context, arguments) -> {
                final Value left = arguments.next().eval();
                final Value right = arguments.next().eval();
                final boolean equal = left != null && right != null && (left.isString() || right.isString()
                    ? left.isString() && right.isString() && left.getAsString().equals(right.getAsString())
                    : left.getAsNumber() == right.getAsNumber());
                return Value.of(equal);
            });
        }

        public Value eval(final String expression) throws IOException {
            return this.eval(parse(expression));
        }

        public Value eval(final List<Expression> expressions) {
            return MoLangControlFlow.evaluate(this.scope.copy(), expressions, this.result);
        }

        public Value eval(final List<Expression> expressions, final float current) {
            this.scope.set("this", NumberValue.of(current));
            return this.eval(expressions);
        }

    }

}
