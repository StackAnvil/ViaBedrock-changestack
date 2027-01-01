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

import net.pistonmaster.cubeconverter.molang.runtime.value.MolangColor;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.Entity;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class BedrockParticleQueriesTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void refreshesExistingParticlesFromActorChangesWithoutAnotherActorRender() throws Exception {
        final var actor = mock(Entity.class);
        when(actor.isAlive()).thenReturn(true);
        when(actor.onGround()).thenReturn(true);
        when(actor.isInWater()).thenReturn(true);
        when(actor.getDeltaMovement()).thenReturn(new Vec3(.15, 0, 0));
        when(actor.getX()).thenReturn(.15);
        final var first = snapshot(2, 3, 0xFF204060, Map.of("growth", 4F, "enabled", true, "style", "wide"));
        final Map<String, Object> rendered = Map.of("ground_speed", 99F, "is_in_water", false,
                "variant", 99F, "mark_variant", 99F, "geometry_scale", 2F,
                "property", (BedrockActorAnimation.Query) _ -> 99F, "spellcolor", MolangColor.ZERO);
        final var document = BedrockParticleEffectTest.burst();
        final var components = document.getAsJsonObject("particle_effect").getAsJsonObject("components");
        components.add("minecraft:particle_initialization", JsonParser.parseString("{\"creation_expression\":\"v.local=7;\"}"));
        components.add("minecraft:particle_appearance_billboard", JsonParser.parseString("""
                {"size":["v.local+q.ground_speed+q.property('growth')+q.geometry_scale",
                         "q.is_in_water+q.variant+q.mark_variant"]}
                """));
        components.add("minecraft:particle_appearance_tinting", JsonParser.parseString("""
                {"color":["q.spellcolor.r","q.spellcolor.g","q.spellcolor.b","q.spellcolor.a"]}
                """));
        final var environment = new BedrockMolang();
        final var emitter = BedrockParticleEffect.read(document).emitter(environment, new Random(1), Vec3.ZERO);
        final var sampled = attachment(BedrockActorQueries.sample(actor, first, rendered));
        emitter.queryContext(sampled, Vec3.ZERO);
        emitter.advance(0, 10, sampled, (_, _, _) -> List.of());
        assertEquals(16, BedrockParticleEffectTest.sample(emitter).getFirst().width());
        assertEquals(6, BedrockParticleEffectTest.sample(emitter).getFirst().height());
        assertEquals(0xFF204060, BedrockParticleEffectTest.sample(emitter).getFirst().color());
        assertEquals(1, evaluate(environment, "q.has_property('growth')&&q.property('enabled')&&q.property('style')=='wide'"));
        when(actor.isAlive()).thenReturn(false);
        when(actor.onGround()).thenReturn(false);
        when(actor.isInWater()).thenReturn(false);
        when(actor.getDeltaMovement()).thenReturn(new Vec3(0, -.25, 0));
        when(actor.getX()).thenReturn(0D);
        when(actor.getY()).thenReturn(-.25);
        final var second = snapshot(4, 5, 0xFF806040, Map.of("growth", 1F));
        emitter.queryContext(attachment(BedrockActorQueries.sample(actor, second, rendered)), Vec3.ZERO);
        assertEquals(15, BedrockParticleEffectTest.sample(emitter).getFirst().width());
        assertEquals(9, BedrockParticleEffectTest.sample(emitter).getFirst().height());
        assertEquals(0xFF806040, BedrockParticleEffectTest.sample(emitter).getFirst().color());
        assertEquals(0, evaluate(environment, "q.is_alive+q.is_on_ground+q.has_property('enabled')+q.property('missing')"));
        final var captured = new BedrockMolang();
        captured.queries(BedrockParticleQueries.sample(sampled, new Vector3f(), Vec3.ZERO));
        assertEquals(3, evaluate(captured, "q.ground_speed"));
        assertEquals(4, evaluate(captured, "q.property('growth')"));
        assertEquals(99F, rendered.get("ground_speed"));
        assertThrows(UnsupportedOperationException.class, () -> sampled.queries().put("ground_speed", 0F));
    }

    @Test
    void clearsStaleNativeMetadataWhenTheCurrentActorHasNoSnapshot() throws Exception {
        final var actor = mock(Entity.class);
        when(actor.getDeltaMovement()).thenReturn(Vec3.ZERO);
        final var old = BedrockActorQueries.sample(actor, snapshot(3, 4, 0xFF123456, Map.of("growth", 7)), Map.of());
        final var current = new BedrockMolang();
        current.queries(BedrockActorQueries.sample(actor, null, old));
        assertEquals(0, evaluate(current, "q.property('growth')+q.has_property('growth')+q.variant+q.mark_variant"
                + "+q.spellcolor.r+q.spellcolor.g+q.spellcolor.b+q.spellcolor.a"));
        assertTrue(current.hasCompleteQueries());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_PARTICLE_ACTOR_QUERIES", matches = ".+")
    void matchesNativeCallbacksAfterActorMotionAndWaterChangeWithoutRendering() throws Exception {
        final var fixture = JsonParser.parseString(Files.readString(Path.of(System.getenv("STACKANVIL_NATIVE_PARTICLE_ACTOR_QUERIES")))).getAsJsonObject();
        final var actor = mock(Entity.class);
        for (final var element : fixture.getAsJsonArray("rows")) {
            final var row = element.getAsJsonObject();
            when(actor.getDeltaMovement()).thenReturn(vector(row.getAsJsonArray("motion")));
            when(actor.isInWater()).thenReturn(row.get("water").getAsBoolean());
            final var environment = new BedrockMolang();
            environment.queries(BedrockActorQueries.sample(actor, null, Map.of("ground_speed", 99F, "is_in_water", false)));
            assertEquals(row.get("ground_speed").getAsFloat(), evaluate(environment, "q.ground_speed"));
            assertEquals(row.get("is_in_water").getAsFloat(), evaluate(environment, "q.is_in_water"));
        }
        assertEquals(8, fixture.getAsJsonArray("rows").size());
    }

    private static NativeActorMessage.Snapshot snapshot(final int variant, final int markVariant,
                                                       final Integer color, final Map<String, Object> properties) {
        return new NativeActorMessage.Snapshot(UUID.randomUUID(), UUID.randomUUID(), false, 1,
                "test:actor", "", 1, Set.of(), variant, markVariant, color, properties);
    }

    @Test
    void createsAnUnboundContextWithoutLosingPreEffectVariablesOrChangingTheActor() throws Exception {
        final var queries = List.of("ground_speed", "is_in_water", "anim_time", "delta_time", "frame_alpha",
                "life_time", "distance_from_camera", "effect_emitter_count", "effect_particle_count",
                "total_emitter_count", "total_particle_count");
        final Map<String, Object> actorQueries = new HashMap<>();
        queries.forEach(name -> actorQueries.put(name, 7F));
        final int[] propertyCalls = {0};
        actorQueries.put("property", (BedrockActorAnimation.Query) _ -> {
            propertyCalls[0]++;
            return 9F;
        });
        final var actor = new BedrockMolang();
        actor.queries(actorQueries, 11, 12, 13);
        evaluate(actor, "v.parameter=q.ground_speed+q.property('growth');");
        final var captured = actor.copy();
        final var document = BedrockParticleEffectTest.burst();
        final var components = document.getAsJsonObject("particle_effect").getAsJsonObject("components");
        final var initialization = new JsonObject();
        initialization.addProperty("creation_expression", String.join(";", queries.stream()
                .map(name -> "v." + name + "=q." + name).toList()) + ";v.property=q.property('growth');");
        components.add("minecraft:emitter_initialization", initialization);
        components.add("minecraft:emitter_lifetime_once", JsonParser.parseString("""
                {"active_time":"v.duration=q.ground_speed+q.anim_time+q.delta_time;return v.parameter;"}
                """));
        final var emitter = BedrockParticleEffect.read(document).emitter(captured, new Random(1), new Vec3(3, 4, 12));
        for (final String query : queries) {
            assertEquals(0, evaluate(captured, "v." + query), query);
        }
        assertEquals(0, evaluate(captured, "v.duration+v.property"));
        assertEquals(16, evaluate(captured, "v.parameter"));
        assertEquals(1, propertyCalls[0]);
        assertFalse(captured.hasCompleteQueries());
        assertTrue(actor.hasCompleteQueries());
        assertEquals(11, evaluate(actor, "q.anim_time"));
        assertEquals(7, evaluate(actor, "q.ground_speed"));
        emitter.queryContext(attachment(actorQueries), Vec3.ZERO);
        emitter.initialize(BedrockMolang.Program.parse(new JsonPrimitive(
                "v.initialized=v.parameter+q.ground_speed+q.property('growth');"), 0));
        assertEquals(32, evaluate(captured, "v.initialized"));
        assertEquals(2, propertyCalls[0]);
    }

    @Test
    void keepsRefreshedQueriesAndVariablesWhenAnEmitterRestarts() throws Exception {
        final var document = BedrockParticleEffectTest.burst();
        final var components = document.getAsJsonObject("particle_effect").getAsJsonObject("components");
        components.remove("minecraft:emitter_lifetime_once");
        components.add("minecraft:emitter_lifetime_looping", JsonParser.parseString("{\"active_time\":0.05,\"sleep_time\":0}"));
        components.add("minecraft:emitter_initialization", JsonParser.parseString("""
                {"creation_expression":"v.creations=(v.creations??0)+1;v.speed=q.ground_speed;v.generic=q.anim_time+q.delta_time+q.life_time;"}
                """));
        final var environment = new BedrockMolang();
        environment.variable("parameter", 8);
        environment.queries(Map.of("ground_speed", 99F), 91, 92, 93);
        final var emitter = BedrockParticleEffect.read(document).emitter(environment, new Random(1), Vec3.ZERO);
        assertEquals(1, evaluate(environment, "v.creations"));
        assertEquals(0, evaluate(environment, "v.speed+v.generic"));
        final var actor = attachment(Map.of("ground_speed", 4F));
        emitter.queryContext(actor, Vec3.ZERO);
        emitter.advance(0, 0, actor, (_, _, _) -> List.of());
        emitter.advance(50_000_001, 0, actor, (_, _, _) -> List.of());
        assertEquals(2, evaluate(environment, "v.creations"));
        assertEquals(4, evaluate(environment, "v.speed"));
        assertEquals(0, evaluate(environment, "v.generic"));
        assertEquals(8, evaluate(environment, "v.parameter"));
        assertTrue(emitter.alive());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARTICLE_REFERENCE", matches = ".+")
    void matchesNativeActorQueriesCameraDistanceAndSeparateClocks() throws Exception {
        final var fixture = JsonParser.parseString(Files.readString(Path.of(System.getenv("STACKANVIL_PARTICLE_REFERENCE"),
                "native-particle-query-context-result.json"))).getAsJsonObject();
        for (final var element : fixture.getAsJsonArray("cases")) {
            final var row = element.getAsJsonObject();
            final var actor = row.get("actor_bound").getAsBoolean()
                    ? attachment(Map.of("is_in_water", row.get("water").getAsBoolean(),
                        "ground_speed", BedrockActorQueries.groundSpeed(vector(row.getAsJsonArray("motion"))),
                        "anim_time", 91F, "delta_time", 92F, "frame_alpha", 93F, "life_time", 94F)) : null;
            final var environment = new BedrockMolang();
            environment.clock(95, 96, 97);
            environment.queries(BedrockParticleQueries.sample(actor, new Vector3f((float) row.getAsJsonArray("origin").get(0).getAsDouble(),
                        (float) row.getAsJsonArray("origin").get(1).getAsDouble(), (float) row.getAsJsonArray("origin").get(2).getAsDouble()),
                    vector(row.getAsJsonArray("camera"))));
            for (final String query : List.of("ground_speed", "is_in_water", "anim_time", "delta_time", "frame_alpha", "life_time", "distance_from_camera")) {
                final String field = query.equals("distance_from_camera") ? "distance" : query;
                assertEquals(row.get(field).getAsFloat(), evaluate(environment, "q." + query));
            }
        }
    }

    @Test
    void refreshesExistingParticleQueriesWithoutResettingTheirVariables() throws Exception {
        final var document = BedrockParticleEffectTest.burst();
        final var components = document.getAsJsonObject("particle_effect").getAsJsonObject("components");
        components.add("minecraft:emitter_local_space", JsonParser.parseString("{\"position\":false}"));
        components.add("minecraft:particle_initialization", JsonParser.parseString("""
                {"creation_expression":"v.local=7;", "per_update_expression":"v.local=v.local+1;"}
                """));
        components.add("minecraft:particle_appearance_billboard", JsonParser.parseString("""
                {"size":["q.ground_speed+v.local+q.property('growth')", "q.is_in_water+q.distance_from_camera"]}
                """));
        final var emitter = BedrockParticleEffect.read(document).emitter(new BedrockMolang(), new Random(1), Vec3.ZERO);
        final var first = new BedrockParticleAttachment(new Vec3(3, 4, 12), 180, null, null,
                Map.of("ground_speed", 2F, "is_in_water", false, "property", (BedrockActorAnimation.Query) _ -> 5F));
        emitter.queryContext(first, Vec3.ZERO);
        emitter.advance(0, 10, first, (_, _, _) -> List.of());
        emitter.queryContext(first, Vec3.ZERO);
        // Both particles run their update against the emitter's shared v.local.
        assertEquals(16, BedrockParticleEffectTest.sample(emitter).getFirst().width());
        assertEquals(13, BedrockParticleEffectTest.sample(emitter).getFirst().height());
        final var second = new BedrockParticleAttachment(new Vec3(3, 4, 12), 180, null, null,
                Map.of("ground_speed", 4F, "is_in_water", true, "property", (BedrockActorAnimation.Query) _ -> 6F));
        emitter.queryContext(second, Vec3.ZERO);
        emitter.advance(50_000_000, 10, second, (_, _, _) -> List.of());
        emitter.queryContext(second, Vec3.ZERO);
        assertEquals(21, BedrockParticleEffectTest.sample(emitter).getFirst().width());
        assertEquals(14, BedrockParticleEffectTest.sample(emitter).getFirst().height());
        emitter.queryContext(null, Vec3.ZERO);
        assertEquals(11, BedrockParticleEffectTest.sample(emitter).getFirst().width());
        assertEquals(13, BedrockParticleEffectTest.sample(emitter).getFirst().height());
    }

    @Test
    void refreshesChildInitializationWithImmutableActorQuerySnapshots() throws Exception {
        final Map<String, Object> queries = new HashMap<>();
        queries.put("ground_speed", 4F);
        queries.put("property", (BedrockActorAnimation.Query) arguments -> arguments.getFirst().equals("growth") ? 7F : 0F);
        final var actor = attachment(queries);
        queries.put("ground_speed", 99F);
        final var child = new BedrockMolang();
        child.variable("local", 2);
        child.queries(BedrockParticleQueries.sample(actor, new Vector3f(3, 4, 0), Vec3.ZERO));
        assertEquals(11, evaluate(child, "q.ground_speed+q.property('growth')"));
        assertEquals(2, evaluate(child, "v.local"));
        assertEquals(5, evaluate(child, "q.distance_from_camera"));
        assertThrows(UnsupportedOperationException.class, () -> actor.queries().put("ground_speed", 5F));
    }

    private static BedrockParticleAttachment attachment(final Map<String, Object> queries) {
        return new BedrockParticleAttachment(Vec3.ZERO, 180, null, null, queries);
    }

    private static Vec3 vector(final JsonArray array) {
        return new Vec3(array.get(0).getAsDouble(), array.get(1).getAsDouble(), array.get(2).getAsDouble());
    }

    private static float evaluate(final BedrockMolang environment, final String expression) throws IOException {
        return environment.evaluate(BedrockMolang.Program.parse(new JsonPrimitive(expression), 0), 0);
    }

}
