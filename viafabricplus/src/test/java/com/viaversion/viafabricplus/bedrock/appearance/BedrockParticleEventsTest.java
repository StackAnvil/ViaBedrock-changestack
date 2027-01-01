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

import net.pistonmaster.stackanvil.particles.BedrockParticleInterpolation;
import net.pistonmaster.stackanvil.particles.ParticleTimeline;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockParticleEventsTest {

    static List<BedrockParticleEvents.Action> drain(final List<BedrockParticleEvents.Action> actions) {
        final var result = List.copyOf(actions);
        actions.clear();
        return result;
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARTICLE_REFERENCE", matches = ".+")
    void matchesNativeTimelineBoundariesAndGraphDrawOrder() throws Exception {
        final JsonObject fixture = fixture("native-particle-events-result.json");
        final List<ParticleTimeline.Timed> times = new ArrayList<>();
        for (int index = 0; index < fixture.getAsJsonArray("times").size(); index++) {
            times.add(new ParticleTimeline.Timed(fixture.getAsJsonArray("times").get(index).getAsLong(), List.of(Integer.toString(index + 1))));
        }
        final var lifetime = new BedrockParticleLifetimeEvents(List.of(), List.of(), List.copyOf(times));
        for (final var entry : fixture.getAsJsonArray("timeline")) {
            final var row = entry.getAsJsonObject();
            final List<Integer> actual = new ArrayList<>();
            final List<Integer> expected = new ArrayList<>();
            lifetime.advance(row.get("previous").getAsLong(), row.get("current").getAsLong(),
                    names -> names.forEach(name -> actual.add(Integer.parseInt(name))));
            for (final var event : row.getAsJsonArray("events")) {
                expected.add(event.getAsJsonObject().get("id").getAsInt());
            }
            assertEquals(expected, actual);
        }
        final var graph = BedrockParticleEvents.read(json("""
                {"run":{"expression":"v.trace=999;",
                  "sequence":[{"sequence":[{"expression":"v.trace=v.trace*10+2;"}],
                     "randomize":[{"weight":1,"expression":"v.trace=v.trace*10+3;"},
                                  {"weight":3,"expression":"v.trace=v.trace*10+4;"}]},
                              {"expression":"v.trace=v.trace*10+1;"}],
                  "randomize":[{"weight":0,"expression":"v.trace=v.trace*10+3;"},
                               {"weight":2,"expression":"v.trace=v.trace*10+4;"}]}}
                """));
        for (final var entry : fixture.getAsJsonArray("graph")) {
            final var row = entry.getAsJsonObject();
            final var draws = row.getAsJsonArray("draws");
            final var random = new Random() {
                int index;
                @Override
                public float nextFloat() {
                    return draws.get(this.index++).getAsFloat();
                }
            };
            final var environment = new BedrockMolang();
            // The native probe supplies expression callbacks with an initially zero trace.
            environment.variable("trace", 0);
            graph.run(List.of("run"), environment, random, new Vector3f(), new Vector3f(), _ -> fail(), _ -> fail());
            int expected = 0;
            for (final var event : row.getAsJsonArray("trace")) {
                if (event.getAsJsonObject().has("expression")) {
                    expected = expected * 10 + event.getAsJsonObject().get("expression").getAsInt();
                }
            }
            assertEquals(expected, environment.evaluate(BedrockMolang.Program.parse(JsonParser.parseString("\"v.trace\""), 0), 0));
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARTICLE_REFERENCE", matches = ".+")
    void matchesNativeManualCapacityConversion() throws Exception {
        for (final var entry : fixture("native-manual-capacity-result.json").getAsJsonArray("cases")) {
            final var row = entry.getAsJsonObject();
            final String input = row.get("value").getAsString();
            final float value = switch (input) {
                case "inf" -> Float.POSITIVE_INFINITY;
                case "-inf" -> Float.NEGATIVE_INFINITY;
                case "nan" -> Float.NaN;
                default -> Float.parseFloat(input);
            };
            assertEquals(row.get("capacity").getAsInt(), BedrockParticleEffect.manualCapacity(value));
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARTICLE_REFERENCE", matches = ".+")
    void matchesNativeChildFactoryTransforms() throws Exception {
        final var document = BedrockParticleEffectTest.burst();
        components(document).add("minecraft:emitter_shape_point", json("{\"offset\":[1,2,3]}"));
        final var effect = BedrockParticleEffect.read(document);
        for (final var entry : fixture("native-child-emitter-result.json").getAsJsonArray("cases")) {
            final var row = entry.getAsJsonObject();
            final var kind = BedrockParticleEvents.Kind.valueOf(row.get("kind").getAsString().toUpperCase(Locale.ROOT));
            final var request = new BedrockParticleEvents.Request(new BedrockParticleEvents.Spawn("test:child", kind, null),
                    matrix(row.getAsJsonArray("event_matrix")), new Vector3f());
            final var actual = request.emitterTransform(kind == BedrockParticleEvents.Kind.EMITTER_BOUND
                    ? new BedrockParticleAttachment(Vec3.ZERO, 180, null, null, Map.of()) : null, Vec3.ZERO);
            final var expected = matrix(row.getAsJsonArray("constructor_matrix"));
            assertArrayEquals(expected.values(), actual.values());
            final var emitter = effect.emitter(new BedrockMolang(), new Random(1), actual);
            emitter.advance(0, 10, null, (_, _, _) -> List.of());
            assertEquals(expected.position(new Vector3f(1, 2, 3)), BedrockParticleEffectTest.sample(emitter).getFirst().position());
        }
    }

    @Test
    void usesTheActorLocatorForBoundChildrenAndTheContactFrameForFallbacks() throws Exception {
        final var document = BedrockParticleEffectTest.burst();
        components(document).add("minecraft:emitter_local_space", json("{\"position\":true,\"rotation\":true}"));
        components(document).add("minecraft:emitter_shape_point", json("{\"offset\":[1,2,3]}"));
        final var contact = new BedrockParticleAttachment.Matrix(new float[] {0, 1, 0, 0, 1, 0, 0, 0, 0, 0, -1, 0, 4, 5, 6, 1});
        final var spawn = new BedrockParticleEvents.Spawn("test:child", BedrockParticleEvents.Kind.EMITTER_BOUND, null);
        final var request = new BedrockParticleEvents.Request(spawn, contact, new Vector3f());
        final var locator = new Matrix4f().translation(10, 20, 30).scale(2, 3, -4);
        final var effect = BedrockParticleEffect.read(document);
        final var bound = effect.emitter(new BedrockMolang(), new Random(1), request.emitterTransform(new BedrockParticleAttachment(Vec3.ZERO, 180, null, null, Map.of()), Vec3.ZERO));
        bound.advance(0, 10, new BedrockParticleAttachment(Vec3.ZERO, 180, locator, null, Map.of()), (_, _, _) -> List.of());
        assertEquals(new Vector3f(12, 26, 18), BedrockParticleEffectTest.sample(bound).getFirst().position());
        assertArrayEquals(locator.get(new float[16]), BedrockParticleEffectTest.sample(bound).getFirst().matrix().values(), 0F);
        final var fallback = effect.emitter(new BedrockMolang(), new Random(1), request.emitterTransform(null, Vec3.ZERO));
        fallback.advance(0, 10, null, (_, _, _) -> List.of());
        assertEquals(new Vector3f(6, 6, 3), BedrockParticleEffectTest.sample(fallback).getFirst().position());
        assertArrayEquals(contact.values(), BedrockParticleEffectTest.sample(fallback).getFirst().matrix().values());
        for (final var kind : List.of(BedrockParticleEvents.Kind.PARTICLE, BedrockParticleEvents.Kind.PARTICLE_WITH_VELOCITY)) {
            final var manual = new BedrockParticleEvents.Request(new BedrockParticleEvents.Spawn("test:child", kind, null),
                    contact, new Vector3f(7, 8, 9));
            assertArrayEquals(BedrockParticleAttachment.Matrix.IDENTITY.values(), manual.emitterTransform(null, Vec3.ZERO).values());
            final var emitter = BedrockParticleEffect.read(manual()).emitter(new BedrockMolang(), new Random(1), manual.emitterTransform(null, Vec3.ZERO));
            assertTrue(emitter.emit(manual.position(), manual.velocity(), 10));
            assertEquals(new Vector3f(4, 5, 6), BedrockParticleEffectTest.sample(emitter).getFirst().position());
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARTICLE_REFERENCE", matches = ".+")
    void usesNativeActorChildBindingOffsetsWithoutAccumulatingAncestorOffsets() throws Exception {
        final var document = BedrockParticleEffectTest.burst();
        components(document).add("minecraft:emitter_local_space", json("{\"position\":true,\"rotation\":true}"));
        components(document).add("minecraft:emitter_shape_point", json("{\"offset\":[1,2,3]}"));
        final var effect = BedrockParticleEffect.read(document);
        final Vec3 actorPosition = new Vec3(10.25, -2.5, 7.75);
        final var locator = new Matrix4f().translation(10, 20, 30).scale(2, 3, -4);
        for (final var entry : fixture("native-child-actor-context-result.json").getAsJsonArray("cases")) {
            final var row = entry.getAsJsonObject();
            // Registry-only fallback has no Java actor/locator adapter yet.
            if (!row.get("valid_handle").getAsBoolean() || !row.get("kind").getAsString().equals("emitter_bound")
                    || !row.get("binding").getAsString().equals("actor")) {
                continue;
            }
            final var parent = row.getAsJsonArray("parent_base_origin");
            final Vec3 parentOrigin = new Vec3(parent.get(0).getAsFloat(), parent.get(1).getAsFloat(), parent.get(2).getAsFloat());
            final var metadata = row.getAsJsonArray("binding_offset");
            assertEquals(new Vec3(metadata.get(0).getAsFloat(), metadata.get(1).getAsFloat(), metadata.get(2).getAsFloat()), parentOrigin);
            final var spawn = new BedrockParticleEvents.Spawn("test:child", BedrockParticleEvents.Kind.EMITTER_BOUND, null);
            final var request = new BedrockParticleEvents.Request(spawn, matrix(row.getAsJsonArray("event_matrix")), new Vector3f());
            assertArrayEquals(matrix(row.getAsJsonArray("constructor_matrix")).values(), request.emitterTransform(new BedrockParticleAttachment(Vec3.ZERO, 180, null, null, Map.of()), Vec3.ZERO).values());
            for (final boolean found : List.of(false, true)) {
                final var attachment = new BedrockParticleAttachment(actorPosition, 180, found ? locator : null, null, Map.of())
                        .withOffset(new Vec3(100, 200, 300)).withOffset(parentOrigin);
                final var emitter = effect.emitter(new BedrockMolang(), new Random(1), request.emitterTransform(new BedrockParticleAttachment(Vec3.ZERO, 180, null, null, Map.of()), Vec3.ZERO));
                emitter.advance(0, 10, attachment, (_, _, _) -> List.of());
                final var expected = found ? new Vector3f(12, 26, 18)
                        : new Vector3f((float) actorPosition.x + (float) parentOrigin.x + 1,
                                (float) actorPosition.y + (float) parentOrigin.y + 2,
                                (float) actorPosition.z + (float) parentOrigin.z + 3);
                assertEquals(expected, BedrockParticleEffectTest.sample(emitter).getFirst().position());
                assertArrayEquals(attachment.matrix(false, true).values(), attachment.withOffset(Vec3.ZERO).matrix(false, true).values());
                final var grandchild = effect.emitter(new BedrockMolang(), new Random(2), request.emitterTransform(new BedrockParticleAttachment(Vec3.ZERO, 180, null, null, Map.of()), Vec3.ZERO));
                grandchild.advance(0, 10, attachment.withOffset(emitter.baseOrigin()), (_, _, _) -> List.of());
                assertEquals(found ? new Vector3f(12, 26, 18) : new Vector3f(11.25F, -0.5F, 10.75F),
                        BedrockParticleEffectTest.sample(grandchild).getFirst().position());
            }
        }
    }

    @Test
    void fertilizerBurstKeepsIndependentVariablesAndFallsBackOnlyForRejectedEmitters() throws Exception {
        final var source = new BedrockMolang();
        source.variable("trace", 42);
        final var value = BedrockMolang.Program.parse(JsonParser.parseString("\"v.trace\""), 0);
        final var seen = new ArrayList<Float>();
        final int missing = BedrockParticlePlayback.startCopies(500, source, copy -> {
            seen.add(copy.evaluate(value, 0));
            copy.variable("trace", 0);
            return seen.size() <= 490;
        });
        assertEquals(500, seen.size());
        assertTrue(seen.stream().allMatch(initial -> initial == 42));
        assertEquals(10, missing);
        assertEquals(42, source.evaluate(value, 0));
    }

    @Test
    void serverMotionAddsToAuthoredSpeedAndScalesBothBillboardAxes() throws Exception {
        final var document = manual();
        components(document).add("minecraft:particle_initial_speed", JsonParser.parseString("[1,0,0]"));
        components(document).add("minecraft:particle_appearance_billboard", json("""
                {"size":[0.25,0.5]}"""));
        final var emitter = BedrockParticleEffect.read(document).emitter(new BedrockMolang(), new Random(2), Vec3.ZERO);
        emitter.requestServerParticle(new Vector3f(1, 2, -1), 2.5F);
        emitter.advance(50_000_000, 10, null, (_, _, _) -> List.of());
        final var particle = emitter.visuals(new BedrockParticleInterpolation.Frame(true, false, true, 1F, 1F)).getFirst();
        assertEquals(0.1F, particle.position().x(), 0.00001F);
        assertEquals(0.1F, particle.position().y(), 0.00001F);
        assertEquals(-0.05F, particle.position().z(), 0.00001F);
        assertEquals(0.625F, particle.width());
        assertEquals(1.25F, particle.height());
    }

    @Test
    void serverRequestEmitsOnceAndReleasesEvenThePermanentManualEmitter() throws Exception {
        final var document = manual();
        components(document).add("minecraft:emitter_lifetime_expression", json("""
                {"activation_expression":1,"expiration_expression":0}"""));
        components(document).add("minecraft:particle_lifetime_expression", json("""
                {"max_lifetime":0.2}"""));
        final var emitter = BedrockParticleEffect.read(document).emitter(new BedrockMolang(), new Random(2), Vec3.ZERO);
        emitter.requestServerParticle();
        emitter.advance(50_000_000, 10, null, (_, _, _) -> List.of());
        assertEquals(1, emitter.size());
        emitter.advance(50_000_000, 10, null, (_, _, _) -> List.of());
        assertEquals(1, emitter.size());
        for (int tick = 0; tick < 5; tick++) {
            emitter.advance(50_000_000, 10, null, (_, _, _) -> List.of());
        }
        assertFalse(emitter.alive());
    }

    @Test
    void emitsImmediatelyAndReevaluatesCapacityWithoutAutomaticBirths() throws Exception {
        final var document = manual();
        components(document).add("minecraft:emitter_rate_manual", json("{\"max_particles\":\"v.limit\"}"));
        final var environment = new BedrockMolang();
        final var emitter = BedrockParticleEffect.read(document).emitter(environment, new Random(2), Vec3.ZERO);
        environment.variable("limit", 1);
        assertTrue(emitter.emit(new Vector3f(1, 2, 3), new Vector3f(4, 5, 6), 10));
        assertEquals(new Vector3f(1, 2, 3), BedrockParticleEffectTest.sample(emitter).getFirst().position());
        assertFalse(emitter.emit(new Vector3f(), new Vector3f(), 10));
        environment.variable("limit", 2);
        assertTrue(emitter.emit(new Vector3f(), new Vector3f(), 10));
        emitter.advance(50_000_000, 10, null, (_, _, _) -> List.of());
        assertEquals(2, emitter.size());
        assertEquals(new Vector3f(1.2F, 2.25F, 3.3F), BedrockParticleEffectTest.sample(emitter).getFirst().position());
        assertFalse(emitter.emit(new Vector3f(), new Vector3f(), 0));
    }

    @Test
    void carriesParticlePositionAndVelocityThroughBirthTimelineAndDeath() throws Exception {
        final var document = manual();
        document.getAsJsonObject("particle_effect").add("events", json("""
                {"birth":{"particle_effect":{"effect":"test:child","type":"particle"}},
                 "step":{"particle_effect":{"effect":"test:child","type":"particle_with_velocity","pre_effect_expression":"v.child=7;"}},
                 "death":{"particle_effect":{"effect":"test:child","type":"emitter"}}}
                """));
        components(document).add("minecraft:particle_lifetime_events", json("""
                {"creation_event":"birth", "expiration_event":["death"], "timeline":{"0":"step","0.05":"step"}}
                """));
        components(document).add("minecraft:particle_lifetime_expression", json("{\"max_lifetime\":0.05}"));
        final var emitter = BedrockParticleEffect.read(document).emitter(new BedrockMolang(), new Random(2), Vec3.ZERO);
        final List<BedrockParticleEvents.Action> emitterActions = new ArrayList<>();
        emitter.dispatcher(emitterActions::add);
        assertTrue(emitter.emit(new Vector3f(1, 2, 3), new Vector3f(4, 5, 6), 10));
        final var birth = BedrockParticleEventsTest.drain(emitterActions).stream().map(action -> assertInstanceOf(BedrockParticleEvents.Request.class, action)).toList();
        assertEquals(1, birth.size());
        assertEquals(new Vector3f(1, 2, 3), birth.getFirst().position());
        assertEquals(new Vector3f(), birth.getFirst().velocity());
        emitter.advance(50_000_000, 10, null, (_, _, _) -> List.of());
        final var first = BedrockParticleEventsTest.drain(emitterActions).stream().map(action -> assertInstanceOf(BedrockParticleEvents.Request.class, action)).toList();
        assertEquals(1, first.size());
        assertEquals(new Vector3f(4, 5, 6), first.getFirst().velocity());
        assertEquals(new Vector3f(1.2F, 2.25F, 3.3F), first.getFirst().position());
        emitter.advance(1, 10, null, (_, _, _) -> List.of());
        final var last = BedrockParticleEventsTest.drain(emitterActions).stream().map(action -> assertInstanceOf(BedrockParticleEvents.Request.class, action)).toList();
        assertEquals(2, last.size());
        assertEquals(BedrockParticleEvents.Kind.PARTICLE_WITH_VELOCITY, last.getFirst().spawn().kind());
        assertEquals(BedrockParticleEvents.Kind.EMITTER, last.getLast().spawn().kind());
        assertEquals(0, emitter.size());
        assertTrue(BedrockParticleEventsTest.drain(emitterActions).isEmpty());
        final var child = new BedrockMolang();
        child.evaluate(first.getFirst().spawn().initialization(), 0);
        assertEquals(7, child.evaluate(BedrockMolang.Program.parse(JsonParser.parseString("\"v.child\""), 0), 0));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARTICLE_REFERENCE", matches = ".+")
    void playsTheTargetLavaSmokeTimelineWithManualSmokeParticles() throws Exception {
        final Path root = Path.of(System.getenv("STACKANVIL_PARTICLE_REFERENCE"), "decoded-particles");
        final var lava = BedrockParticleEffect.read(JsonParser.parseString(Files.readString(root.resolve("lava_particle.json"))).getAsJsonObject())
                .emitter(new BedrockMolang(), new Random(4), Vec3.ZERO);
        final List<BedrockParticleEvents.Action> lavaActions = new ArrayList<>();
        lava.dispatcher(lavaActions::add);
        final var smoke = BedrockParticleEffect.read(JsonParser.parseString(Files.readString(root.resolve("basic_smoke.json"))).getAsJsonObject())
                .emitter(new BedrockMolang(), new Random(5), Vec3.ZERO);
        lava.advance(50_000_000, 100, null, (_, _, _) -> List.of());
        final var requests = BedrockParticleEventsTest.drain(lavaActions).stream().map(action -> assertInstanceOf(BedrockParticleEvents.Request.class, action)).toList();
        assertEquals(2, requests.size());
        for (final var request : requests) {
            assertEquals(BedrockParticleEvents.Kind.PARTICLE_WITH_VELOCITY, request.spawn().kind());
            assertTrue(smoke.emit(request.position(), request.velocity(), 100));
        }
        assertEquals(2, smoke.size());
        assertEquals(requests.getFirst().position(), BedrockParticleEffectTest.sample(smoke).getFirst().position());
    }

    @Test
    void boundsRepeatedEventsAcrossParticlesInAnEmitterUpdate() throws Exception {
        final var document = manual();
        document.getAsJsonObject("particle_effect").add("events", json("""
                {"birth":{"sequence":[{"particle_effect":{"effect":"test:child","type":"particle"}},
                                       {"particle_effect":{"effect":"test:child","type":"particle"}}]}}
                """));
        components(document).add("minecraft:particle_lifetime_events", json("{\"creation_event\":\"birth\"}"));
        components(document).add("minecraft:emitter_rate_manual", json("{\"max_particles\":2000}"));
        final var emitter = BedrockParticleEffect.read(document).emitter(new BedrockMolang(), new Random(2), Vec3.ZERO);
        final List<BedrockParticleEvents.Action> emitterActions = new ArrayList<>();
        emitter.dispatcher(emitterActions::add);
        for (int index = 0; index < 1000; index++) {
            assertTrue(emitter.emit(new Vector3f(), new Vector3f(), 2000));
        }
        assertEquals(682, BedrockParticleEventsTest.drain(emitterActions).size());
        emitter.advance(0, 2000, null, (_, _, _) -> List.of());
        assertTrue(emitter.emit(new Vector3f(), new Vector3f(), 2000));
        assertEquals(2, BedrockParticleEventsTest.drain(emitterActions).size());
    }

    @Test
    void rejectsMalformedActions() throws Exception {
        assertThrows(IOException.class, () -> BedrockParticleEvents.read(json("{\"run\":{\"sound_effect\":{\"event_name\":[]}}}")));
        assertThrows(IOException.class, () -> BedrockParticleEvents.read(json("{\"run\":{\"randomize\":[{\"weight\":-1}]}}")));
    }

    @Test
    void executesDeeplyNestedParticleSequences() throws Exception {
        JsonObject node = json("{\"expression\":\"v.trace=42;\"}");
        for (int index = 0; index < 18; index++) {
            final var array = new JsonArray();
            array.add(node);
            node = new JsonObject();
            node.add("sequence", array);
        }
        final var events = new JsonObject();
        events.add("run", node);
        final var environment = new BedrockMolang();
        BedrockParticleEvents.read(events).run(List.of("run"), environment, new Random(1),
                new Vector3f(), new Vector3f(), _ -> fail(), _ -> fail());
        assertEquals(42, environment.evaluate(BedrockMolang.Program.parse(JsonParser.parseString("\"v.trace\""), 0), 0));
    }

    private static BedrockParticleAttachment.Matrix matrix(final JsonArray array) {
        final float[] values = new float[16];
        for (int index = 0; index < values.length; index++) {
            values[index] = array.get(index).getAsFloat();
        }
        return new BedrockParticleAttachment.Matrix(values);
    }

    private static JsonObject fixture(final String name) throws IOException {
        return JsonParser.parseString(Files.readString(Path.of(System.getenv("STACKANVIL_PARTICLE_REFERENCE"), name))).getAsJsonObject();
    }

    static JsonObject manual() {
        return json("""
                {"particle_effect":{"description":{"identifier":"test:manual","basic_render_parameters":{"material":"particles_alpha","texture":"textures/particle/test"}},
                  "components":{"minecraft:emitter_rate_manual":{"max_particles":100},
                    "minecraft:particle_lifetime_expression":{"max_lifetime":10},
                    "minecraft:particle_motion_dynamic":{},"minecraft:particle_appearance_billboard":{}}}}
                """);
    }

    private static JsonObject components(final JsonObject document) {
        return document.getAsJsonObject("particle_effect").getAsJsonObject("components");
    }

    private static JsonObject json(final String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

}
