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

import net.pistonmaster.stackanvil.particles.ParticleCollision;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockParticleCollisionEventsTest {

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARTICLE_REFERENCE", matches = ".+")
    void matchesNativeContactThresholdsFramesAndDispatchOrder() throws Exception {
        for (final var entry : fixture("native-particle-collision-events-result.json").getAsJsonArray("cases")) {
            final var row = entry.getAsJsonObject();
            final var config = row.getAsJsonObject("config");
            final var expected = row.getAsJsonObject("values");
            final List<BedrockParticleCollision.Trigger> triggers = new ArrayList<>();
            for (int index = 0; index < config.getAsJsonArray("event_limits").size(); index++) {
                triggers.add(new BedrockParticleCollision.Trigger(Integer.toString(index + 1), config.getAsJsonArray("event_limits").get(index).getAsFloat()));
            }
            final var component = new BedrockParticleCollision(new BedrockMolang.Program(1, null), number(config, "drag", 0),
                    number(config, "restitution", .5F), number(config, "radius", .1F), false, triggers);
            final var position = vector(config, "current");
            final var velocity = vector(config, "velocity");
            final var sourceVelocity = config.has("source_velocity") ? vector(config, "source_velocity") : new Vector3f(velocity);
            final var offset = config.has("origin") && !config.get("absolute").getAsBoolean() ? vector(config, "origin") : new Vector3f();
            final List<BedrockParticleCollision.Contact> contacts = new ArrayList<>();
            component.collide(vector(config, "previous"), position, velocity, 50_000_000, new BedrockMolang(),
                    new Vec3(offset.x, offset.y, offset.z), (x, y, z) -> boxes(config, x, y, z),
                    config.has("lifetime") ? config.get("lifetime").getAsLong() : 1_000_000_000,
                    _ -> sourceVelocity, contacts::add);
            final List<Integer> names = new ArrayList<>();
            for (final var contact : contacts) {
                final float[] actual = contact.transform().values();
                for (final String name : contact.names()) {
                    final var event = expected.getAsJsonArray("events").get(names.size()).getAsJsonObject();
                    names.add(Integer.parseInt(name));
                    assertEquals(event.get("id").getAsInt(), Integer.parseInt(name));
                    for (int index = 0; index < 15; index++) {
                        assertEquals(event.getAsJsonArray("matrix").get(index).getAsFloat(), actual[index]);
                    }
                    assertEquals(vector(event, "velocity"), contact.velocity());
                }
            }
            assertEquals(expected.getAsJsonArray("events").size(), names.size());
            assertEquals(vector(expected, "position"), position);
            assertEquals(vector(expected, "velocity"), velocity);
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARTICLE_REFERENCE", matches = ".+")
    void matchesNativeActorAndUnboundEventCoordinates() throws Exception {
        for (final var entry : fixture("native-particle-event-space-result.json").getAsJsonArray("cases")) {
            final var row = entry.getAsJsonObject();
            final var space = new BedrockParticleSpace(row.get("local_position").getAsBoolean(), row.get("local_rotation").getAsBoolean(), false);
            final var point = space.event(row.get("actor").getAsBoolean() && row.get("valid").getAsBoolean(),
                    vector(row, "particle_position"), vector(row, "particle_velocity"),
                    vector(row, "emitter_position"), vector(row, "emitter_velocity"));
            assertEquals(vector(row, "position"), point.position());
            assertEquals(vector(row, "velocity"), point.velocity());
        }
    }

    @Test
    void acceptsBothTriggerFormsAndClampsTheNativeMinimum() throws Exception {
        for (final float speed : new float[] {-1, 0, 1, 2, 3}) {
            final var event = new JsonObject();
            event.addProperty("event", "impact");
            event.addProperty("min_speed", speed);
            final var value = new JsonObject();
            value.add("events", event);
            assertEquals(Math.max(2, speed), BedrockParticleCollisionTest.collision(value).events().getFirst().minimumSpeed());
            final var events = new JsonArray();
            events.add(event);
            events.add(event);
            value.add("events", events);
            assertEquals(2, BedrockParticleCollisionTest.collision(value).events().size());
        }
    }

    @Test
    void dispatchesBeforeContactExpirationWithTheIncomingVelocity() throws Exception {
        final var document = BedrockParticleEffectTest.burst();
        final var components = document.getAsJsonObject("particle_effect").getAsJsonObject("components");
        components.add("minecraft:emitter_shape_point", json("{\"offset\":[0.5,0.5,0.5]}"));
        components.add("minecraft:particle_initial_speed", JsonParser.parseString("[20,1,0]"));
        components.add("minecraft:particle_motion_collision", json("""
                {"collision_radius":0.1,"coefficient_of_restitution":0.5,"expire_on_contact":true,
                 "events":[{"event":"impact","min_speed":20},{"event":"impact","min_speed":21}]}
                """));
        document.getAsJsonObject("particle_effect").add("events", json("""
                {"impact":{"particle_effect":{"effect":"test:impact","type":"particle_with_velocity"}}}
                """));
        final var emitter = BedrockParticleEffect.read(document).emitter(new BedrockMolang(), new Random(4), new Vec3(10, 0, 0));
        final List<BedrockParticleEvents.Action> emitterActions = new ArrayList<>();
        emitter.dispatcher(emitterActions::add);
        final BedrockParticleCollision.Terrain terrain = (x, y, z) -> x == 11 && y == 0 && z == 0
                ? List.of(new ParticleCollision.Box(11, 0, 0, 12, 1, 1)) : List.of();
        emitter.advance(0, 2, null, terrain);
        emitter.advance(50_000_000, 0, null, terrain);
        assertEquals(0, emitter.size());
        final var events = BedrockParticleEventsTest.drain(emitterActions).stream().map(action -> assertInstanceOf(BedrockParticleEvents.Request.class, action)).toList();
        assertEquals(2, events.size());
        for (final var event : events) {
            assertEquals(new Vector3f(20, 1, 0), event.velocity());
            assertTrue(event.position().x > 10.899F && event.position().x < 10.9F);
            assertEquals(.55F, event.position().y);
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARTICLE_REFERENCE", matches = ".+")
    void playsTheExtractedWaterDripSplashFlow() throws Exception {
        final Path root = Path.of(System.getenv("STACKANVIL_PARTICLE_REFERENCE"), "decoded-particles");
        final var drip = BedrockParticleEffect.read(JsonParser.parseString(Files.readString(root.resolve("water_drip.json"))).getAsJsonObject())
                .emitter(new BedrockMolang(), new Random(4), Vec3.ZERO);
        final List<BedrockParticleEvents.Action> dripActions = new ArrayList<>();
        drip.dispatcher(dripActions::add);
        assertTrue(drip.emit(new Vector3f(.5F, .2F, .5F), new Vector3f(0, -3, 0), 100));
        final BedrockParticleCollision.Terrain terrain = (x, y, z) -> x == 0 && y == -1 && z == 0
                ? List.of(new ParticleCollision.Box(0, -1, 0, 1, 0, 1)) : List.of();
        for (int step = 0; step < 40 && drip.size() != 0; step++) {
            drip.advance(100_000_000, 100, null, terrain);
        }
        final var events = BedrockParticleEventsTest.drain(dripActions).stream().map(action -> assertInstanceOf(BedrockParticleEvents.Request.class, action)).toList();
        assertEquals(3, events.size());
        assertEquals(0, drip.size());
        final var splash = BedrockParticleEffect.read(JsonParser.parseString(Files.readString(root.resolve("rain_splash.json"))).getAsJsonObject())
                .emitter(new BedrockMolang(), new Random(4), BedrockParticleAttachment.Matrix.IDENTITY,
                        (_, y, _) -> y >= 0 ? "minecraft:air" : "minecraft:stone");
        for (final var event : events) {
            assertTrue(splash.emit(event.position(), event.velocity(), 100));
            assertEquals(BedrockParticleEvents.Kind.PARTICLE, event.spawn().kind());
            assertEquals(new Vector3f(), event.velocity());
            assertTrue(event.position().y > .01F && event.position().y < .011F);
        }
        assertEquals(3, splash.size());
        splash.advance(50_000_000, 100, null, terrain);
        assertEquals(3, splash.size());
        for (int step = 0; step < 10 && splash.size() != 0; step++) {
            splash.advance(50_000_000, 100, null, terrain);
        }
        assertEquals(0, splash.size());
    }

    @Test
    void retainsTheEventFrameWhenCreatingTheFixedChildEmitter() throws Exception {
        final var document = BedrockParticleEffectTest.burst();
        final var components = document.getAsJsonObject("particle_effect").getAsJsonObject("components");
        components.add("minecraft:emitter_shape_point", json("{\"offset\":[1,2,3]}"));
        final var matrix = new BedrockParticleAttachment.Matrix(new float[] {0, 1, 0, 0, 1, 0, 0, 0, 0, 0, -1, 0, 4, 5, 6, 1});
        final var emitter = BedrockParticleEffect.read(document).emitter(new BedrockMolang(), new Random(4), matrix);
        emitter.advance(0, 2, null, (_, _, _) -> List.of());
        assertEquals(new Vector3f(6, 6, 3), BedrockParticleEffectTest.sample(emitter).getFirst().position());
    }

    private static List<ParticleCollision.Box> boxes(final JsonObject config, final int x, final int y, final int z) {
        final List<ParticleCollision.Box> boxes = new ArrayList<>();
        for (final var entry : config.getAsJsonArray("boxes")) {
            final var box = entry.getAsJsonArray();
            if (Math.floor(box.get(0).getAsFloat()) == x && Math.floor(box.get(1).getAsFloat()) == y && Math.floor(box.get(2).getAsFloat()) == z) {
                boxes.add(new ParticleCollision.Box(box.get(0).getAsFloat(), box.get(1).getAsFloat(), box.get(2).getAsFloat(),
                        box.get(3).getAsFloat(), box.get(4).getAsFloat(), box.get(5).getAsFloat()));
            }
        }
        return boxes;
    }

    private static JsonObject json(final String value) {
        return JsonParser.parseString(value).getAsJsonObject();
    }

    private static float number(final JsonObject value, final String name, final float fallback) {
        return value.has(name) ? value.get(name).getAsFloat() : fallback;
    }

    private static JsonObject fixture(final String name) throws Exception {
        return JsonParser.parseString(Files.readString(Path.of(System.getenv("STACKANVIL_PARTICLE_REFERENCE"), name))).getAsJsonObject();
    }

    private static Vector3f vector(final JsonObject object, final String name) {
        final var value = object.getAsJsonArray(name);
        return new Vector3f(value.get(0).getAsFloat(), value.get(1).getAsFloat(), value.get(2).getAsFloat());
    }

}
