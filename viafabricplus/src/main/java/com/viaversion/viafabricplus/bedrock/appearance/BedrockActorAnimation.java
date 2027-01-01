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

import net.pistonmaster.stackanvil.molang.BedrockQueryLayer;

import net.pistonmaster.stackanvil.animation.AnimationLayers;

import net.pistonmaster.cubeconverter.animation.ActorScripts;
import net.pistonmaster.cubeconverter.resource.ActorDefinitions;
import net.pistonmaster.cubeconverter.resource.BedrockNames;
import net.pistonmaster.cubeconverter.animation.AnimationGraph;

import net.pistonmaster.cubeconverter.animation.ActorPlayback;

import com.google.gson.JsonPrimitive;
import com.viaversion.viafabricplus.bedrock.json.GsonTrees;
import com.google.common.collect.MapMaker;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.pistonmaster.cubeconverter.animation.AnimationController;
import net.pistonmaster.cubeconverter.animation.Expression;
import net.pistonmaster.cubeconverter.codec.JsonDecoder;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.raphimc.viabedrock.api.model.NativeAnimationControllers;
import net.pistonmaster.cubeconverter.data.bedrock.BedrockEntityOptions;
import net.pistonmaster.cubeconverter.molang.runtime.value.MutableObjectBinding;
import net.pistonmaster.cubeconverter.molang.runtime.value.Value;

/** A resource-defined actor graph with shared variables and independent playback clocks. */
public final class BedrockActorAnimation {

    // Values contain parsed resources only. They must not retain their weak storage keys.
    private static final Map<ResourcePackStorage, ServerResources> SERVER_RESOURCES = new WeakHashMap<>();
    private static final Map<ResourcePackStorage, Map<String, JsonObject>> ATTACHABLE_DESCRIPTIONS = new WeakHashMap<>();
    private static final State EMPTY_STATE = new State(List.of(), List.of(), List.of(), List.of(),
            List.of(), List.of(), Map.of(), new AnimationController.Blend(0), false);
    /*
     * Parsed animations and controllers are immutable, so every actor that resolves the same pack definition shares
     * one parse. Each player appearance used to parse the full player graph again, which kept millions of Molang
     * programs alive in a busy lobby. Keys are weak and compared by identity, so a replaced pack releases its parses.
     */
    private static final Map<JsonObject, BedrockBoneAnimation> ANIMATIONS = new MapMaker().weakKeys().makeMap();
    private static final Map<JsonObject, Controller> CONTROLLERS = new MapMaker().weakKeys().makeMap();
    private static final Map<JsonObject, Controller> DEFERRED_CONTROLLERS = new MapMaker().weakKeys().makeMap();

    private final Map<String, JsonObject> animationDefinitions;
    private final Map<String, ControllerResource> controllerDefinitions;
    private final Map<String, String> aliases;
    private final Map<String, String> soundAliases;
    private final Map<String, String> particleAliases;
    private final BedrockResourceLibrary resources;
    private final AnimationGraph<Controller, BedrockBoneAnimation, IOException> graph;
    private final List<BedrockMolang.Program> initialize;
    private final List<BedrockMolang.Program> preAnimation;
    private final List<Reference> roots;
    private final BedrockActorVisibility visibility;
    private final BedrockActorScale scale;
    private final String offscreenBones;
    private final String offscreenEffects;
    private final Map<String, MutableObjectBinding> boneBounds;
    private final Map<String, BedrockControllerColor> controllerColors;

    private BedrockActorAnimation(
            final JsonObject entity, final Map<String, String> overrides,
            final Map<String, JsonObject> animationDefinitions,
            final Map<String, ControllerResource> controllerDefinitions,
            final BedrockResourceLibrary resources) throws IOException {
        this.resources = resources;
        this.boneBounds = boneBounds(entity, resources);
        this.animationDefinitions = animationDefinitions;
        this.controllerDefinitions = controllerDefinitions;
        final RenderControllers render = resources == null ? RenderControllers.EMPTY : resources.renderControllers();
        this.visibility = BedrockActorVisibility.read(entity, render.definitions());
        this.controllerColors = render.colors();
        final var description = GsonTrees.toViaVersion(entity).getAsJsonObject();
        final var options = BedrockEntityOptions.parse(description);
        this.soundAliases = checkedAliases(options.soundEffects(), "sound");
        this.particleAliases = checkedAliases(options.particleEffects(), "particle");
        final var plan = ActorScripts.read(description, overrides);
        this.aliases = plan.aliases();
        final var parsed = plan.scripts();
        this.offscreenBones = parsed.shouldUpdateBonesAndEffectsOffscreen();
        this.offscreenEffects = parsed.shouldUpdateEffectsOffscreen();
        this.scale = BedrockActorScale.read(parsed.scale(), plan.explicitScale());
        this.initialize = scriptLines(parsed.initialize());
        this.preAnimation = scriptLines(parsed.preAnimation());
        if (plan.roots().size() > 256) {
            throw new IOException("Too many actor animation roots");
        }
        final List<Reference> roots = new ArrayList<>();
        for (final var root : plan.roots()) {
            final var weight = root.weight().isEmpty() ? null : new JsonPrimitive(root.weight());
            roots.add(new Reference(root.name(), BedrockMolang.Program.parse(weight, 1), root.direct()));
        }
        this.roots = List.copyOf(roots);
        this.graph = new Graph(this.aliases);
        for (final Reference root : this.roots) {
            this.resolve(root.name, root.direct);
        }
    }

    private static ServerResources serverResources(final ResourcePackStorage packs) throws IOException {
        synchronized (SERVER_RESOURCES) {
            final ServerResources cached = SERVER_RESOURCES.get(packs);
            if (cached != null) {
                return cached;
            }
        }
        final BedrockResourceLibrary builtin = BedrockBuiltinAssets.load().library().forVersion(packs.getBaseGameVersion());
        final ServerResources inherited = builtin.animationResources();
        final Map<String, JsonObject> animations = new LinkedHashMap<>(inherited.animations());
        final Map<String, ControllerResource> controllers = new LinkedHashMap<>(inherited.controllers());
        // Accepted files keep their established override order, including repeated identifiers in one pack.
        for (final var pack : packs.getPackStackBottomToTop()) {
            ActorDefinitions.ANIMATIONS.layer(pack.content(), builtin::section, false)
                    .forEach((name, entry) -> animations.put(name, entry.value()));
            for (final var entry : ActorDefinitions.CONTROLLERS.layer(pack.content(), builtin::section, false).entrySet()) {
                final var controller = entry.getValue();
                controllers.remove(entry.getKey());
                controllers.put(entry.getKey(), new ControllerResource(controller.value(), deferredEntry(controller.formatVersion())));
            }
        }
        final ServerResources resources = new ServerResources(animations, controllers,
                BedrockResourceLibrary.serverActors(builtin, packs));
        synchronized (SERVER_RESOURCES) {
            final ServerResources existing = SERVER_RESOURCES.putIfAbsent(packs, resources);
            return existing == null ? resources : existing;
        }
    }

    static ServerResources loadAnimations(final BedrockResourceLibrary library) throws IOException {
        final Map<String, JsonObject> animations = new LinkedHashMap<>();
        final Map<String, ControllerResource> controllers = new LinkedHashMap<>();
        library.definitions(ActorDefinitions.ANIMATIONS)
                .forEach((name, resource) -> animations.put(name, resource.value()));
        for (final var entry : library.definitions(ActorDefinitions.CONTROLLERS).entrySet()) {
            final var resource = entry.getValue();
            controllers.put(entry.getKey(), new ControllerResource(resource.value(), deferredEntry(resource.formatVersion())));
        }
        return new ServerResources(animations, controllers, library);
    }

    /** Resolve the shared server graph before the first custom entity is drawn. */
    public static void prepareServerEntities(final ResourcePackStorage packs) throws IOException {
        for (final var pack : packs.getPackStackBottomToTop()) {
            if (packs.isServerPack(pack) && !pack.content().files("entity/", ".json").isEmpty()) {
                serverResources(packs).effects().renderControllers();
                return;
            }
        }
    }

    public static BedrockActorAnimation serverPlayer(final ResourcePackStorage packs) throws IOException {
        return serverEntity(packs, "minecraft:player");
    }

    public static BedrockActorAnimation serverPlayer(final ResourcePackStorage packs, final BedrockClassicOptions options) throws IOException {
        final var resources = serverResources(packs);
        final var definition = packs.resources().entityDescription("minecraft:player");
        return definition == null ? null : new BedrockActorAnimation(
                GsonTrees.toMinecraft(definition).getAsJsonObject(), options.animations(),
                resources.animations(), resources.controllers(), resources.effects());
    }

    public static BedrockActorAnimation serverAttachable(final ResourcePackStorage packs, final String identifier) throws IOException {
        final JsonObject description = attachableDescriptions(packs).get(identifier);
        return description == null ? null : serverActor(packs, description);
    }

    public static BedrockActorAnimation serverEntity(final ResourcePackStorage packs,
                                                     final String identifier) throws IOException {
        final var effective = packs.resources().entityDescription(identifier);
        return effective == null ? null : serverActor(packs, GsonTrees.toMinecraft(effective).getAsJsonObject());
    }

    /** Runs on the equipment preparation worker before the immutable storage is published. */
    static void prepareEquipment(final ResourcePackStorage packs) throws IOException {
        attachableDescriptions(packs);
        serverResources(packs);
    }

    private static Map<String, JsonObject> attachableDescriptions(final ResourcePackStorage packs) throws IOException {
        synchronized (ATTACHABLE_DESCRIPTIONS) {
            final var cached = ATTACHABLE_DESCRIPTIONS.get(packs);
            if (cached != null) {
                return cached;
            }
        }
        final Map<String, JsonObject> descriptions = new LinkedHashMap<>();
        try {
            for (final var pack : packs.getPackStackBottomToTop()) {
                for (final String path : pack.content().files("attachables/", ".json")) {
                    final JsonObject document = JsonParser.parseString(pack.content().getString(path)).getAsJsonObject();
                    final JsonObject attachable = document.getAsJsonObject("minecraft:attachable");
                    if (attachable == null) {
                        continue;
                    }
                    final JsonObject description = attachable.getAsJsonObject("description");
                    descriptions.put(description.get("identifier").getAsString(), description);
                }
            }
        } catch (final RuntimeException invalid) {
            throw new IOException("Invalid server attachable animation description", invalid);
        }
        final var resolved = Map.copyOf(descriptions);
        synchronized (ATTACHABLE_DESCRIPTIONS) {
            final var existing = ATTACHABLE_DESCRIPTIONS.putIfAbsent(packs, resolved);
            return existing == null ? resolved : existing;
        }
    }

    private static BedrockActorAnimation serverActor(final ResourcePackStorage packs, final JsonObject entity) throws IOException {
        try {
            final ServerResources resources = serverResources(packs);
            return new BedrockActorAnimation(entity, Map.of(), resources.animations(), resources.controllers(), resources.effects());
        } catch (final RuntimeException invalid) {
            throw new IOException("Invalid server actor animation graph", invalid);
        }
    }

    /** Resolves the default geometry's rest-pose bone bounds once per appearance. */
    private static Map<String, MutableObjectBinding> boneBounds(final JsonObject entity,
                                                               final BedrockResourceLibrary resources) {
        if (resources == null || !(entity.get("geometry") instanceof JsonObject geometries) || geometries.isEmpty()) {
            return Map.of();
        }
        final var aliases = BedrockNames.dictionaryKeys(geometries.keySet());
        final JsonElement selected = geometries.get(aliases.getOrDefault("default", aliases.values().iterator().next()));
        if (!selected.isJsonPrimitive() || !selected.getAsJsonPrimitive().isString()) {
            return Map.of();
        }
        final String name = selected.getAsString();
        if (name.isEmpty()) {
            return Map.of();
        }
        try {
            return BedrockBoneBounds.read(resources.model(name));
        } catch (final IOException _) {
            return Map.of();
        }
    }

    /** Per-controller tint expressions, keyed by render controller identifier. */
    Map<String, BedrockControllerColor> controllerColors() {
        return this.controllerColors;
    }

    static BedrockActorAnimation read(
            final BedrockResourceLibrary library, final BedrockClassicOptions options)
            throws IOException {
        try {
            return read(
                    library.entity("minecraft:player").getAsJsonObject("description"),
                    options.animations(), library);
        } catch (final RuntimeException invalid) {
            throw new IOException("Invalid actor animation library", invalid);
        }
    }

    static BedrockActorAnimation read(final JsonObject entity, final Map<String, String> overrides,
                                     final BedrockResourceLibrary library) throws IOException {
        final ServerResources resources = library.animationResources();
        return new BedrockActorAnimation(entity, overrides, resources.animations(), resources.controllers(), library);
    }

    static BedrockActorAnimation read(
            final JsonObject entity,
            final Map<String, String> overrides,
            final JsonObject animations,
            final JsonObject controllers,
            final String controllerFormat)
            throws IOException {
        final Map<String, JsonObject> animationDefinitions = new LinkedHashMap<>();
        final Map<String, ControllerResource> controllerDefinitions = new LinkedHashMap<>();
        final boolean deferred = deferredEntry(controllerFormat);
        animations.entrySet().forEach(entry -> animationDefinitions.put(entry.getKey(), entry.getValue().getAsJsonObject()));
        controllers.entrySet().forEach(entry -> controllerDefinitions.put(entry.getKey(),
                new ControllerResource(entry.getValue().getAsJsonObject(), deferred)));
        return new BedrockActorAnimation(entity, overrides, BedrockNames.dictionary(animationDefinitions),
                BedrockNames.dictionary(controllerDefinitions), null);
    }

    private boolean resolve(final String alias, final boolean direct) throws IOException {
        try {
            return this.graph.resolve(alias, direct);
        } catch (final IllegalArgumentException invalid) {
            throw new IOException("Invalid actor animation controller", invalid);
        }
    }

    public boolean hasEffects() {
        return !this.soundAliases.isEmpty() || !this.particleAliases.isEmpty();
    }

    public Playback playback() {
        return new Playback();
    }

    private static <T> T parsed(final Map<JsonObject, T> cache, final JsonObject definition, final Parser<T> parser) throws IOException {
        final T cached = cache.get(definition);
        if (cached != null) {
            return cached;
        }
        final T parsed = parser.parse(definition);
        cache.put(definition, parsed);
        return parsed;
    }

    private static boolean deferredEntry(final String version) throws IOException {
        try {
            return ActorPlayback.deferredEntry(version);
        } catch (final IllegalArgumentException invalid) {
            throw new IOException("Invalid actor controller format version", invalid);
        }
    }

    private static Map<String, String> checkedAliases(final Map<String, String> aliases, final String kind)
            throws IOException {
        if (aliases.size() > 4096) {
            throw new IOException("Too many actor " + kind + " aliases");
        }
        for (final var entry : aliases.entrySet()) {
            if (entry.getKey().length() > 512 || entry.getValue().length() > 512) {
                throw new IOException("Invalid actor " + kind + " alias");
            }
        }
        return aliases;
    }

    private static List<BedrockMolang.Program> scriptLines(final List<String> lines) throws IOException {
        return lines.isEmpty() ? List.of() : List.of(BedrockMolang.Program.script(lines));
    }

    record ServerResources(Map<String, JsonObject> animations,
                           Map<String, ControllerResource> controllers,
                           BedrockResourceLibrary effects) {
        ServerResources {
            animations = BedrockNames.index(animations);
            controllers = BedrockNames.index(controllers);
        }
    }

    record RenderControllers(Map<String, JsonObject> definitions, Map<String, BedrockControllerColor> colors) {
        static final RenderControllers EMPTY = new RenderControllers(Map.of(), Map.of());

        static RenderControllers load(final BedrockResourceLibrary library) throws IOException {
            final Map<String, JsonObject> definitions = new LinkedHashMap<>();
            final Map<String, BedrockControllerColor> colors = new LinkedHashMap<>();
            library.definitions(ActorDefinitions.RENDER_CONTROLLERS).forEach((name, resource) -> {
                final JsonObject definition = resource.value();
                definitions.put(name, definition);
                if (definition.get("color") instanceof JsonObject color) {
                    colors.put(name, BedrockControllerColor.read(color));
                }
            });
            return new RenderControllers(BedrockNames.index(definitions), BedrockNames.index(colors));
        }
    }

    @FunctionalInterface
    public interface Query {
        Object evaluate(List<Object> arguments);
    }

    public static final class ParentSetup {
        private final BedrockMolang.Program program;
        private final Map<String, Object> context;

        public ParentSetup(final List<String> expressions, final Map<String, Object> context) throws IOException {
            this.program = BedrockMolang.Program.script(expressions);
            this.context = Map.copyOf(context);
        }
    }

    public record Frame(Map<String, Object> queries, Map<String, ?> variables, Map<String, Object> context,
                        List<ParentSetup> parentSetup) {
        public Frame(final Map<String, Object> queries, final Map<String, ?> variables, final Map<String, Object> context) {
            this(queries, variables, context, List.of());
        }

        public Frame(final Map<String, Object> queries, final Map<String, ?> variables) {
            this(queries, variables, Map.of());
        }

        public Frame {
            queries = BedrockQueryLayer.frozen(queries) ? queries : Map.copyOf(queries);
            variables = Map.copyOf(variables);
            context = BedrockQueryLayer.frozen(context) ? context : Map.copyOf(context);
            parentSetup = List.copyOf(parentSetup);
        }

        public Frame withParentSetup(final List<ParentSetup> setup) {
            return new Frame(this.queries, this.variables, this.context, setup);
        }
    }

    private final class Graph extends AnimationGraph<Controller, BedrockBoneAnimation, IOException> {
        private Graph(final Map<String, String> aliases) {
            super(aliases);
        }

        protected boolean isController(final String name) {
            return BedrockActorAnimation.this.controllerDefinitions.containsKey(name);
        }

        protected Controller controller(final String name) throws IOException {
            final var resource = BedrockActorAnimation.this.controllerDefinitions.get(name);
            if (resource == null) {
                return null;
            }
            return parsed(resource.deferredEntry ? DEFERRED_CONTROLLERS : CONTROLLERS,
                    resource.definition, definition -> Controller.read(definition, resource.deferredEntry));
        }

        protected BedrockBoneAnimation clip(final String name) throws IOException {
            final var definition = BedrockActorAnimation.this.animationDefinitions.get(name);
            return definition == null ? null : parsed(ANIMATIONS, definition, BedrockBoneAnimation::parse);
        }

        protected Iterable<String> references(final Controller controller) {
            return controller.states.values().stream().flatMap(state -> state.animations.stream())
                    .map(Reference::name).toList();
        }
    }

    /** A resolved actor alias. The locator remains authored data for the position resolver. */
    public final class SoundCue {
        private final String event;
        private final String locator;

        private SoundCue(final String event, final String locator) {
            this.event = event;
            this.locator = locator;
        }

        public String event() {
            return this.event;
        }

        public String locator() {
            return this.locator;
        }

        public void play(final Vec3 position) {
            if (BedrockActorAnimation.this.resources != null) {
                BedrockSoundPlayback.play(BedrockActorAnimation.this.resources, this.event, position);
            }
        }
    }

    /** A particle alias with emitter-local initialization and an immutable event declaration. */
    public final class ParticleCue {
        private final String event;
        private final BedrockAnimationParticle declaration;
        private final BedrockMolang environment;

        private ParticleCue(final String event, final BedrockAnimationParticle declaration, final BedrockMolang environment) {
            this.event = event;
            this.declaration = declaration;
            this.environment = environment;
        }

        public String event() {
            return this.event;
        }

        public String locator() {
            return this.declaration.locator();
        }

        public boolean attached() {
            return this.declaration.attached();
        }

        public void play(final Vec3 position,
                         final Supplier<BedrockParticleAttachment> attachment) {
            if (BedrockActorAnimation.this.resources != null) {
                BedrockParticlePlayback.play(BedrockActorAnimation.this.resources, this.event, this.environment,
                    this.declaration.initialization(), position, attachment);
            }
        }
    }

    public static final class PartVisibility {
        private final BedrockBonePattern pattern;
        private final boolean visible;

        public PartVisibility(final Pattern pattern, final boolean visible) {
            this(new BedrockBonePattern(pattern), visible);
        }

        public PartVisibility(final BedrockBonePattern pattern, final boolean visible) {
            this.pattern = pattern;
            this.visible = visible;
        }

        public Pattern pattern() {
            return this.pattern.exact();
        }

        public boolean visible() {
            return this.visible;
        }

        public boolean matches(final String bone, final boolean humanoidNames) {
            return this.pattern.matches(bone, humanoidNames);
        }

        @Override
        public boolean equals(final Object other) {
            return other instanceof PartVisibility value
                    && this.pattern().equals(value.pattern()) && this.visible == value.visible;
        }

        @Override
        public int hashCode() {
            return 31 * this.pattern().hashCode() + Boolean.hashCode(this.visible);
        }

        @Override
        public String toString() {
            return "PartVisibility[pattern=" + this.pattern() + ", visible=" + this.visible + "]";
        }
    }

    public record Layer(String controller, String geometry) {
    }

    public record Visibility(boolean specified, List<List<PartVisibility>> controllers) {
        public static final Visibility UNSPECIFIED = new Visibility(false, List.of());

        public Visibility {
            controllers = controllers.stream().map(List::copyOf).toList();
        }

        public boolean visible(final String bone) {
            return this.visible(bone, false);
        }

        public boolean visible(final String bone, final boolean humanoidNames) {
            if (!this.specified) {
                return true;
            }
            for (final List<PartVisibility> controller : this.controllers) {
                boolean visible = true;
                for (final PartVisibility part : controller) {
                    if (part.matches(bone, humanoidNames)) {
                        visible = part.visible;
                    }
                }
                if (visible) {
                    return true;
                }
            }
            return false;
        }
    }

    public final class Playback {
        private BedrockMolang molang = new BedrockMolang();
        private List<Active> active;
        private NativeAnimationControllers commandSource;
        private long commandRevision;
        private final Map<String, Active> commandSlots = new LinkedHashMap<>();
        private final Map<String, Long> selections = new HashMap<>();
        private StatePlayback queryState;
        private float previousTime = Float.NaN;
        private Map<String, ?> frameQueries;
        private float delta;
        private int allocated;
        private Map<String, BedrockBoneAnimation.Transform> pose = Map.of();
        private boolean eventsEnabled;
        /** Queries that read this playback's current state, created once instead of once per frame. */
        private final Map<String, Object> playbackQueries = Map.of(
                "state_time", (Query) _ -> this.queryState == null ? 0F : this.queryState.time(),
                "all_animations_finished", (Query) _ -> this.queryState != null && this.queryState.allFinished(),
                "any_animation_finished", (Query) _ -> this.queryState != null && this.queryState.anyFinished(),
                "bone_aabb", (Query) arguments -> {
                    if (arguments.size() != 1 || !(arguments.getFirst() instanceof String bone)) {
                        return 0F;
                    }
                    final var bounds = BedrockActorAnimation.this.boneBounds.get(BedrockNames.lowercase(bone));
                    return bounds == null ? 0F : bounds;
                });
        private Consumer<SoundCue> soundOutput;
        private Consumer<ParticleCue> particleOutput;
        private final Map<String, BedrockMolang.Program> expressions = new LinkedHashMap<>(16, 0.75F, true) {
            @Override
            protected boolean removeEldestEntry(final Map.Entry<String, BedrockMolang.Program> eldest) {
                return this.size() > 256;
            }
        };

        /** Skip elapsed time while the renderer omits this actor entirely. */
        public void suspend() {
            this.previousTime = Float.NaN;
        }

        /* Supplies retained commands for this actor lifetime, independently for each perspective. */
        /** Whether this playback has sampled once. A first sample builds its controllers and may resolve graph entries. */
        public boolean started() {
            return this.active != null;
        }

        /**
         * Resolves changed native commands now. Resolution can add entries to the graph that every actor of the type
         * shares, so a sample that runs on a worker thread must not be the first to see a change.
         */
        public void prepareCommands() {
            if (this.active != null) {
                this.updateCommands();
            }
        }

        public void commands(final NativeAnimationControllers source) {
            if (this.commandSource == source) {
                return;
            }
            if (this.commandSource != null) {
                this.resetPlayback();
            }
            this.commandSource = source;
            this.commandRevision = 0;
        }

        private void resetPlayback() {
            this.molang = new BedrockMolang();
            this.active = null;
            this.previousTime = Float.NaN;
            this.allocated = 0;
            this.commandSlots.clear();
            this.selections.clear();
            this.commandRevision = 0;
        }

        private Reference commandReference(final String alias) throws IOException {
            if (BedrockActorAnimation.this.resolve(alias, false)) {
                return new Reference(alias, BedrockMolang.Program.parse(null, 1));
            }
            return BedrockActorAnimation.this.resolve(alias, true)
                    ? new Reference(alias, BedrockMolang.Program.parse(null, 1), true) : null;
        }

        private Active commandSlot(final String name, final String initial) throws IOException {
            final Active existing = this.commandSlots.get(name);
            if (existing != null) {
                return existing;
            }
            for (final Active root : this.active) {
                if (root.reference.name.equals(name)) {
                    if (!root.controllerReference || root.controller == null) {
                        return null;
                    }
                    this.commandSlots.put(name, root);
                    return root;
                }
            }
            Controller controller = new Controller(initial, Map.of(), Set.of(), true);
            if (BedrockActorAnimation.this.aliases.containsKey(name)) {
                final Reference reference = this.commandReference(name);
                if (reference != null) {
                    final Controller declared = BedrockActorAnimation.this.graph.resolvedController(BedrockActorAnimation.this.aliases.get(name));
                    if (declared == null) {
                        return null;
                    }
                    controller = declared;
                }
            }
            final Active slot = new Active(new Reference(name, BedrockMolang.Program.parse(null, 1)),
                    true, null, controller);
            this.commandSlots.put(name, slot);
            return slot;
        }

        private void updateCommands() {
            if (this.commandSource == null) {
                return;
            }
            final var snapshot = this.commandSource.snapshot();
            if (snapshot.revision() == this.commandRevision) {
                return;
            }
            this.commandRevision = snapshot.revision();
            final List<CommandController> resolved = new ArrayList<>();
            for (final var controller : snapshot.controllers().entrySet()) {
                final List<CommandState> states = new ArrayList<>();
                for (final var entry : controller.getValue().entrySet()) {
                    if (entry.getValue().firstCommand() == 0) {
                        continue;
                    }
                    try {
                        final Reference animation = this.commandReference(entry.getKey());
                        // Native contexts ignore a command whose animation resource cannot resolve.
                        if (animation != null) {
                            states.add(new CommandState(entry.getKey(), entry.getValue(), animation));
                        }
                    } catch (final IOException invalid) {
                        this.invalidCommand(entry.getKey(), invalid);
                    }
                }
                states.sort(Comparator.comparingLong(state -> state.definition.firstCommand()));
                if (!states.isEmpty()) {
                    resolved.add(new CommandController(controller.getKey(), states));
                }
            }
            // An unavailable animation must not reserve a controller's position in the native update order.
            resolved.sort(Comparator.comparingLong(controller -> controller.states.getFirst().definition.firstCommand()));
            for (final CommandController controller : resolved) {
                Active slot = null;
                String selected = null;
                long selection = this.selections.getOrDefault(controller.name, 0L);
                for (final CommandState entry : controller.states) {
                    final var definition = entry.definition;
                    try {
                        if (slot == null) {
                            slot = this.commandSlot(controller.name, entry.name);
                        }
                        if (slot == null) {
                            break;
                        }
                        final StatePlayback state = slot.player.state(entry.name);
                        state.bind(entry.animation);
                        for (final String next : definition.nextStates()) {
                            final StatePlayback target = slot.player.state(next);
                            final Reference child = this.commandReference(next);
                            if (child != null) {
                                target.bind(child);
                            }
                        }
                        state.command(definition);
                        if (definition.selection() > selection) {
                            selected = entry.name;
                            selection = definition.selection();
                        }
                    } catch (final IOException invalid) {
                        this.invalidCommand(entry.name, invalid);
                    }
                }
                if (slot != null && selected != null) {
                    slot.player.select(selected);
                    this.selections.put(controller.name, selection);
                }
            }
        }

        private void invalidCommand(final String animation, final IOException invalid) {
            Logger.getLogger(BedrockActorAnimation.class.getName()).log(
                    Level.WARNING, "Invalid server actor animation " + animation, invalid);
        }

        /** Evaluates a render expression in the variables left by the sampled actor graph. */
        public float expression(final String source, final float fallback) {
            try {
                BedrockMolang.Program program = this.expressions.get(source);
                if (program == null) {
                    program = BedrockMolang.Program.parse(new JsonPrimitive(source), fallback);
                    this.expressions.put(source, program);
                }
                return this.molang.evaluate(program, fallback);
            } catch (final IOException _) {
                return fallback;
            }
        }

        public Map<String, BedrockBoneAnimation.Transform> sample(
                final float time, final Frame input) {
            return this.sample(time, input, true, null);
        }

        public Map<String, BedrockBoneAnimation.Transform> sample(
                final float time, final Frame input, final boolean eventsEnabled,
                final Consumer<SoundCue> soundOutput) {
            return this.sample(time, input, eventsEnabled, soundOutput, null);
        }

        public Map<String, BedrockBoneAnimation.Transform> sample(
                final float time, final Frame input, final boolean eventsEnabled,
                final Consumer<SoundCue> soundOutput, final Consumer<ParticleCue> particleOutput) {
            return this.sample(time, input, eventsEnabled, soundOutput, particleOutput, false);
        }

        /** Hidden actors can keep effects running without replacing their last visible bone pose. */
        public Map<String, BedrockBoneAnimation.Transform> sample(
                final float time, final Frame input, final boolean eventsEnabled,
                final Consumer<SoundCue> soundOutput, final Consumer<ParticleCue> particleOutput,
                final boolean offscreen) {
            if (!Float.isFinite(time)) {
                return Map.of();
            }
            if (time == this.previousTime) {
                return this.pose;
            }
            this.eventsEnabled = eventsEnabled;
            this.soundOutput = soundOutput;
            this.particleOutput = particleOutput;
            if (time < this.previousTime) {
                this.resetPlayback();
            }
            this.delta = this.active == null || Float.isNaN(this.previousTime) ? 0 : Math.max(0, time - this.previousTime);
            this.previousTime = time;
            this.queryState = null;
            final Map<String, Object> queries = BedrockQueryLayer.of(input.queries, this.playbackQueries);
            this.molang.resetQueries(queries, 0, time, this.delta);
            this.molang.context(input.context());
            if (this.active == null) {
                this.active = this.create(BedrockActorAnimation.this.roots);
                this.run(BedrockActorAnimation.this.initialize);
            }
            this.molang.variables(input.variables);
            final boolean bones = !offscreen || BedrockActorAnimation.this.offscreenBones != null && this.expression(BedrockActorAnimation.this.offscreenBones, 0) != 0;
            if (!bones && (BedrockActorAnimation.this.offscreenEffects == null || this.expression(BedrockActorAnimation.this.offscreenEffects, 0) == 0)) {
                return this.pose;
            }
            this.updateCommands();
            this.run(BedrockActorAnimation.this.preAnimation);
            for (final var setup : input.parentSetup()) {
                this.molang.context(setup.context);
                this.molang.value(setup.program);
            }
            this.molang.context(input.context());
            final Map<String, BedrockBoneAnimation.Transform> result = new LinkedHashMap<>();
            this.frameQueries = queries;
            try {
                for (final Active value : this.active) {
                    value.apply(time, 1, queries, result);
                }
                for (final Active value : this.commandSlots.values()) {
                    if (!this.active.contains(value)) {
                        value.apply(time, 1, queries, result);
                    }
                }
            } catch (RuntimeException | Error failure) {
                // A failed nested controller cannot restart in place. Discard its graph and partial script writes.
                this.resetPlayback();
                throw failure;
            }
            if (bones) {
                this.pose = Map.copyOf(result);
            }
            return this.pose;
        }

        /** Runs attachable setup in the parent actor's variable scope. */
        public void parentSetup(final List<String> expressions, final Map<String, Object> context) throws IOException {
            this.molang.context(context);
            this.molang.value(BedrockMolang.Program.script(expressions));
        }

        private void sound(final BedrockAnimationSound sound) {
            if (this.soundOutput == null) {
                return;
            }
            final SoundCue cue = this.soundCue(sound);
            if (cue != null) {
                this.soundOutput.accept(cue);
            }
        }

        private void particle(final BedrockAnimationParticle.Cue declaration) {
            if (this.particleOutput == null) {
                return;
            }
            final var cue = this.particleCue(declaration);
            if (cue != null) {
                this.particleOutput.accept(cue);
            }
        }

        public ParticleCue particleCue(final BedrockAnimationParticle.Cue cue) {
            final BedrockAnimationParticle declaration = cue.declaration;
            final String event = BedrockActorAnimation.this.particleAliases.get(declaration.effect());
            return event == null || event.isEmpty() ? null : new ParticleCue(event, declaration, cue.environment);
        }

        /** Creates another perspective without sharing animation clocks or variables. */
        public Playback fork() {
            return new Playback();
        }

        public boolean hasCompleteQueries() {
            return this.molang.hasCompleteQueries();
        }

        /** The queries the latest sample read without a supplied value, sorted for diagnostics. */
        public List<String> missingQueries() {
            return this.molang.missingQueries();
        }

        /** The variables this actor's scripts hold after its latest sample, as attachables read them. */
        public Value variables() {
            return this.molang.variablesSnapshot();
        }

        /** Uses the variables left by the sampled graph, without rerunning actor scripts. */
        public Visibility visibility() {
            return BedrockActorAnimation.this.visibility.sample(this.molang);
        }

        public Visibility visibility(final List<Layer> layers) {
            return BedrockActorAnimation.this.visibility.sample(this.molang, layers);
        }

        /** Resolves complete render-controller draws in this perspective's sampled variable scope. */
        public BedrockPlayerControllers.Selection renderControllers(final BedrockPlayerControllers controllers) throws IOException {
            return controllers.select(this.molang, true);
        }

        /** Resolves bone bindings in the equipped item's sampled variable scope. */
        public BedrockAttachableBindings.Resolved bindings(final BedrockAttachableBindings bindings) throws IOException {
            return bindings.evaluate(this.molang);
        }

        /** Evaluates draw-time scale after the sampled graph, without rerunning animation scripts. */
        public BedrockBoneAnimation.Vector scale() {
            return BedrockActorAnimation.this.scale.sample(this.molang);
        }

        public SoundCue soundCue(final BedrockAnimationSound sound) {
            final String event = BedrockActorAnimation.this.soundAliases.get(sound.effect());
            return event == null || event.isEmpty() ? null : new SoundCue(event, sound.locator());
        }

        private List<Active> create(final List<Reference> references) {
            final List<Active> values = new ArrayList<>();
            for (final Reference reference : references) {
                final String name = BedrockActorAnimation.this.graph.name(reference.name, reference.direct);
                if (name == null || name.isEmpty()) {
                    continue;
                }
                if (++this.allocated > 4096) {
                    break;
                }
                values.add(
                        new Active(
                                reference,
                                name.startsWith("controller.animation.") || BedrockActorAnimation.this.graph.resolvedController(name) != null,
                                BedrockActorAnimation.this.graph.resolvedClip(name),
                                BedrockActorAnimation.this.graph.resolvedController(name)));
            }
            return List.copyOf(values);
        }

        private void run(final List<BedrockMolang.Program> programs) {
            programs.forEach(program -> this.molang.evaluate(program, 0));
        }

        private record CommandState(String name, NativeAnimationControllers.State definition, Reference animation) {
        }

        private record CommandController(String name, List<CommandState> states) {
        }

        private final class Active {
            private final Reference reference;
            private final boolean controllerReference;
            private final BedrockBoneAnimation animation;
            private final Controller controller;
            private final Player player;
            private BedrockBoneAnimation.Playback playback;
            private float elapsed;

            private Active(
                    final Reference reference,
                    final boolean controllerReference,
                    final BedrockBoneAnimation animation,
                    final Controller controller) {
                this.reference = reference;
                this.controllerReference = controllerReference;
                this.animation = animation;
                this.controller = controller;
                this.player = controllerReference ? new Player() : null;
                if (animation != null) {
                    this.playback = animation.playback(Playback.this.molang);
                }
            }

            private boolean completed() {
                return this.playback != null
                        ? this.playback.completed()
                        : this.player != null && this.player.current() != null && this.player.current().completed;
            }

            private void reset() {
                this.elapsed = 0;
                if (this.animation != null) {
                    this.playback = this.animation.playback(Playback.this.molang);
                } else if (this.player != null) {
                    // Native nested controllers retain their selected state when their player resets.
                    this.player.restart();
                }
            }

            private void apply(
                    final float time,
                    final float inheritedWeight,
                    final Map<String, ?> queries,
                    final Map<String, BedrockBoneAnimation.Transform> pose) {
                // Unresolved native animation players retain their incomplete state without
                // updates.
                if (this.playback == null && !this.controllerReference) {
                    return;
                }
                final float weight = inheritedWeight * Playback.this.molang.evaluate(this.reference.weight, 1);
                if (weight < Math.ulp(1F)) {
                    return;
                }
                if (this.playback != null) {
                    this.elapsed += Playback.this.delta;
                    this.animation.compose(
                            pose, this.playback.sample(this.elapsed, queries, pose, Playback.this.eventsEnabled, Playback.this::sound, Playback.this::particle), weight);
                    Playback.this.molang.queries(queries, 0, time, Playback.this.delta);
                    return;
                }
                if (this.controller == null) {
                    return;
                }
                final var saved = Playback.this.molang.saveVariables(this.controller.variables);
                try {
                    this.player.advance(this.controller.initial, this.controller.deferredEntry, Playback.this.delta, weight, Playback.this.eventsEnabled, pose);
                } finally {
                    Playback.this.queryState = null;
                    Playback.this.molang.restoreVariables(saved);
                }
            }

            private final class Player extends ActorPlayback<StatePlayback, Map<String, BedrockBoneAnimation.Transform>> {
                protected StatePlayback createState(final String key) {
                    return new StatePlayback(Active.this.controller.states.getOrDefault(key, EMPTY_STATE));
                }

                @Override
                protected float referenceWeight() {
                    return Playback.this.molang.evaluate(Active.this.reference.weight, 1);
                }

                protected void bindQueries(final StatePlayback state) {
                    Playback.this.queryState = state;
                }

                protected Map<String, BedrockBoneAnimation.Transform> emptyPose() {
                    return new LinkedHashMap<>();
                }

                protected void blend(final Map<String, BedrockBoneAnimation.Transform> pose,
                                     final Map<String, BedrockBoneAnimation.Transform> before,
                                     final Map<String, BedrockBoneAnimation.Transform> after, final float progress) {
                    BedrockBoneAnimation.blendStates(pose, before, after, progress);
                }
            }

        }

        private final class StatePlayback extends ActorPlayback.State<Map<String, BedrockBoneAnimation.Transform>> {
            private State definition;
            private final List<Active> children;
            private long commandRevision;
            private boolean completed;

            private StatePlayback(final State definition) {
                this.definition = definition;
                this.children = new ArrayList<>(Playback.this.create(definition.animations));
            }

            private void bind(final Reference reference) {
                if (this.children.stream().noneMatch(child -> child.reference.name.equals(reference.name))) {
                    this.children.addAll(Playback.this.create(List.of(reference)));
                }
            }

            private void command(final NativeAnimationControllers.State command) throws IOException {
                if (this.commandRevision == command.selection()) {
                    return;
                }
                final List<Transition> transitions = new ArrayList<>(this.definition.transitions);
                for (final var transition : command.transitions()) {
                    if (transitions.stream().noneMatch(existing -> existing.target.equals(transition.target())
                            && existing.source.equals(transition.expression()))) {
                        BedrockMolang.Program condition;
                        try {
                            condition = BedrockMolang.Program.parse(
                                    new JsonPrimitive(transition.expression()), 0);
                        } catch (final IOException invalid) {
                            Logger.getLogger(BedrockActorAnimation.class.getName()).log(
                                    Level.WARNING, "Invalid server actor stop expression", invalid);
                            condition = BedrockMolang.Program.parse(null, 0);
                        }
                        transitions.add(new Transition(transition.target(), condition, transition.expression()));
                    }
                }
                this.definition = new State(this.definition.animations, List.copyOf(transitions),
                        this.definition.entry, this.definition.exit, this.definition.sounds, this.definition.particles,
                        this.definition.variables, new AnimationController.Blend(command.blendOutTime()), true);
                this.commandRevision = command.selection();
            }

            private boolean allFinished() {
                return this.children.stream().allMatch(Active::completed);
            }

            private boolean anyFinished() {
                return this.children.stream().anyMatch(Active::completed);
            }

            protected void restartChildren() {
                this.completed = false;
                this.children.forEach(Active::reset);
            }

            protected String transition() {
                return AnimationLayers.transition(this.definition.transitions,
                        transition -> Playback.this.molang.evaluate(transition.condition, 0) != 0, Transition::target);
            }

            protected void enter() {
                Playback.this.run(this.definition.entry);
            }

            protected void exit() {
                Playback.this.run(this.definition.exit);
            }

            protected float blendDuration() {
                return this.definition.blend.seconds();
            }

            protected float outgoingWeight(final float elapsed) {
                return this.definition.blend.outgoingWeight(elapsed);
            }

            protected boolean shortestPath() {
                return this.definition.shortestPath;
            }

            protected void effects() {
                this.definition.particles.forEach(declaration -> Playback.this.particle(
                        new BedrockAnimationParticle.Cue(declaration, Playback.this.molang.copy())));
                this.definition.sounds.forEach(Playback.this::sound);
            }

            protected void sample(final float weight, final Map<String, BedrockBoneAnimation.Transform> pose) {
                if (weight < Math.ulp(1F)) {
                    return;
                }
                for (final var variable : this.definition.variables.entrySet()) {
                    Playback.this.molang.variable(variable.getKey(), variable.getValue().sample(Playback.this.molang));
                }
                for (final Active child : this.children) {
                    child.apply(Playback.this.previousTime, weight, Playback.this.frameQueries, pose);
                }
                this.completed = this.allFinished();
            }
        }
    }

    private record Reference(String name, BedrockMolang.Program weight, boolean direct) {
        private Reference(final String name, final BedrockMolang.Program weight) {
            this(name, weight, false);
        }
    }

    private record Transition(String target, BedrockMolang.Program condition, String source) {
    }

    private record Variable(BedrockMolang.Program input, AnimationController.Variable definition) {
        float sample(final BedrockMolang molang) {
            final float value = molang.evaluate(this.input, 0);
            return this.definition.remap(value);
        }
    }

    private record State(
            List<Reference> animations,
            List<Transition> transitions,
            List<BedrockMolang.Program> entry,
            List<BedrockMolang.Program> exit,
            List<BedrockAnimationSound> sounds,
            List<BedrockAnimationParticle> particles,
            Map<String, Variable> variables,
            AnimationController.Blend blend,
            boolean shortestPath) {
    }

    private record ControllerResource(JsonObject definition, boolean deferredEntry) {
    }

    private interface Parser<T> {
        T parse(JsonObject definition) throws IOException;
    }

    private record Controller(
            String initial,
            Map<String, State> states,
            Set<String> variables,
            boolean deferredEntry) {
        private static final JsonDecoder<AnimationController> CONTROLLER = AnimationController.decoder(
                new AnimationController.Limits(128, 256, 4096, 600));

        static Controller read(final JsonObject definition, final boolean deferredEntry)
                throws IOException {
            try {
                final var source = AnimationInput.document(definition);
                final var controller = CONTROLLER.decode(source, "animation_controller");
                final Map<String, State> states = new LinkedHashMap<>();
                final Set<String> names = new HashSet<>();
                for (final var entry : controller.states().entrySet()) {
                    final var state = entry.getValue();
                    final var events = state.events();
                    final List<Reference> animations = new ArrayList<>();
                    for (final var ref : state.animations()) {
                        animations.add(new Reference(ref.name(), AnimationInput.compile(ref.weight())));
                    }
                    final List<Transition> transitions = new ArrayList<>();
                    for (final var next : state.transitions()) {
                        final var condition = next.condition();
                        final String text = condition instanceof Expression.Script script ? script.source()
                                : Float.toString(((Expression.Constant) condition).value());
                        transitions.add(new Transition(next.target(), AnimationInput.compile(condition), text));
                    }
                    final Map<String, Variable> variables = new LinkedHashMap<>();
                    for (final var variable : state.variables().entrySet()) {
                        final var data = variable.getValue();
                        variables.put(variable.getKey(), new Variable(AnimationInput.compile(data.input()), data));
                    }
                    names.addAll(variables.keySet());
                    states.put(entry.getKey(), new State(List.copyOf(animations), List.copyOf(transitions),
                            scriptLines(state.entry()), scriptLines(state.exit()), BedrockAnimationSound.from(events),
                            BedrockAnimationParticle.from(events), Collections.unmodifiableMap(variables),
                            state.transition(), state.shortestPath()));
                }
                return new Controller(controller.initial(), Map.copyOf(states), Set.copyOf(names), deferredEntry);
            } catch (final RuntimeException invalid) {
                throw new IOException("Invalid animation controller", invalid);
            }
        }
    }

}
