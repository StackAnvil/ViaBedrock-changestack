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

import net.pistonmaster.stackanvil.particles.BedrockParticleFrames;

import com.google.gson.JsonParser;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockParticleFramesTest {

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARTICLE_REFERENCE", matches = ".+")
    void matchesNativeBatchesRemovalAndChildrenAcrossManagerFrames() throws Exception {
        final var fixture = JsonParser.parseString(Files.readString(Path.of(System.getenv("STACKANVIL_PARTICLE_REFERENCE"),
                "native-particle-manager-update-result.json"))).getAsJsonObject();
        int frames = 0;
        for (final var entry : fixture.getAsJsonArray("cases")) {
            final var row = entry.getAsJsonObject();
            final List<Node> emitters = new ArrayList<>();
            final Map<Integer, Node> nodes = new HashMap<>();
            for (int id = 0; id < 3; id++) {
                final Node node = new Node(id);
                emitters.add(node);
                nodes.put(id, node);
            }
            for (final var frame : row.getAsJsonArray("steps")) {
                frames++;
                final var step = frame.getAsJsonObject();
                final List<Receipt> actual = new ArrayList<>();
                // Native initialization and skip gates select whether a batch runs. This test compares batch semantics.
                if (step.get("index").getAsInt() > 0 && !step.get("skip").getAsBoolean()) {
                    final var batch = BedrockParticleFrames.batch(emitters, node -> node.alive,
                            node -> actual.add(new Receipt("destroyed", node.id)));
                    for (final Node node : batch) {
                        actual.add(new Receipt("update", node.id));
                        node.updates++;
                        if (node.id == row.get("spawner").getAsInt() && node.updates == 1) {
                            for (int id = 10; id < 10 + row.get("children").getAsInt(); id++) {
                                final Node child = new Node(id);
                                emitters.add(child);
                                nodes.put(id, child);
                                actual.add(new Receipt("born", id));
                            }
                        }
                        if (node.id == row.get("expires").getAsInt() && node.updates == 1) {
                            node.alive = false;
                            node.size = 0;
                            actual.add(new Receipt("expired", node.id));
                        }
                    }
                }
                final List<Receipt> expected = new ArrayList<>();
                for (final var receipt : step.getAsJsonArray("events")) {
                    final var event = receipt.getAsJsonObject();
                    for (final String kind : List.of("update", "born", "expired", "destroyed")) {
                        if (event.has(kind)) {
                            expected.add(new Receipt(kind, event.get(kind).getAsInt()));
                        }
                    }
                }
                assertEquals(expected, actual, step.toString());
                assertEquals(step.getAsJsonArray("members").asList().stream().map(value -> value.getAsInt()).toList(),
                        emitters.stream().map(node -> node.id).toList());
                for (final var expectedSize : step.getAsJsonObject("sizes").entrySet()) {
                    assertEquals(expectedSize.getValue().getAsInt(), nodes.get(Integer.parseInt(expectedSize.getKey())).size);
                }
                for (final var expectedUpdates : step.getAsJsonObject("updates").entrySet()) {
                    assertEquals(expectedUpdates.getValue().getAsInt(), nodes.get(Integer.parseInt(expectedUpdates.getKey())).updates);
                }
            }
        }
        assertEquals(80, frames);
    }

    @Test
    void retainsEmittersThatDieDuringTheirUpdateUntilTheNextBatch() throws Exception {
        final var document = BedrockParticleEffectTest.burst();
        final var components = document.getAsJsonObject("particle_effect").getAsJsonObject("components");
        components.getAsJsonObject("minecraft:emitter_rate_instant").addProperty("num_particles", 0);
        components.getAsJsonObject("minecraft:emitter_lifetime_once").addProperty("active_time", 0);
        final var emitter = BedrockParticleEffect.read(document).emitter(new BedrockMolang(), new Random(1), Vec3.ZERO);
        final var emitters = new ArrayList<>(List.of(emitter));
        final var first = BedrockParticleFrames.batch(emitters, BedrockParticleEffect.Emitter::alive, _ -> {
        });
        assertEquals(1, first.size());
        emitter.advance(1, 0, null, (_, _, _) -> List.of());
        assertFalse(emitter.alive());
        assertEquals(1, emitters.size());
        assertTrue(BedrockParticleFrames.batch(emitters, BedrockParticleEffect.Emitter::alive, _ -> {
        }).isEmpty());
        assertTrue(emitters.isEmpty());
        assertEquals(1, first.size());
    }

    private record Receipt(String kind, int id) {
    }

    private static final class Node {
        final int id;
        boolean alive = true;
        int size = 1;
        int updates;

        Node(final int id) {
            this.id = id;
        }
    }

}
