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

import net.pistonmaster.stackanvil.particles.BedrockParticleGraph;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockParticleGraphTest {

    @Test
    void waitsForNestedSharedAndCyclicDependencies() {
        final Map<String, CompletableFuture<Set<String>>> assets = new HashMap<>();
        final List<String> requested = new ArrayList<>();
        final var graph = BedrockParticleGraph.load("root", 8, name -> {
            requested.add(name);
            return assets.computeIfAbsent(name, _ -> new CompletableFuture<>());
        }, Runnable::run);
        assets.get("root").complete(Set.of("left", "right"));
        assertFalse(graph.isDone());
        assets.get("left").complete(Set.of("shared", "root"));
        assertFalse(assets.containsKey("shared"));
        assets.get("right").complete(Set.of("shared"));
        assertFalse(graph.isDone());
        assets.get("shared").complete(Set.of("left"));
        graph.join();
        assertEquals(Set.of("root", "left", "right", "shared"), Set.copyOf(requested));
        assertEquals(4, requested.size());
    }

    @Test
    void unavailableChildrenSettleTheGraphAndLimitsStopDiscovery() {
        final List<String> requested = new ArrayList<>();
        final var graph = BedrockParticleGraph.load("root", 8, name -> {
            requested.add(name);
            return name.equals("root") ? CompletableFuture.completedFuture(Set.of("missing", "child"))
                    : CompletableFuture.failedFuture(new IOException());
        }, Runnable::run);
        graph.join();
        assertEquals(3, requested.size());
        requested.clear();
        final var oversized = BedrockParticleGraph.load("0", 3, name -> {
            requested.add(name);
            return CompletableFuture.completedFuture(Set.of(Integer.toString(Integer.parseInt(name) + 1)));
        }, Runnable::run);
        assertThrows(CompletionException.class, oversized::join);
        assertEquals(List.of("0", "1", "2"), requested);
    }

    @Test
    void findsAllParsedBranchesWithoutExecutingTheirExpressions() throws Exception {
        final var document = JsonParser.parseString("""
                {"run":{"sequence":[
                    {"particle_effect":{"effect":"test:ignored","type":"emitter"},
                     "randomize":[
                        {"particle_effect":{"effect":"test:left","type":"emitter"}},
                        {"weight":0,"particle_effect":{"effect":"test:right","type":"emitter"}}]},
                    {"particle_effect":{"effect":"test:left","type":"particle"},"expression":"v.executed=1;"}]}}
                """).getAsJsonObject();
        final var events = BedrockParticleEvents.read(document);
        assertEquals(Set.of("test:left", "test:right"), events.effects());
    }

}
