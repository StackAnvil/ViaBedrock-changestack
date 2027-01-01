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

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockParticleAgingTest {

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARTICLE_REFERENCE", matches = ".+")
    void matchesNativeBirthMotionExpiryAndCapacityOrder() throws Exception {
        final var fixture = JsonParser.parseString(Files.readString(Path.of(System.getenv("STACKANVIL_PARTICLE_REFERENCE"),
                "native-particle-aging-result.json"))).getAsJsonObject();
        int updates = 0;
        for (final var entry : fixture.getAsJsonArray("cases")) {
            final var row = entry.getAsJsonObject();
            final var config = row.getAsJsonObject("config");
            final var document = BedrockParticleEffectTest.burst();
            final var components = document.getAsJsonObject("particle_effect").getAsJsonObject("components");
            components.add("minecraft:emitter_lifetime_once", json("{\"active_time\":10}"));
            if (config.get("rate").getAsString().equals("steady")) {
                components.remove("minecraft:emitter_rate_instant");
                final var steady = json("{\"spawn_rate\":20}");
                steady.add("max_particles", config.get("capacity"));
                components.add("minecraft:emitter_rate_steady", steady);
            }
            final float lifetime = (float) config.get("lifetime_nanos").getAsLong() / 1_000_000_000F;
            final var expiry = new JsonObject();
            expiry.addProperty("max_lifetime", lifetime);
            expiry.addProperty("expiration_expression", "q.expire(v.particle_age)");
            components.add("minecraft:particle_lifetime_expression", expiry);
            components.add("minecraft:particle_initialization", json("""
                    {"creation_expression":"q.born;",
                     "per_update_expression":"q.update(v.particle_age);"}
                    """));
            components.add("minecraft:emitter_shape_point", json("{\"offset\":[\"q.birth_position\",0,0]}"));
            components.add("minecraft:particle_initial_speed", JsonParser.parseString("[2,-1,0.5]"));
            components.add("minecraft:particle_motion_dynamic", json("{\"linear_acceleration\":[1,2,-0.5]}"));
            components.add("minecraft:particle_appearance_billboard", json("{\"size\":[\"v.particle_age\",1]}"));
            final List<Callback> observed = new ArrayList<>();
            final int[] born = {0};
            final var environment = new BedrockMolang();
            final var emitter = BedrockParticleEffect.read(document).emitter(environment, new Random(1), Vec3.ZERO);
            environment.queries(Map.of(
                    "birth_position", (BedrockActorAnimation.Query) _ -> born[0] + 1,
                    "born", (BedrockActorAnimation.Query) _ -> {
                        observed.add(new Callback("birth", 0));
                        return ++born[0];
                    },
                    "update", (BedrockActorAnimation.Query) args -> {
                        observed.add(new Callback("update", ((Number) args.getFirst()).floatValue()));
                        return 0;
                    },
                    "expire", (BedrockActorAnimation.Query) args -> {
                        observed.add(new Callback("expiration", ((Number) args.getFirst()).floatValue()));
                        return config.get("expire").getAsBoolean() ? 1 : 0;
                    }), 0, 0, 0);
            for (final var item : row.getAsJsonArray("steps")) {
                final var step = item.getAsJsonObject();
                observed.clear();
                final int previousBirths = born[0];
                emitter.advance(BedrockParticleInterpolation.elapsed(step.get("nanos").getAsLong()), 1000, null, (_, _, _) -> List.of());
                assertEquals(step.get("births").getAsInt(), born[0] - previousBirths, "update " + updates);
                final List<Callback> expectedCallbacks = new ArrayList<>();
                for (final var event : step.getAsJsonArray("events")) {
                    if (!event.isJsonObject()) {
                        continue;
                    }
                    final var eventObject = event.getAsJsonObject();
                    final String phase = eventObject.get("phase").getAsString();
                    if (phase.equals("birth")) {
                        expectedCallbacks.add(new Callback(phase, 0));
                    } else if (phase.equals("update") || phase.equals("expiration")) {
                        expectedCallbacks.add(new Callback(phase, Math.min((float) eventObject.get("age").getAsLong() / 1_000_000_000F, lifetime)));
                    }
                }
                assertEquals(expectedCallbacks, observed, "update " + updates);
                final var expected = step.getAsJsonArray("particles");
                final var actual = BedrockParticleEffectTest.sample(emitter);
                assertEquals(expected.size(), actual.size(), "update " + updates);
                for (int index = 0; index < expected.size(); index++) {
                    final var particle = expected.get(index).getAsJsonObject();
                    final var position = particle.getAsJsonArray("position");
                    for (int axis = 0; axis < 3; axis++) {
                        assertEquals(position.get(axis).getAsFloat(), actual.get(index).position().get(axis), "update " + updates);
                    }
                    assertEquals(Math.min((float) particle.get("age").getAsLong() / 1_000_000_000F, lifetime), actual.get(index).width());
                }
                updates++;
            }
        }
        assertEquals(360, updates);
    }

    @Test
    void separatesUpdateAndRenderExpressionsAndClampsRenderAge() throws Exception {
        final var document = BedrockParticleEffectTest.burst();
        final var components = document.getAsJsonObject("particle_effect").getAsJsonObject("components");
        components.add("minecraft:particle_initialization", json("""
                {"per_update_expression":"v.updates=(v.updates??0)+1; v.sample=v.particle_age;",
                 "per_render_expression":"v.renders=(v.renders??0)+1;"}
                """));
        components.add("minecraft:particle_lifetime_expression", json("{\"max_lifetime\":0.05}"));
        components.add("minecraft:particle_appearance_billboard", json("""
                {"size":["v.updates*100+v.renders","v.sample+v.particle_age"]}
                """));
        final var emitter = BedrockParticleEffect.read(document).emitter(new BedrockMolang(), new Random(1), Vec3.ZERO);
        emitter.advance(75_000_000, 10, null, (_, _, _) -> List.of());
        final var first = BedrockParticleEffectTest.sample(emitter).getFirst();
        // Both particles update the emitter's shared counters before the first render.
        assertEquals(201, first.width());
        assertEquals(.05F, first.height());
        assertEquals(203, BedrockParticleEffectTest.sample(emitter).getFirst().width());
        emitter.advance(0, 10, null, (_, _, _) -> List.of());
        assertEquals(0, emitter.size());
    }

    private static JsonObject json(final String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private record Callback(String phase, float age) {
    }

}
