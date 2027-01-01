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

import net.pistonmaster.stackanvil.models.BedrockBonePattern;

import com.google.gson.JsonPrimitive;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorTint;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import net.pistonmaster.cubeconverter.resource.BedrockNames;
import net.pistonmaster.cubeconverter.data.bedrock.BedrockActorData;
import net.pistonmaster.cubeconverter.animation.Molang;
import net.pistonmaster.cubeconverter.data.bedrock.controller.BedrockRenderController;
import net.pistonmaster.cubeconverter.data.bedrock.controller.RenderEvaluation;
import net.pistonmaster.cubeconverter.molang.runtime.value.Value;

/** Evaluates the server's player controller graph using one actor-local variable scope. */
public final class BedrockPlayerControllers {

    private final BedrockActorData entity;
    private final Map<String, BedrockRenderController> controllers;
    private final Map<String, UvAnimation> uvAnimations;
    private final Map<String, BedrockControllerColor> colors;
    private final Map<String, BedrockBonePattern> visibilityPatterns;
    private final BedrockMolang molang = new BedrockMolang();
    private final Molang<BedrockMolang, BedrockMolang.Program, Value, IOException> programs = new Molang<>(
            source -> BedrockMolang.Program.parse(new JsonPrimitive(source), 0), BedrockMolang::value);
    private final Map<List<String>, BedrockMolang.Program> scripts = new HashMap<>();
    private boolean initialized;
    private float previousTime;

    public BedrockPlayerControllers(
            final BedrockActorData entity, final Map<String, BedrockRenderController> controllers) {
        this(entity, controllers, Map.of());
    }

    public BedrockPlayerControllers(
            final BedrockActorData entity, final Map<String, BedrockRenderController> controllers,
            final Map<String, UvAnimation> uvAnimations) {
        this(entity, controllers, uvAnimations, Map.of());
    }

    public BedrockPlayerControllers(
            final BedrockActorData entity, final Map<String, BedrockRenderController> controllers,
            final Map<String, UvAnimation> uvAnimations, final Map<String, BedrockControllerColor> colors) {
        final var overrides = uvAnimations.isEmpty() ? uvAnimations : BedrockNames.index(uvAnimations);
        this.entity = entity;
        // Equipment changes create a new variable scope, not a new copy of every server controller.
        final Map<String, BedrockRenderController> selected = new HashMap<>();
        final Map<String, UvAnimation> uv = new HashMap<>();
        final Map<String, BedrockControllerColor> tints = new HashMap<>();
        for (final var reference : entity.controllers()) {
            final var controller = controllers.get(reference.identifier());
            if (controller == null) {
                continue;
            }
            selected.put(reference.identifier(), controller);
            final var tint = colors.get(controller.identifier());
            if (tint != null) {
                tints.put(reference.identifier(), tint);
            }
            final var nativeUv = controller.uvAnimation();
            uv.put(reference.identifier(), overrides.getOrDefault(reference.identifier(),
                    new UvAnimation(nativeUv.offsetU(), nativeUv.offsetV(), nativeUv.scaleU(), nativeUv.scaleV())));
        }
        this.controllers = Map.copyOf(selected);
        this.uvAnimations = Map.copyOf(uv);
        this.colors = Map.copyOf(tints);
        final Map<String, BedrockBonePattern> patterns = new HashMap<>();
        for (final var controller : this.controllers.values()) {
            for (final var rule : controller.partVisibility()) {
                patterns.computeIfAbsent(rule.pattern(), BedrockBonePattern::wildcard);
            }
        }
        this.visibilityPatterns = Map.copyOf(patterns);
        this.molang.binding("geometry", entity.resources().geometries());
        this.molang.binding("texture", entity.resources().textures());
        this.molang.binding("material", entity.resources().materials());
    }

    public Selection select(
            final float time,
            final Map<String, Object> properties,
            final Map<String, Object> queries,
            final Map<String, ?> variables)
            throws IOException {
        return this.select(time, properties, queries, variables, Map.of());
    }

    public Selection select(final float time, final Map<String, Object> properties,
                            final Map<String, Object> queries, final Map<String, ?> variables,
                            final Map<String, Object> context) throws IOException {
        return this.select(time, properties, queries, variables, context, false);
    }

    public Selection select(final float time, final Map<String, Object> properties,
                            final Map<String, Object> queries, final Map<String, ?> variables,
                            final Map<String, Object> context, final boolean includeBody) throws IOException {
        this.molang.context(context);
        final Map<String, Object> frame = new HashMap<>(queries);
        frame.put("life_time", time);
        frame.put("property", (BedrockActorAnimation.Query) args -> args.isEmpty() ? 0 : properties.getOrDefault(String.valueOf(args.getFirst()), 0));
        frame.put("has_property", (BedrockActorAnimation.Query) args -> !args.isEmpty() && properties.containsKey(String.valueOf(args.getFirst())));
        this.molang.queries(frame, time, time, this.initialized ? Math.max(0, time - this.previousTime) : 0);
        this.previousTime = time;
        if (!this.initialized) {
            this.run(this.entity.scripts().initialize());
            this.initialized = true;
        }
        this.molang.variables(variables);
        this.run(this.entity.scripts().preAnimation());

        return this.select(this.molang, includeBody);
    }

    /** Resolves bindings after standalone selection when no animation graph is available. */
    public BedrockAttachableBindings.Resolved bindings(final BedrockAttachableBindings bindings) throws IOException {
        return bindings.evaluate(this.molang);
    }

    /** Selects draws in a sampled actor scope without rerunning its scripts. */
    Selection select(final BedrockMolang molang, final boolean includeBody) throws IOException {
        molang.binding("geometry", this.entity.resources().geometries());
        molang.binding("texture", this.entity.resources().textures());
        molang.binding("material", this.entity.resources().materials());
        final List<Surface> surfaces = new ArrayList<>();
        boolean body = false;
        for (final var reference : this.entity.controllers()) {
            if (!reference.condition().isBlank() && !this.value(molang, reference.condition()).getAsBoolean()) {
                continue;
            }
            final BedrockRenderController controller = this.controllers.get(reference.identifier());
            if (controller == null) {
                continue;
            }
            final RenderEvaluation.Names<IOException> names = expression -> this.value(molang, expression).getAsString();
            final UvAnimation animation = this.uvAnimations.get(reference.identifier());
            final RenderEvaluation.Surface evaluated;
            try {
                evaluated = RenderEvaluation.evaluate(controller, names, arrays -> molang.binding("array", arrays),
                        expression -> (float) this.value(molang, expression).getAsNumber(),
                        new BedrockRenderController.UvAnimation(animation.offsetX(), animation.offsetY(), animation.scaleX(), animation.scaleY()),
                        expression -> this.value(molang, expression).getAsBoolean());
            } catch (final IllegalArgumentException invalid) {
                throw new IOException("Invalid render controller " + reference.identifier(), invalid);
            }
            final var selection = evaluated.selection();
            final String geometry = selection.geometry();
            final Map<String, String> materials = selection.materials().isEmpty()
                    ? Map.of("*", "entity_alphatest") : selection.materials();
            final Uv uv = new Uv(evaluated.offsetU(), evaluated.offsetV(), evaluated.scaleU(), evaluated.scaleV());
            final List<Visibility> visibility = new ArrayList<>();
            for (final var rule : evaluated.visibility()) {
                visibility.add(new Visibility(rule.pattern(), rule.visible(), this.visibilityPatterns.get(rule.pattern())));
            }
            final float lightMultiplier = evaluated.light();
            final List<String> textures = evaluated.textures();
            if (textures.isEmpty()) {
                continue;
            }
            final String texture = textures.getFirst();
            if ((geometry.equals("geometry.humanoid.custom") || geometry.equals("geometry.humanoid.customSlim"))
                    && (texture.equals("textures/entity/steve") || texture.equals("textures/entity/alex"))) {
                body = true;
                if (!includeBody) {
                    continue;
                }
            }
            if (!geometry.isBlank() && !texture.isBlank()) {
                final BedrockControllerColor color = this.colors.get(reference.identifier());
                surfaces.add(new Surface(reference.identifier(), geometry, textures, materials, uv, List.copyOf(visibility),
                        controller.ignoreLighting(), lightMultiplier, color == null ? null : new BedrockActorTint(
                        this.component(molang, color.red()), this.component(molang, color.green()),
                        this.component(molang, color.blue()), this.component(molang, color.alpha()))));
            }
        }
        return new Selection(body, List.copyOf(surfaces));
    }

    private float component(final BedrockMolang molang, final String expression) throws IOException {
        final float value = (float) this.value(molang, expression).getAsNumber();
        return Float.isFinite(value) ? Math.clamp(value, 0F, 1F) : 1F;
    }

    private void run(final List<String> expressions) throws IOException {
        BedrockMolang.Program program = this.scripts.get(expressions);
        if (program == null) {
            program = BedrockMolang.Program.script(expressions);
            this.scripts.put(List.copyOf(expressions), program);
        }
        this.molang.value(program);
    }

    private Value value(final BedrockMolang molang, final String expression) throws IOException {
        return this.programs.evaluate(molang, expression);
    }

    /** Attachable setup runs in the owner's controller variable scope. */
    public void parentSetup(final List<String> expressions, final Map<String, Object> context) throws IOException {
        this.molang.context(context);
        this.run(expressions);
    }

    public static final class Visibility {
        private final String pattern;
        private final boolean visible;
        private final BedrockBonePattern compiled;

        public Visibility(final String pattern, final boolean visible) {
            this(pattern, visible, BedrockBonePattern.wildcard(pattern));
        }

        private Visibility(final String pattern, final boolean visible, final BedrockBonePattern compiled) {
            this.pattern = pattern;
            this.visible = visible;
            this.compiled = compiled;
        }

        public BedrockBonePattern compiled() {
            return this.compiled;
        }

        public String pattern() {
            return this.pattern;
        }

        public boolean visible() {
            return this.visible;
        }

        public boolean matches(final String bone) {
            return this.matches(bone, false);
        }

        public boolean matches(final String bone, final boolean humanoidNames) {
            return this.compiled.matches(bone, humanoidNames);
        }

        @Override
        public boolean equals(final Object other) {
            return other instanceof Visibility value
                    && this.pattern.equals(value.pattern) && this.visible == value.visible;
        }

        @Override
        public int hashCode() {
            return 31 * this.pattern.hashCode() + Boolean.hashCode(this.visible);
        }

        @Override
        public String toString() {
            return "Visibility[pattern=" + this.pattern + ", visible=" + this.visible + "]";
        }
    }

    public record UvAnimation(String offsetX, String offsetY, String scaleX, String scaleY) {
    }

    public record Uv(float offsetX, float offsetY, float scaleX, float scaleY) {
        public static final Uv IDENTITY = new Uv(0, 0, 1, 1);
    }

    public record Surface(String controller, String geometry, List<String> textures, Map<String, String> materials, Uv uv,
                          List<Visibility> visibility, boolean ignoreLighting, float lightMultiplier,
                          BedrockActorTint color) {
        public Surface {
            textures = List.copyOf(textures);
            materials = Collections.unmodifiableMap(new LinkedHashMap<>(materials));
            if (textures.isEmpty()) {
                throw new IllegalArgumentException("Empty controller texture bindings");
            }
        }

        /**
         * Whether the last matching part_visibility rule shows this bone. Bedrock compares bone names without case:
         * the vanilla horse controller hides "Bag*", and ViaBedrock loads its geometry bone as "bagl".
         */
        public boolean visible(final String bone) {
            boolean visible = true;
            for (final Visibility rule : this.visibility) {
                if (rule.matches(bone, true)) {
                    visible = rule.visible();
                }
            }
            return visible;
        }

        public boolean nativeBody() {
            return (this.geometry.equals("geometry.humanoid.custom") || this.geometry.equals("geometry.humanoid.customSlim"))
                    && (this.textures.getFirst().equals("textures/entity/steve") || this.textures.getFirst().equals("textures/entity/alex"));
        }
    }

    public record Selection(boolean bodyVisible, List<Surface> surfaces) {
    }

}
