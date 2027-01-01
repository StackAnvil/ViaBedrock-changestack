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

import com.viaversion.viafabricplus.bedrock.json.GsonTrees;
import net.pistonmaster.cubeconverter.particle.ParticleEvents;
import com.google.gson.JsonElement;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.random.RandomGenerator;

/** Named particle event trees, with source expressions and isolated child initialization. */
final class BedrockParticleEvents {

    private static final int MAX_NODES = 1024;
    private final Map<String, Node> events;

    private BedrockParticleEvents(final Map<String, Node> events) {
        this.events = Map.copyOf(events);
    }

    static BedrockParticleEvents read(final JsonElement value) throws IOException {
        final Map<String, Node> events = new LinkedHashMap<>();
        if (value != null) {
            if (!value.isJsonObject()) {
                throw new IOException("Invalid particle events");
            }
            try {
                final var definitions = ParticleEvents.read(GsonTrees.toViaVersion(value).getAsJsonObject());
                for (var entry : definitions.entrySet()) {
                    if (entry.getKey().isEmpty()) {
                        throw new IOException("Invalid particle event name");
                    }
                    events.put(entry.getKey(), node(entry.getValue()));
                }
            } catch (final RuntimeException invalid) {
                throw new IOException("Invalid particle events", invalid);
            }
        }
        return new BedrockParticleEvents(events);
    }

    private static Node node(final ParticleEvents.Event event) throws IOException {
        for (final String field : event.actions().keySet()) {
            if (!Set.of("sequence", "randomize", "weight", "particle_effect", "expression", "log", "sound_effect").contains(field)) {
                throw new IOException("Unsupported particle event field: " + field);
            }
        }
        final List<Node> sequence = new ArrayList<>();
        for (var child : event.sequence()) {
            sequence.add(node(child));
        }
        final List<Weighted> randomize = new ArrayList<>();
        for (var choice : event.randomize()) {
            randomize.add(new Weighted(choice.weight(), node(choice.event())));
        }
        // Both native parsers omit the leaf actions when sequence or randomize is present.
        if (event.composite()) {
            return new Node(List.copyOf(sequence), List.copyOf(randomize), event.totalWeight(), null, null, null, null);
        }
        final var actions = event.leaf();
        final String eventName = actions.sound();
        final String sound = eventName == null ? null : BedrockLevelSounds.name(eventName);
        final var particle = actions.spawn();
        Spawn spawn = null;
        if (particle != null) {
            final String effect = particle.effect();
            if (!effect.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
                throw new IOException("Invalid child particle effect");
            }
            final Kind kind;
            try {
                kind = Kind.valueOf(particle.type().toUpperCase(Locale.ROOT));
            } catch (final IllegalArgumentException invalid) {
                throw new IOException("Invalid child particle emission type", invalid);
            }
            spawn = new Spawn(effect, kind, BedrockMolang.Program.parse(GsonTrees.toMinecraft(particle.initialization()), 0));
        }
        return new Node(List.of(), List.of(), 0, spawn, sound, BedrockMolang.Program.parse(GsonTrees.toMinecraft(actions.expression()), 0), actions.log());
    }

    Set<String> effects() {
        final Set<String> result = new LinkedHashSet<>();
        for (final Node node : this.events.values()) {
            node.effects(result);
        }
        return Set.copyOf(result);
    }

    void run(final List<String> names, final BedrockMolang environment, final RandomGenerator random,
             final Vector3f position, final Vector3f velocity, final Consumer<Action> sink, final Consumer<String> log) {
        this.run(names, environment, random,
                BedrockParticleAttachment.Matrix.translation(new Vec3(position.x, position.y, position.z)),
                velocity, sink, log, new int[] {MAX_NODES});
    }

    void run(final List<String> names, final BedrockMolang environment, final RandomGenerator random,
             final BedrockParticleAttachment.Matrix transform, final Vector3f velocity, final Consumer<Action> sink,
             final Consumer<String> log, final int[] remaining) {
        for (final String name : names) {
            final Node node = this.events.get(name);
            if (node != null) {
                node.run(environment, random, transform, velocity, sink, log, remaining);
            }
        }
    }

    enum Kind {
        PARTICLE, PARTICLE_WITH_VELOCITY, EMITTER, EMITTER_BOUND;

        boolean manual() {
            return this == PARTICLE || this == PARTICLE_WITH_VELOCITY;
        }
    }

    record Spawn(String effect, Kind kind, BedrockMolang.Program initialization) {
    }

    sealed interface Action permits Request, Sound {
        Vector3f position();
    }

    record Request(Spawn spawn, BedrockParticleAttachment.Matrix transform, Vector3f velocity) implements Action {
        Request {
            velocity = new Vector3f(velocity);
        }

        public Vector3f position() {
            return this.transform.position(new Vector3f());
        }

        BedrockParticleAttachment.Matrix emitterTransform(final BedrockParticleAttachment attachment, final Vec3 parentOrigin) {
            if (this.spawn.kind.manual()) {
                return BedrockParticleAttachment.Matrix.IDENTITY;
            }
            if (this.spawn.kind != Kind.EMITTER_BOUND || attachment == null) {
                return this.transform;
            }
            return attachment.hasActor() ? BedrockParticleAttachment.Matrix.IDENTITY
                    : BedrockParticleAttachment.Matrix.translation(parentOrigin);
        }
    }

    record Sound(String event, Vector3f position) implements Action {
        Sound {
            position = new Vector3f(position);
        }

        @Override
        public Vector3f position() {
            return new Vector3f(this.position);
        }
    }

    private record Weighted(float weight, Node node) {
    }

    private record Node(List<Node> sequence, List<Weighted> randomize, float total,
                        Spawn spawn, String sound, BedrockMolang.Program expression, String log) {
        void effects(final Set<String> result) {
            if (this.spawn != null) {
                result.add(this.spawn.effect);
            }
            for (final Node node : this.sequence) {
                node.effects(result);
            }
            for (final Weighted choice : this.randomize) {
                choice.node.effects(result);
            }
        }

        void run(final BedrockMolang environment, final RandomGenerator random, final BedrockParticleAttachment.Matrix transform,
                 final Vector3f velocity, final Consumer<Action> sink, final Consumer<String> logger, final int[] remaining) {
            if (remaining[0]-- <= 0) {
                return;
            }
            Node selected = null;
            if (!this.randomize.isEmpty()) {
                float draw = this.total * random.nextFloat();
                selected = this.randomize.getLast().node;
                for (final Weighted candidate : this.randomize) {
                    if (draw <= candidate.weight) {
                        selected = candidate.node;
                        break;
                    }
                    draw -= candidate.weight;
                }
            }
            // The outer draw happens before sequence execution, then its selected branch runs.
            for (final Node child : this.sequence) {
                child.run(environment, random, transform, velocity, sink, logger, remaining);
            }
            if (selected != null) {
                selected.run(environment, random, transform, velocity, sink, logger, remaining);
            }
            if (this.spawn != null) {
                sink.accept(new Request(this.spawn, transform,
                    this.spawn.kind == Kind.PARTICLE_WITH_VELOCITY ? velocity : new Vector3f()));
            }
            if (this.sound != null) {
                sink.accept(new Sound(this.sound, transform.position(new Vector3f())));
            }
            environment.evaluate(this.expression, 0);
            if (this.log != null && !this.log.isEmpty()) {
                logger.accept(this.log);
            }
        }
    }

}
