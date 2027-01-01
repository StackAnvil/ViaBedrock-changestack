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

import net.pistonmaster.stackanvil.emotes.BedrockEmoteMessages;
import com.google.gson.JsonParser;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class BedrockEmoteQueriesTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void refreshesNativeEmotingInAnExistingAttachedParticleWithoutRetainingStaleStatus() throws Exception {
        final var entity = actor(UUID.randomUUID());
        final var snapshot = new NativeActorMessage.Snapshot(entity.getUUID(), UUID.randomUUID(), false, 1,
                "minecraft:player", "", 1, Set.of(ActorFlags.EMOTING), 0, 0, null, Map.of());
        final var effect = BedrockParticleEffectTest.burst();
        effect.getAsJsonObject("particle_effect").getAsJsonObject("components")
                .add("minecraft:particle_appearance_billboard", JsonParser.parseString("""
                    {"size":["3+q.is_emoting",1]}
                    """));
        final var environment = new BedrockMolang();
        final var emitter = BedrockParticleEffect.read(effect).emitter(environment, new Random(1), Vec3.ZERO);
        final var current = BedrockActorQueries.sample(entity, snapshot, Map.of("is_emoting", false));
        final var attachment = attachment(current);
        emitter.queryContext(attachment, Vec3.ZERO);
        emitter.advance(0, 10, attachment, (_, _, _) -> List.of());
        assertEquals(4F, BedrockParticleEffectTest.sample(emitter).getFirst().width());
        assertTrue(environment.hasCompleteQueries());
        final int population = emitter.size();
        assertTrue(population > 0);
        final var cleared = BedrockActorQueries.sample(entity, null, current);
        emitter.queryContext(attachment(cleared), Vec3.ZERO);
        assertEquals(3F, BedrockParticleEffectTest.sample(emitter).getFirst().width());
        assertEquals(population, emitter.size());
        assertEquals(true, current.get("is_emoting"));
        assertEquals(false, cleared.get("is_emoting"));
        assertTrue(environment.hasCompleteQueries());
    }

    @Test
    void keepsPlaybackStatusIndependentAcrossActorsAndRefreshesAfterMovementCancellation() throws Exception {
        final UUID first = UUID.randomUUID();
        final UUID second = UUID.randomUUID();
        final var a = actor(first);
        final var b = actor(second);
        final var animation = BedrockBoneAnimation.parse(JsonParser.parseString("""
                {"loop":true,"animation_length":10,"bones":{"root":{"position":[0,1,0]}}}
                """).getAsJsonObject());
        final var emote = new BedrockEmotes.Emote(UUID.randomUUID(), animation, BedrockEmoteMessages.read(Map.of()));
        try {
            BedrockEmotePlayback.start(first, emote, System.nanoTime(), 200);
            final var firstFrame = BedrockActorQueries.sample(a, null, Map.of());
            assertEquals(true, firstFrame.get("is_emoting"));
            assertEquals(false, BedrockActorQueries.sample(b, null, firstFrame).get("is_emoting"));
            BedrockEmotePlayback.start(second, emote, System.nanoTime(), 200);
            assertEquals(true, BedrockActorQueries.sample(b, null, Map.of()).get("is_emoting"));
            cancel(first);
            assertEquals(false, BedrockActorQueries.sample(a, null, firstFrame).get("is_emoting"));
            assertEquals(true, BedrockActorQueries.sample(b, null, Map.of()).get("is_emoting"));
            assertEquals(true, firstFrame.get("is_emoting"));
            cancel(second);
            assertEquals(false, BedrockActorQueries.sample(b, null, Map.of("is_emoting", true)).get("is_emoting"));
        } finally {
            cancel(first);
            cancel(second);
        }
    }

    @Test
    void ignoresDelayedLocalMetadataBeforePlaybackAndAfterMovementCancellation() throws Exception {
        final UUID player = UUID.randomUUID();
        final var entity = actor(player);
        final var stale = new NativeActorMessage.Snapshot(player, UUID.randomUUID(), true, 1,
                "minecraft:player", "", 1, Set.of(ActorFlags.EMOTING), 0, 0, null, Map.of());
        final var animation = BedrockBoneAnimation.parse(JsonParser.parseString("""
                {"loop":true,"animation_length":10,"bones":{"root":{"position":[0,1,0]}}}
                """).getAsJsonObject());
        final var emote = new BedrockEmotes.Emote(UUID.randomUUID(), animation, BedrockEmoteMessages.read(Map.of()));
        try {
            assertEquals(false, BedrockActorQueries.sample(entity, stale, Map.of()).get("is_emoting"));
            BedrockEmotePlayback.start(player, emote, System.nanoTime(), 200);
            final var playing = BedrockActorQueries.sample(entity, stale, Map.of());
            assertEquals(true, playing.get("is_emoting"));
            cancel(player);
            assertEquals(false, BedrockActorQueries.sample(entity, stale, playing).get("is_emoting"));
        } finally {
            cancel(player);
        }
    }

    private static Entity actor(final UUID uuid) {
        final var entity = mock(Entity.class);
        when(entity.getUUID()).thenReturn(uuid);
        when(entity.getDeltaMovement()).thenReturn(Vec3.ZERO);
        when(entity.isAlive()).thenReturn(true);
        return entity;
    }

    private static BedrockParticleAttachment attachment(final Map<String, Object> queries) {
        return new BedrockParticleAttachment(Vec3.ZERO, 0, null, new AABB(0, 0, 0, 1, 2, 1), queries);
    }

    private static void cancel(final UUID uuid) {
        BedrockEmotePlayback.sample(uuid, Vec3.ZERO, Map.of(), false, _ -> {
        }, _ -> {
        });
        BedrockEmotePlayback.sample(uuid, new Vec3(1, 0, 0), Map.of(), false, _ -> {
        }, _ -> {
        });
    }

}
