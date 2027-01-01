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

import net.pistonmaster.stackanvil.particles.BedrockParticleChildren;
import net.pistonmaster.stackanvil.particles.BedrockParticleFrames;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.util.Fnv1;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockParticleChildrenTest {

    @Test
    void keepsFailedSlotsInNativeGrowthOrderWhenLaterAttemptsSucceed() {
        final var children = new BedrockParticleChildren<Integer, Integer>(_ -> 7L);
        for (int index = 0; index < 8; index++) {
            assertNull(children.acquire(index, _ -> true, () -> null).child());
        }
        assertTrue(children.acquire(8, _ -> true, () -> 8).created());
        for (int index = 7; index >= 0; index--) {
            final int child = index;
            assertTrue(children.acquire(index, _ -> true, () -> child).created());
        }
        final var retired = new ArrayList<Integer>();
        children.retire(_ -> true, retired::add);
        assertEquals(List.of(8, 0, 1, 2, 3, 4, 5, 6, 7), retired);
    }

    @Test
    void dispatchesActualExpiryCallbacksInNativeBucketOrder() throws Exception {
        final var children = new BedrockParticleChildren<Integer, Child>(index -> index == 2 ? 1L : 0L);
        final var registered = new ArrayList<Child>();
        final var expired = new ArrayList<Integer>();
        for (int index = 0; index < 3; index++) {
            final int childIndex = index;
            final var child = new Child(0, new ArrayList<>());
            child.environment.addQueries(Map.of("expiry", (BedrockActorAnimation.Query) _ -> {
                expired.add(childIndex);
                return 0F;
            }));
            registered.add(child);
            children.acquire(index, registered::contains, () -> child);
        }
        children.retire(registered::contains, child -> child.emitter.expire());
        assertEquals(List.of(1, 0, 2), expired);
        assertTrue(registered.stream().noneMatch(child -> child.emitter.alive()));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_PARTICLE_CHILD_ORDER", matches = ".+")
    void matchesOriginalCacheInsertionRehashAndDestructorTraversal() throws Exception {
        final var fixture = JsonParser.parseString(Files.readString(Path.of(System.getenv("STACKANVIL_NATIVE_PARTICLE_CHILD_ORDER")))).getAsJsonObject();
        int cases = 0;
        for (final var item : fixture.getAsJsonArray("rows")) {
            final var row = item.getAsJsonObject();
            final Map<String, Long> hashes = new HashMap<>();
            final Map<String, Integer> registered = new HashMap<>();
            final var names = row.getAsJsonArray("names");
            for (int index = 0; index < names.size(); index++) {
                final String key = names.get(index).getAsString();
                hashes.put(key, Long.parseUnsignedLong(row.getAsJsonArray("hashes").get(index).getAsString()));
                if (!registered.containsKey(key)) {
                    registered.put(key, registered.size());
                }
            }
            final var children = new BedrockParticleChildren<String, Integer>(key -> hashes.get(key));
            for (final var name : names) {
                assertNull(children.acquire(name.getAsString(), _ -> true, () -> null).child());
            }
            // Successful retries run in a different order without changing the original cache traversal.
            final var retry = new ArrayList<>(registered.keySet());
            Collections.sort(retry, Comparator.reverseOrder());
            for (final String key : retry) {
                assertTrue(children.acquire(key, registered::containsValue, () -> registered.get(key)).created());
            }
            final var actual = new ArrayList<Integer>();
            children.retire(registered::containsValue, actual::add);
            final var expected = row.getAsJsonArray("retirement").asList().stream().map(value -> value.getAsInt()).toList();
            assertEquals(expected, actual, "native cache case " + cases++);
        }
        assertEquals(32, cases);
    }

    @Test
    void retainsInitializedHandlesAcrossExpiryAndRetirementWithoutAdoptingReplacements() throws Exception {
        final var children = new BedrockParticleChildren<String, Child>(BedrockParticleChildrenTest::hash);
        final List<Child> registered = new ArrayList<>();
        final var first = new Child(4, new ArrayList<>());
        final int[] factories = {0};
        final Supplier<Child> factory = () -> {
            factories[0]++;
            registered.add(first);
            return first;
        };
        assertTrue(children.acquire("effect", registered::contains, factory).created());
        first.emitter.expire();
        assertFalse(first.emitter.alive());
        final var expired = children.acquire("effect", registered::contains, factory);
        assertSame(first, expired.child());
        assertFalse(expired.created());
        registered.remove(first);
        final var replacement = new Child(4, new ArrayList<>());
        registered.add(replacement);
        assertNull(children.acquire("effect", registered::contains, factory).child());
        assertNull(children.acquire("effect", registered::contains, factory).child());
        assertEquals(1, factories[0]);
        final var otherOwner = new BedrockParticleChildren<String, Child>(BedrockParticleChildrenTest::hash);
        assertSame(replacement, otherOwner.acquire("effect", registered::contains, () -> replacement).child());
        assertNull(children.acquire("missing", registered::contains, () -> null).child());
        final var retried = children.acquire("missing", registered::contains, () -> replacement);
        assertTrue(retried.created());
        children.discard("missing", first);
        assertSame(replacement, children.acquire("missing", registered::contains, () -> fail()).child());
        children.discard("missing", replacement);
        assertTrue(children.acquire("missing", registered::contains, () -> replacement).created());
    }

    @Test
    void keepsAutomaticTargetsRegisteredWhenTheirManualCapacityIsZero() throws Exception {
        final var children = new BedrockParticleChildren<String, BedrockParticleEffect.Emitter>(BedrockParticleChildrenTest::hash);
        final var registered = new ArrayList<BedrockParticleEffect.Emitter>();
        final var emitter = BedrockParticleEffect.read(BedrockParticleEffectTest.burst())
                .emitter(new BedrockMolang(), new Random(1), Vec3.ZERO);
        final var result = children.acquire("automatic", registered::contains, () -> {
            registered.add(emitter);
            return emitter;
        });
        assertTrue(result.created());
        assertFalse(emitter.emit(new Vector3f(), new Vector3f(), 10));
        emitter.advance(0, 10, null, (_, _, _) -> List.of());
        assertEquals(2, emitter.size());
        assertSame(emitter, children.acquire("automatic", registered::contains, () -> fail()).child());
        children.retire(registered::contains, BedrockParticleEffect.Emitter::expire);
        assertEquals(2, emitter.size());
    }

    @Test
    void expiresOwnedChildrenOnRetirementAndLetsTheirParticlesDrainBeforeExpiringGrandchildren() throws Exception {
        final var parentDocument = BedrockParticleEffectTest.burst();
        final var components = parentDocument.getAsJsonObject("particle_effect").getAsJsonObject("components");
        components.getAsJsonObject("minecraft:emitter_rate_instant").addProperty("num_particles", 0);
        components.getAsJsonObject("minecraft:emitter_lifetime_once").addProperty("active_time", 0);
        final var parent = BedrockParticleEffect.read(parentDocument).emitter(new BedrockMolang(), new Random(1), Vec3.ZERO);
        final var child = new Child(4, new ArrayList<>());
        final var grandchild = new Child(4, new ArrayList<>());
        final var registered = new ArrayList<>(List.of(parent, child.emitter, grandchild.emitter));
        final var effects = new IdentityHashMap<BedrockParticleEffect.Emitter, String>();
        effects.put(parent, "parent");
        effects.put(child.emitter, "child");
        effects.put(grandchild.emitter, "grandchild");
        final var ownership = new IdentityHashMap<BedrockParticleEffect.Emitter, BedrockParticleChildren<String, BedrockParticleEffect.Emitter>>();
        registered.forEach(emitter -> ownership.put(emitter, new BedrockParticleChildren<>(BedrockParticleChildrenTest::hash)));
        ownership.get(parent).acquire("child", registered::contains, () -> child.emitter);
        ownership.get(child.emitter).acquire("grandchild", registered::contains, () -> grandchild.emitter);
        final var counts = new BedrockParticleCounts();
        effects.values().forEach(counts::created);
        final var parentCounts = new BedrockMolang();
        parentCounts.queries(counts.queries("parent"));
        child.environment.addQueries(Map.of("expiry", (BedrockActorAnimation.Query) _ -> {
            assertFalse(registered.contains(parent));
            assertEquals(0, value(parentCounts, "q.effect_emitter_count"));
            return 0F;
        }));
        assertTrue(child.emitter.emit(new Vector3f(), new Vector3f(), 10));
        parent.advance(0, 0, null, (_, _, _) -> List.of());
        final var updated = new ArrayList<BedrockParticleEffect.Emitter>();
        final Runnable frame = () -> BedrockParticleFrames.advance(registered, counts, effects::get,
                BedrockParticleEffect.Emitter::alive,
                emitter -> ownership.get(emitter).retire(registered::contains, BedrockParticleEffect.Emitter::expire),
                emitter -> {
                    updated.add(emitter);
                    emitter.advance(0, 10, null, (_, _, _) -> List.of());
                },
                BedrockParticleEffect.Emitter::size);
        frame.run();
        assertEquals(List.of(grandchild.emitter, child.emitter), registered);
        assertEquals(registered, updated);
        assertEquals(1, child.emitter.size());
        assertFalse(child.emitter.emit(new Vector3f(), new Vector3f(), 10));
        assertTrue(grandchild.emitter.alive());
        child.emitter.advance(200_000_000, 10, null, (_, _, _) -> List.of());
        child.emitter.advance(200_000_000, 10, null, (_, _, _) -> List.of());
        assertFalse(child.emitter.alive());
        updated.clear();
        frame.run();
        assertEquals(List.of(grandchild.emitter), registered);
        assertFalse(grandchild.emitter.alive());
        updated.clear();
        frame.run();
        assertTrue(registered.isEmpty());
        assertTrue(updated.isEmpty());
        assertEquals(0, value(parentCounts, "q.total_emitter_count"));
    }

    @Test
    void runsExpiryOnceBeforeClosingManualEmissionAndPreservesExistingParticles() throws Exception {
        final var trace = new ArrayList<String>();
        final var child = new Child(4, trace);
        child.environment.addQueries(Map.of("expiry", (BedrockActorAnimation.Query) _ -> {
            trace.add("expiry");
            assertTrue(child.emitter.emit(new Vector3f(7, 8, 9), new Vector3f(), 10));
            return 0F;
        }));
        child.emitter.expire();
        child.emitter.expire();
        assertEquals(List.of("expiry", "birth"), trace);
        assertEquals(1, child.emitter.size());
        assertTrue(child.emitter.alive());
        assertFalse(child.emitter.emit(new Vector3f(), new Vector3f(), 10));
        child.emitter.advance(50_000_000, 10, null, (_, _, _) -> List.of());
        assertEquals(1, child.emitter.size());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_PARTICLE_CHILD_LIFETIMES", matches = ".+")
    void matchesNativeCachedHandleAdmissionAcrossRepeatedManualRequests() throws Exception {
        int cases = 0;
        for (final var entry : fixture().getAsJsonArray("rows")) {
            final var row = entry.getAsJsonObject();
            if (!row.get("mode").getAsString().equals("dispatch")) {
                continue;
            }
            cases++;
            final var trace = new ArrayList<String>();
            final var child = new Child(row.get("capacity").getAsInt(), trace);
            final String scenario = row.get("scenario").getAsString();
            if (scenario.equals("expired")) {
                child.emitter.expire();
                trace.clear();
            }
            final var registered = new ArrayList<Child>();
            final var children = new BedrockParticleChildren<String, Child>(BedrockParticleChildrenTest::hash);
            if (!scenario.startsWith("new")) {
                children.acquire("effect", _ -> true, () -> child);
            }
            if (List.of("live", "expired").contains(scenario)) {
                registered.add(child);
            }
            for (int step = 0; step < 2; step++) {
                trace.clear();
                final var result = children.acquire("effect", registered::contains, () -> {
                    trace.add("factory");
                    if (scenario.equals("new-failed")) {
                        return null;
                    }
                    registered.add(child);
                    return child;
                });
                if (result.child() != null) {
                    child.emitter.initialize(program("q.initialize;"));
                    child.emitter.emit(new Vector3f(7, 8, 9), row.get("kind").getAsInt() == 2 ? new Vector3f(2, 3, 4) : new Vector3f(), 100);
                }
                trace.add("source");
                final var expected = row.getAsJsonArray("trace").get(step).getAsJsonArray().asList().stream()
                        .map(value -> value.getAsString()).filter(value -> !value.equals("context")).toList();
                assertEquals(expected, trace, row.toString());
            }
        }
        assertEquals(32, cases);
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_PARTICLE_CHILD_LIFETIMES", matches = ".+")
    void matchesNativeOwnerRetirementAndStaleHandleGates() throws Exception {
        int cases = 0;
        for (final var entry : fixture().getAsJsonArray("rows")) {
            final var row = entry.getAsJsonObject();
            if (!row.get("mode").getAsString().equals("retire")) {
                continue;
            }
            cases++;
            final var trace = new ArrayList<String>();
            final int capacity = row.get("capacity").getAsInt();
            final var child = new Child(capacity, trace);
            final String scenario = row.get("scenario").getAsString();
            if (scenario.equals("expired")) {
                child.emitter.expire();
            }
            child.environment.addQueries(Map.of("expiry", (BedrockActorAnimation.Query) _ -> {
                trace.add("expiry");
                child.emitter.emit(new Vector3f(7, 8, 9), new Vector3f(2, 3, 4), 100);
                return 0F;
            }));
            final var children = new BedrockParticleChildren<String, Child>(BedrockParticleChildrenTest::hash);
            children.acquire("effect", _ -> true, () -> child);
            trace.clear();
            if (!scenario.equals("shutdown")) {
                children.retire(_ -> scenario.equals("live") || scenario.equals("expired"), value -> value.emitter.expire());
            }
            final var expected = row.getAsJsonArray("trace").get(0).getAsJsonArray().asList().stream()
                    .map(value -> value.getAsString()).filter(value -> !value.equals("context") && !value.startsWith("expired_during_callback=")).toList();
            assertEquals(expected, trace, row.toString());
            assertEquals(!row.get("expiredAfterRetirement").getAsBoolean() && capacity > 0,
                    child.emitter.emit(new Vector3f(), new Vector3f(), 100));
        }
        assertEquals(14, cases);
    }

    private static long hash(final String name) {
        return Fnv1.fnv1_64(name.getBytes(StandardCharsets.UTF_8));
    }

    private static JsonObject fixture() throws Exception {
        return JsonParser.parseString(Files.readString(Path.of(System.getenv("STACKANVIL_NATIVE_PARTICLE_CHILD_LIFETIMES")))).getAsJsonObject();
    }

    private static BedrockMolang.Program program(final String expression) throws IOException {
        return BedrockMolang.Program.parse(new JsonPrimitive(expression), 0);
    }

    private static float value(final BedrockMolang environment, final String expression) {
        try {
            return environment.evaluate(program(expression), 0);
        } catch (final IOException invalid) {
            throw new AssertionError(invalid);
        }
    }

    private static final class Child {
        private final BedrockMolang environment = new BedrockMolang();
        private final BedrockParticleEffect.Emitter emitter;

        private Child(final int capacity, final List<String> trace) throws Exception {
            final var document = BedrockParticleEventsTest.manual();
            final var effect = document.getAsJsonObject("particle_effect");
            final var components = effect.getAsJsonObject("components");
            components.getAsJsonObject("minecraft:emitter_rate_manual").addProperty("max_particles", capacity);
            components.add("minecraft:particle_lifetime_expression", JsonParser.parseString("{\"max_lifetime\":0.1}"));
            components.add("minecraft:particle_lifetime_events", JsonParser.parseString("{\"creation_event\":\"birth\"}"));
            components.add("minecraft:emitter_lifetime_events", JsonParser.parseString("{\"expiration_event\":\"expiry\"}"));
            effect.add("events", JsonParser.parseString("{\"birth\":{\"expression\":\"q.birth;\"},\"expiry\":{\"expression\":\"q.expiry;\"}}"));
            this.emitter = BedrockParticleEffect.read(document).emitter(this.environment, new Random(1), Vec3.ZERO);
            this.environment.addQueries(Map.of("initialize", (BedrockActorAnimation.Query) _ -> {
                trace.add("initialize");
                return 0F;
            },
                    "birth", (BedrockActorAnimation.Query) _ -> {
                        trace.add("birth");
                        return 0F;
                    }));
        }
    }

}
