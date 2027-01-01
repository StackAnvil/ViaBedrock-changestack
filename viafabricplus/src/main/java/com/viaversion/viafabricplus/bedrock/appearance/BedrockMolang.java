/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2027 RK_01/RaphiMC and contributors
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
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
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.viaversion.viafabricplus.bedrock.appearance;

import net.pistonmaster.stackanvil.molang.QueryContext;

import net.pistonmaster.cubeconverter.molang.runtime.value.MolangColor;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import net.pistonmaster.cubeconverter.molang.MoLangEngine;
import net.pistonmaster.cubeconverter.molang.MoLangMath;
import net.pistonmaster.cubeconverter.molang.MoLangParser;

import net.raphimc.viabedrock.api.model.MolangVariables;
import net.pistonmaster.cubeconverter.molang.runtime.Scope;
import net.pistonmaster.cubeconverter.molang.parser.ast.AccessExpression;
import net.pistonmaster.cubeconverter.molang.parser.ast.ArrayAccessExpression;
import net.pistonmaster.cubeconverter.molang.parser.ast.BinaryExpression;
import net.pistonmaster.cubeconverter.molang.parser.ast.CallExpression;
import net.pistonmaster.cubeconverter.molang.parser.ast.FloatExpression;
import net.pistonmaster.cubeconverter.molang.parser.ast.ExecutionScopeExpression;
import net.pistonmaster.cubeconverter.molang.parser.ast.Expression;
import net.pistonmaster.cubeconverter.molang.parser.ast.IdentifierExpression;
import net.pistonmaster.cubeconverter.molang.parser.ast.StringExpression;
import net.pistonmaster.cubeconverter.molang.parser.ast.StatementExpression;
import net.pistonmaster.cubeconverter.molang.parser.ast.TernaryConditionalExpression;
import net.pistonmaster.cubeconverter.molang.parser.ast.UnaryExpression;
import net.pistonmaster.cubeconverter.molang.runtime.value.Function;
import net.pistonmaster.cubeconverter.molang.runtime.value.MutableObjectBinding;
import net.pistonmaster.cubeconverter.molang.runtime.value.NumberValue;
import net.pistonmaster.cubeconverter.molang.runtime.value.ObjectProperty;
import net.pistonmaster.cubeconverter.molang.runtime.value.ObjectValue;
import net.pistonmaster.cubeconverter.molang.runtime.value.Value;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/** Actor-local variables and frame queries for parsed Molang expressions. */
final class BedrockMolang {

    /** The context entry attachables set while an owner draws them. */
    private static final String OWNING_ENTITY = "owning_entity";
    /** The holder's variables, which owner variable reads use in place of the attachable's own. */
    static final String OWNING_ENTITY_VARIABLES = "owning_entity_variables";
    /** Queries that read this runtime's clocks when a frame does not supply them. */
    private static final Set<String> CLOCK_QUERIES = Set.of("anim_time", "life_time", "delta_time", "spellcolor", "key_frame_lerp_time");
    /*
     * Building the standard scope lowercases every builtin name and extends math. Each particle starts its own
     * runtime, so runtimes copy one prepared scope instead.
     */
    private static final Scope STANDARD = standardScope();
    /** The clocks that particles and emitters write on every frame. */
    static final BedrockMolangVariables.Handle PARTICLE_AGE = BedrockMolangVariables.PARTICLE_AGE;
    static final BedrockMolangVariables.Handle PARTICLE_LIFETIME = BedrockMolangVariables.PARTICLE_LIFETIME;
    static final BedrockMolangVariables.Handle EMITTER_AGE = BedrockMolangVariables.EMITTER_AGE;
    static final BedrockMolangVariables.Handle EMITTER_LIFETIME = BedrockMolangVariables.EMITTER_LIFETIME;
    static final BedrockMolangVariables.Handle PARTICLE_RANDOM_1 = BedrockMolangVariables.PARTICLE_RANDOM_1;
    static final BedrockMolangVariables.Handle PARTICLE_RANDOM_2 = BedrockMolangVariables.PARTICLE_RANDOM_2;
    static final BedrockMolangVariables.Handle PARTICLE_RANDOM_3 = BedrockMolangVariables.PARTICLE_RANDOM_3;
    static final BedrockMolangVariables.Handle PARTICLE_RANDOM_4 = BedrockMolangVariables.PARTICLE_RANDOM_4;

    private final Scope scope = STANDARD.copy();
    private Map<String, ?> queries = Map.of();
    private final QueryContext contextQueries = new QueryContext();
    private final BedrockMolangVariables variables = new BedrockMolangVariables();
    private float time;
    private float elapsed;
    private float delta;
    /** Expose the current segment fraction to keyframe expressions. */
    private float keyFrameLerpTime;
    private MoLangEngine.Evaluation evaluation;
    // Particles evaluate a billboard group every frame, and a new group evaluator copied the scope each time.
    private MoLangEngine.Evaluation group;
    // A fresh evaluator per expression rebuilt its function table, math binding and temporaries every time,
    // which made per-frame actor animation the client's largest allocation source.
    private final MoLangEngine.Evaluation single;
    private final Map<Map<String, ?>, MutableObjectBinding> bindings = new HashMap<>();
    private final Map<Map<String, ?>, MutableObjectBinding> identityBindings = new IdentityHashMap<>();
    private MutableObjectBinding context;
    private Set<String> missingQueries = new HashSet<>();

    BedrockMolang() {
        // Mocha resolves a property on every read, so each query name keeps one bound function.
        final ObjectValue query = new Queries(this);
        this.scope.set("query", query);
        this.scope.set("q", query);
        this.scope.set("variable", this.variables);
        this.scope.set("v", this.variables);
        this.single = MoLangEngine.createReusableEvaluation(this.scope);
    }

    private static Scope standardScope() {
        final Scope scope = new BedrockMolangScope(Scope.standard());
        scope.set("math", MoLangMath.extend((ObjectValue) scope.get("math")));
        return scope;
    }

    private ObjectProperty queryProperty(final String name) {
        return ObjectProperty.property((Function<Object>) (_, arguments) -> {
            final List<Object> values;
            if (arguments.length() == 0) {
                values = List.of();
            } else {
                final Object[] evaluated = new Object[arguments.length()];
                for (int index = 0; index < evaluated.length; index++) {
                    final Value value = arguments.next().eval();
                    evaluated[index] = value != null && value.isString() ? value.getAsString()
                            : value == null ? 0D : value.getAsNumber();
                }
                values = List.of(evaluated);
            }
            final Object supplied = this.query(name);
            if (supplied == null && !CLOCK_QUERIES.contains(name) && !NativeActorFlagQueries.clear(this.queries, name)) {
                this.missingQueries.add(name);
            }
            final Object query = supplied instanceof BedrockActorAnimation.Query function
                    ? (QueryContext.Query) function::evaluate : supplied;
            return Value.of(QueryContext.evaluate(name, query, values, this.time, this.elapsed, this.delta, this.keyFrameLerpTime, MolangColor.ZERO));
        }, true);
    }

    void keyFrameLerpTime(final float fraction) {
        this.keyFrameLerpTime = fraction;
    }

    boolean hasCompleteQueries() {
        return this.missingQueries.isEmpty();
    }

    /** The queries this frame read without a supplied value, sorted for diagnostics. */
    List<String> missingQueries() {
        return this.missingQueries.stream().sorted().toList();
    }

    /** A detached copy of this runtime's variables for scripts that read them as their owner's. */
    Value variablesSnapshot() {
        final BedrockMolangVariables snapshot = new BedrockMolangVariables();
        snapshot.setAllFrom(this.variables);
        return snapshot;
    }

    BedrockMolang copy() {
        final BedrockMolang copy = new BedrockMolang();
        copy.variables.setAllFrom(this.variables);
        copy.queries = Map.copyOf(this.queries);
        copy.missingQueries = this.missingQueries;
        copy.time = this.time;
        copy.elapsed = this.elapsed;
        copy.delta = this.delta;
        return copy;
    }

    void queries(
            final Map<String, ?> queries,
            final float time,
            final float elapsed,
            final float delta) {
        this.useQueries(queries);
        this.time = time;
        this.elapsed = elapsed;
        this.delta = delta;
    }

    void queries(final Map<String, ?> queries) {
        this.useQueries(queries);
    }

    private void useQueries(final Map<String, ?> queries) {
        this.queries = queries;
    }

    private Object query(final String name) {
        return this.contextQueries.resolve(this.queries, name);
    }

    /** Starts an independent query context without discarding pre-effect variables. */
    void resetQueries(final Map<String, ?> queries) {
        this.resetQueries(queries, 0, 0, 0);
    }

    /** A new actor frame owns its admission errors while retaining animation variables and clocks. */
    void resetQueries(final Map<String, ?> queries, final float time, final float elapsed, final float delta) {
        this.queries(queries, time, elapsed, delta);
        this.missingQueries = new HashSet<>();
    }

    void addQueries(final Map<String, ?> queries) {
        this.useQueries(QueryContext.overlay(this.queries, queries));
    }

    /** Advances particle clocks while retaining the captured actor query bindings. */
    void clock(final float time, final float elapsed, final float delta) {
        this.time = time;
        this.elapsed = elapsed;
        this.delta = delta;
    }

    /** Native actor variables hold numbers or strings, such as the trimmed armor texture path. */
    void variables(final Map<String, ?> values) {
        values.forEach((name, value) -> this.variables.setPath(name,
                value instanceof Number number ? NumberValue.of(number.floatValue()) : Value.of(value)));
    }

    void variables(final MolangVariables values) {
        this.variables.apply(values);
    }

    void variable(final String name, final float value) {
        this.variables.set(name, NumberValue.of(value));
    }

    /** The slot of a root variable name, for variables written on every frame. */
    static BedrockMolangVariables.Handle variableHandle(final String name) {
        return BedrockMolangVariables.handle(name);
    }

    void variable(final BedrockMolangVariables.Handle variable, final float value) {
        this.variables.set(variable, value);
    }

    void binding(final String name, final Map<String, ?> values) {
        this.scope.set(name, this.cachedBinding(values, values));
    }

    /**
     * Frames rebind the same geometry, texture, material, array and context maps on every sample. Building a binding
     * lowercases and wraps every entry, so equal maps share one binding. Native Molang cannot write these
     * structs, so a blocked binding behaves like a fresh one.
     */
    private MutableObjectBinding cachedBinding(final Map<String, ?> key, final Map<String, ?> values) {
        // Definition maps are usually the same instance on every frame; hashing their entries is the slow path.
        MutableObjectBinding binding = this.identityBindings.get(key);
        if (binding != null) {
            return binding;
        }
        binding = this.bindings.get(key);
        if (binding == null) {
            binding = new MutableObjectBinding();
            final MutableObjectBinding target = binding;
            values.forEach((name, value) -> target.set(name.toLowerCase(Locale.ROOT), Value.of(value)));
            binding.block();
            if (this.bindings.size() >= 64) {
                this.bindings.clear();
            }
            this.bindings.put(new HashMap<>(key), binding);
        }
        if (this.identityBindings.size() >= 64) {
            this.identityBindings.clear();
        }
        this.identityBindings.put(key, binding);
        return binding;
    }

    void context(final Map<String, ?> values) {
        // A sample switches between the actor's context and each attachable's parent setup context.
        Map<String, ?> owned = values;
        if (values.containsKey(OWNING_ENTITY) && !values.containsKey(OWNING_ENTITY_VARIABLES)) {
            // Parent setup runs in the holder's own runtime, so its owner variables are this runtime's variables.
            final Map<String, Object> withOwner = new HashMap<>(values);
            withOwner.put(OWNING_ENTITY_VARIABLES, this.variables);
            owned = withOwner;
        }
        final MutableObjectBinding binding = this.cachedBinding(owned, owned);
        if (binding == this.context) {
            return;
        }
        this.context = binding;
        this.scope.set("context", binding);
        this.scope.set("c", binding);
    }

    <T> T evaluateGroup(final Supplier<T> expressions) {
        if (this.evaluation != null) {
            return expressions.get();
        }
        if (this.group == null) {
            this.group = MoLangEngine.createGroupEvaluation(this.scope);
        }
        this.group.restart();
        this.evaluation = this.group;
        try {
            return expressions.get();
        } finally {
            this.evaluation = null;
        }
    }

    Value value(final Program program) {
        return program.expressions() == null
                ? NumberValue.of(program.constant())
                : (this.evaluation == null ? this.single : this.evaluation).eval(program.expressions());
    }

    Map<String, Value> saveVariables(final Set<String> names) {
        final Map<String, Value> saved = new HashMap<>();
        for (final String name : names) {
            final ObjectProperty property = this.variables.getProperty(name);
            saved.put(name, property == null ? null : property.value());
        }
        return saved;
    }

    void restoreVariables(final Map<String, Value> saved) {
        saved.forEach(this.variables::set);
    }

    float evaluate(final Program program, final float current) {
        if (program == null) {
            return current;
        }
        if (program.expressions() == null) {
            return program.constant();
        }
        final float value = (this.evaluation == null ? this.single : this.evaluation)
                .number(program.expressions(), current);
        // Native Molang converts bad arithmetic results to zero.
        return Float.isFinite(value) ? value : 0;
    }

    record Program(float constant, List<Expression> expressions) {
        /**
         * Bounds for one actor's combined script lines. The vanilla 1.26.60.5 ender dragon's pre_animation has 176
         * lines and 23,434 characters, so the limits leave room above it while still rejecting runaway packs.
         */
        private static final int MAX_SCRIPT_LENGTH = 65536;
        private static final int MAX_SCRIPT_NODES = 8192;

        static Program parse(final JsonElement json, final float fallback) throws IOException {
            return parse(json, fallback, 4096, 2048);
        }

        static Program script(final JsonElement json) throws IOException {
            if (json == null || !json.isJsonArray()) {
                return parse(json, 0);
            }
            if (json.getAsJsonArray().size() > 256) {
                throw new IOException("Too many actor animation scripts");
            }
            final StringBuilder combined = new StringBuilder();
            for (final JsonElement line : json.getAsJsonArray()) {
                if (!line.isJsonPrimitive()
                        || !line.getAsJsonPrimitive().isString()
                        || combined.length() + line.getAsString().length() > MAX_SCRIPT_LENGTH) {
                    throw new IOException("Invalid actor animation script");
                }
                combined.append(line.getAsString());
            }
            return parse(new JsonPrimitive(combined.toString()), 0, MAX_SCRIPT_LENGTH, MAX_SCRIPT_NODES);
        }

        static Program script(final List<String> lines) throws IOException {
            final JsonArray json = new JsonArray();
            lines.forEach(json::add);
            return script(json);
        }

        private static Program parse(
                final JsonElement json,
                final float fallback,
                final int maxLength,
                final int maxNodes)
                throws IOException {
            if (json == null) {
                return new Program(fallback, null);
            }
            return AnimationInput.parse(json, maxLength, maxNodes);
        }

        static Program compile(final String source, final int maxLength, final int maxNodes) throws IOException {
            if (source.length() > maxLength) {
                throw new IOException("Invalid animation expression");
            }
            try {
                final List<Expression> expressions = MoLangParser.parse(source);
                final Limits limits = new Limits(maxNodes);
                final List<Expression> bounded = new ArrayList<>();
                for (final Expression expression : expressions) {
                    bounded.add(limits.normalize(expression, 0));
                }
                return new Program(0, MoLangEngine.compile(bounded));
            } catch (final RuntimeException e) {
                throw new IOException("Invalid Molang animation expression", e);
            }
        }

    }

    private static final class Limits {
        private int nodes;
        private final int maxNodes;

        private Limits(final int maxNodes) {
            this.maxNodes = maxNodes;
        }

        Expression normalize(final Expression expression, final int depth) throws IOException {
            if (++this.nodes > this.maxNodes || depth > 256) {
                throw new IOException("The animation expression is too complex");
            }
            return switch (expression) {
                case FloatExpression _,
                        StringExpression _,
                        StatementExpression _,
                        IdentifierExpression _ ->
                    expression;
                case AccessExpression value -> {
                    final AccessExpression access =
                            new AccessExpression(
                                    this.normalize(value.object(), depth + 1), value.property());
                    yield query(value) ? new CallExpression(access, List.of()) : access;
                }
                case ArrayAccessExpression value ->
                    new ArrayAccessExpression(
                                this.normalize(value.array(), depth + 1),
                                this.normalize(value.index(), depth + 1));
                case BinaryExpression value -> {
                    final Expression left = this.normalize(value.left(), depth + 1);
                    final Expression right = this.normalize(value.right(), depth + 1);
                    // Attachable frames already carry their owner's queries, so the owner's query is the frame's query.
                    // Without an owner the native arrow yields 0.
                    if (value.op() == BinaryExpression.Op.ARROW && owningEntity(value.left())) {
                        if (ownerQuery(value.right())) {
                            yield new TernaryConditionalExpression(left, right, FloatExpression.ZERO);
                        }
                        final Expression variable = ownerVariable(right);
                        if (variable != null) {
                            yield new TernaryConditionalExpression(left, variable, FloatExpression.ZERO);
                        }
                    }
                    yield new BinaryExpression(value.op(), left, right);
                }
                case UnaryExpression value ->
                    new UnaryExpression(
                                value.op(), this.normalize(value.expression(), depth + 1));
                case TernaryConditionalExpression value ->
                    new TernaryConditionalExpression(
                                this.normalize(value.condition(), depth + 1),
                                this.normalize(value.trueExpression(), depth + 1),
                                this.normalize(value.falseExpression(), depth + 1));
                case ExecutionScopeExpression value -> {
                    final List<Expression> body = new ArrayList<>();
                    for (final Expression child : value.expressions()) {
                        body.add(this.normalize(child, depth + 1));
                    }
                    yield new ExecutionScopeExpression(body);
                }
                case CallExpression value -> {
                    final List<Expression> arguments = new ArrayList<>();
                    for (final Expression argument : value.arguments()) {
                        arguments.add(this.normalize(argument, depth + 1));
                    }
                    final Expression function =
                            value.function() instanceof AccessExpression access && query(access)
                                    ? new AccessExpression(
                                            this.normalize(access.object(), depth + 1),
                                            access.property())
                                    : this.normalize(value.function(), depth + 1);
                    yield new CallExpression(function, arguments);
                }
                default -> throw new IOException("Unsupported Molang expression node");
            };
        }

        private static boolean owningEntity(final Expression expression) {
            return expression instanceof AccessExpression access
                    && access.property().equalsIgnoreCase(OWNING_ENTITY)
                    && access.object() instanceof IdentifierExpression object
                    && (object.name().equalsIgnoreCase("context") || object.name().equalsIgnoreCase("c"));
        }

        /** Moves a variable read such as v.name or v.group.name onto the holder's variables in the context. */
        private static Expression ownerVariable(final Expression expression) {
            if (!(expression instanceof AccessExpression access)) {
                return null;
            }
            if (access.object() instanceof IdentifierExpression root
                    && (root.name().equalsIgnoreCase("variable") || root.name().equalsIgnoreCase("v"))) {
                return new AccessExpression(new AccessExpression(new IdentifierExpression("context"), OWNING_ENTITY_VARIABLES),
                        access.property());
            }
            final Expression object = ownerVariable(access.object());
            return object == null ? null : new AccessExpression(object, access.property());
        }

        private static boolean ownerQuery(final Expression expression) {
            final Expression target = expression instanceof CallExpression call ? call.function() : expression;
            return target instanceof AccessExpression access && query(access);
        }

        private static boolean query(final AccessExpression access) {
            return access.object() instanceof IdentifierExpression object
                    && (object.name().equalsIgnoreCase("query")
                            || object.name().equalsIgnoreCase("q"));
        }
    }

    /** The query table. Each name keeps one bound function, so compiled calls keep the function they read. */
    private static final class Queries implements MoLangEngine.StableMembers {
        private final BedrockMolang runtime;
        private final Map<String, ObjectProperty> bound = new HashMap<>();

        private Queries(final BedrockMolang runtime) {
            this.runtime = runtime;
        }

        @Override
        public ObjectProperty getProperty(final String name) {
            return this.bound.computeIfAbsent(name, this.runtime::queryProperty);
        }
    }

}
