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
package com.viaversion.viafabricplus.bedrock.render;

import net.pistonmaster.cubeconverter.molang.runtime.value.MolangColor;
import com.google.gson.JsonParser;
import com.viaversion.viafabricplus.bedrock.input.BedrockPlayerModes;
import net.minecraft.SharedConstants;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.api.model.NativeAgentAnimation;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

final class BedrockActorStateTest {

    @Test
    void agentAnimationExpiresOffscreenAndCannotFollowTheReusedRuntimeId() {
        final UUID local = UUID.randomUUID();
        final var agent = new NativeActorMessage.Snapshot(UUID.randomUUID(), UUID.randomUUID(), false, 17,
                "minecraft:agent", "", 1F, Set.of(), 0, 0, null, Map.of());
        try {
            BedrockActorState.apply(agent, local);
            BedrockActorState.applyAgentCue(new NativeAgentAnimation(17, agent.lifetime(), false, 3));
            BedrockActorState.tick();
            assertEquals(2F, BedrockActorState.agentVariables(agent).get("agent.anim_state"));
            assertEquals(2F, BedrockActorState.agentVariables(agent).get("agent.swinganimationtick"));
            assertEquals(3F, BedrockActorState.agentVariables(agent).get("agent.swinganimationduration"));
            BedrockActorState.tick();
            BedrockActorState.tick();
            assertEquals(1F, BedrockActorState.agentVariables(agent).get("agent.anim_state"));
            final var shrug = new NativeAgentAnimation(17, agent.lifetime(), true, 6);
            BedrockActorState.applyAgentCue(shrug);
            for (int tick = 0; tick < 29; tick++) {
                BedrockActorState.tick();
            }
            assertEquals(3F, BedrockActorState.agentVariables(agent).get("agent.anim_state"));
            BedrockActorState.apply(new NativeActorMessage.Remove(agent.uuid(), agent.lifetime(), false), local);
            final var next = new NativeActorMessage.Snapshot(agent.uuid(), UUID.randomUUID(), false, 17,
                    "minecraft:agent", "", 1F, Set.of(), 0, 0, null, Map.of());
            BedrockActorState.apply(next, local);
            BedrockActorState.applyAgentCue(shrug);
            assertEquals(1F, BedrockActorState.agentVariables(next).get("agent.anim_state"));
        } finally {
            BedrockActorState.clear();
        }
    }

    @Test
    void localImmobilityStopsMotionUntilTheServerClearsItWithoutChangingContact() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final LocalPlayer player = mock(LocalPlayer.class);
        final UUID id = UUID.randomUUID();
        final UUID lifetime = UUID.randomUUID();
        when(player.getUUID()).thenReturn(id);
        try {
            BedrockActorState.apply(snapshot(id, lifetime, Set.of(ActorFlags.NOAI), null), null);
            assertTrue(BedrockPlayerModes.holdIfImmobile(player));
            assertFalse(player.verticalCollision);
            player.verticalCollision = true;
            assertTrue(BedrockPlayerModes.holdIfImmobile(player));
            assertTrue(player.verticalCollision);
            BedrockActorState.apply(snapshot(id, lifetime, Set.of(), null), null);
            assertFalse(BedrockPlayerModes.holdIfImmobile(player));
            verify(player, times(2)).setDeltaMovement(Vec3.ZERO);
        } finally {
            BedrockActorState.clear();
        }
    }

    @Test
    void usesNativeBlockingFlagsAcrossActorReplacementAndRemoval() {
        final UUID player = UUID.randomUUID();
        final UUID lifetime = UUID.randomUUID();
        final UUID replacement = UUID.randomUUID();
        try {
            assertTrue(BedrockActorState.isBlocking(player, true));
            assertFalse(BedrockActorState.isBlocking(player, false));
            BedrockActorState.apply(snapshot(player, lifetime, Set.of(ActorFlags.BLOCKING, ActorFlags.TRANSITION_BLOCKING), null), null);
            assertTrue(BedrockActorState.isBlocking(player, false));
            BedrockActorState.apply(snapshot(player, replacement, Set.of(ActorFlags.BLOCKED_USING_SHIELD), null), null);
            BedrockActorState.apply(new NativeActorMessage.Remove(player, lifetime, false), null);
            assertFalse(BedrockActorState.isBlocking(player, true));
            BedrockActorState.apply(new NativeActorMessage.Remove(player, replacement, false), null);
            assertTrue(BedrockActorState.isBlocking(player, true));
            BedrockActorState.clear();
            assertFalse(BedrockActorState.isBlocking(player, false));
        } finally {
            BedrockActorState.clear();
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_BLOCKING_REFERENCE", matches = ".+")
    void matchesNativeBlockingQueryInstructions() throws Exception {
        final var fixture = JsonParser.parseString(Files.readString(Path.of(System.getenv("STACKANVIL_BLOCKING_REFERENCE"), "native-blocking-query.json"))).getAsJsonObject();
        final UUID player = UUID.randomUUID();
        final UUID lifetime = UUID.randomUUID();
        try {
            for (final var entry : fixture.getAsJsonArray("cases")) {
                final var row = entry.getAsJsonObject();
                final var flags = EnumSet.noneOf(ActorFlags.class);
                for (final var flag : row.getAsJsonArray("flags")) {
                    flags.add(ActorFlags.getByValue(flag.getAsInt()));
                }
                BedrockActorState.clear();
                if (row.get("actor").getAsBoolean()) {
                    BedrockActorState.apply(snapshot(player, lifetime, flags, null), null);
                }
                assertEquals(row.get("blocking").getAsBoolean(), BedrockActorState.isBlocking(player, false));
            }
            assertEquals(64, fixture.getAsJsonArray("cases").size());
        } finally {
            BedrockActorState.clear();
        }
    }

    @Test
    void updatesFlagsAndColorWithoutRetainingTheProtocolPlayerObject() {
        final UUID player = UUID.randomUUID();
        final UUID lifetime = UUID.randomUUID();
        try {
            assertFalse(BedrockActorState.isCharging(player));
            BedrockActorState.apply(snapshot(player, lifetime, true, 0xFF102030), null);
            assertTrue(BedrockActorState.isCharging(player));
            final var prior = BedrockActorState.spellColor(player, lifetime);
            BedrockActorState.apply(snapshot(player, lifetime, false, 0x4080A0FF), null);
            assertFalse(BedrockActorState.isCharging(player));
            assertNotEquals(prior, BedrockActorState.spellColor(player, lifetime));
            assertEquals(16 / 255F, prior.r());
            final UUID replacement = UUID.randomUUID();
            BedrockActorState.apply(snapshot(player, replacement, true, 0xFFABCDEF), null);
            BedrockActorState.apply(new NativeActorMessage.Remove(player, lifetime, false), null);
            assertEquals(MolangColor.ZERO, BedrockActorState.spellColor(player, lifetime));
            assertEquals(0xAB / 255F, BedrockActorState.spellColor(player, replacement).r());
            BedrockActorState.apply(new NativeActorMessage.Remove(player, replacement, false), null);
            assertNull(BedrockActorState.lifetime(player));
            assertEquals(MolangColor.ZERO, BedrockActorState.spellColor(player, replacement));
        } finally {
            BedrockActorState.clear();
        }
    }

    @Test
    void mapsTheLocalAvatarAndClearsItsRuntimeIdentity() {
        final UUID player = UUID.randomUUID();
        final var source = snapshot(UUID.randomUUID(), UUID.randomUUID(), true, null);
        try {
            final var local = new NativeActorMessage.Snapshot(source.uuid(), source.lifetime(), true, source.runtimeId(), source.identifier(), source.name(),
                    source.scale(), source.flags(), source.variant(), source.markVariant(), source.spellColor(), source.properties());
            BedrockActorState.apply(local, player);
            assertSame(local, BedrockActorState.state(player));
            assertSame(local, BedrockActorState.stateByRuntimeId(local.runtimeId()));
            BedrockActorState.clear();
            assertNull(BedrockActorState.state(player));
            assertNull(BedrockActorState.stateByRuntimeId(local.runtimeId()));
        } finally {
            BedrockActorState.clear();
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_ITEM_ACTIONS", matches = ".+")
    void matchesCapturedNativeChargingTransitions() throws Exception {
        final var fixture = JsonParser.parseString(Files.readString(Path.of(System.getenv("STACKANVIL_ITEM_ACTIONS"), "native-charging.json"))).getAsJsonArray();
        final UUID player = UUID.randomUUID();
        final UUID lifetime = UUID.randomUUID();
        try {
            for (final var entry : fixture) {
                final var row = entry.getAsJsonObject();
                BedrockActorState.clear();
                if (row.get("actor").getAsBoolean()) {
                    BedrockActorState.apply(snapshot(player, lifetime, row.get("charging").getAsBoolean(), null), null);
                }
                assertEquals(row.get("value").getAsFloat() != 0F, BedrockActorState.isCharging(player));
            }
        } finally {
            BedrockActorState.clear();
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARTICLE_REFERENCE", matches = ".+")
    void matchesNativeSpellColorWithTypedCoreMetadata() throws Exception {
        final var fixture = JsonParser.parseString(Files.readString(Path.of(System.getenv("STACKANVIL_PARTICLE_REFERENCE"), "native-spellcolor-query-result.json"))).getAsJsonObject();
        final UUID player = UUID.randomUUID();
        try {
            for (final var entry : fixture.getAsJsonArray("cases")) {
                final var row = entry.getAsJsonObject();
                final var actor = new Entity(null, 1, 2, "minecraft:player", 3, player, EntityTypes26_4.PLAYER);
                final int color = (int) row.get("argb").getAsLong();
                final int kind = row.get("type").getAsInt();
                final Object payload = switch (kind) {
                    case 0 -> (byte) color;
                    case 1 -> (short) color;
                    case 2 -> color;
                    case 3 -> (float) color;
                    case 7 -> (long) color;
                    case 8 -> new Position3f(0, 0, 0);
                    default -> throw new AssertionError(kind);
                };
                if (row.get("metadata").getAsBoolean() && row.get("span_bytes").getAsInt() >= 0x270) {
                    actor.entityData().put(ActorDataIds.DATA_SPELL_CASTING_COLOR,
                            new EntityData(ActorDataIds.DATA_SPELL_CASTING_COLOR.getValue(), EntityDataTypesBedrock.values()[kind], payload));
                }
                final var snapshot = actor.nativeActorSnapshot();
                BedrockActorState.clear();
                if (row.get("actor").getAsBoolean()) {
                    BedrockActorState.apply(snapshot, null);
                }
                final var actual = BedrockActorState.spellColor(player, snapshot.lifetime());
                final var expected = row.getAsJsonArray("rgba");
                assertEquals(expected.get(0).getAsFloat(), actual.r());
                assertEquals(expected.get(1).getAsFloat(), actual.g());
                assertEquals(expected.get(2).getAsFloat(), actual.b());
                assertEquals(expected.get(3).getAsFloat(), actual.a());
            }
            assertEquals(1504, fixture.getAsJsonArray("cases").size());
        } finally {
            BedrockActorState.clear();
        }
    }

    @Test
    void resolvesNativeUniqueIdsAcrossCodecAndLifetimeReplacement() {
        final UUID local = UUID.randomUUID();
        final UUID wire = UUID.randomUUID();
        final UUID lifetime = UUID.randomUUID();
        final var legacy = snapshot(wire, lifetime, false, null);
        final var identified = new NativeActorMessage.Snapshot(wire, lifetime, true, legacy.runtimeId(),
                legacy.identifier(), legacy.name(), legacy.scale(), legacy.flags(), legacy.variant(),
                legacy.markVariant(), legacy.spellColor(), legacy.properties(), -17L);
        try {
            BedrockActorState.apply(identified, local);
            assertEquals(local, BedrockActorState.uuidByUniqueId(-17));
            assertTrue(BedrockActorState.supportsUniqueIds());
            assertNull(BedrockActorState.uuidByUniqueId(identified.runtimeId()));
            BedrockActorState.apply(new NativeActorMessage.Remove(wire, UUID.randomUUID(), true), local);
            assertEquals(local, BedrockActorState.uuidByUniqueId(-17));
            BedrockActorState.apply(new NativeActorMessage.Snapshot(wire, lifetime, true, legacy.runtimeId(),
                    legacy.identifier(), legacy.name(), legacy.scale(), legacy.flags(), legacy.variant(),
                    legacy.markVariant(), legacy.spellColor(), legacy.properties()), local);
            assertNull(BedrockActorState.uuidByUniqueId(-17));
            assertFalse(BedrockActorState.supportsUniqueIds());
            BedrockActorState.apply(identified, local);
            assertEquals(local, BedrockActorState.uuidByUniqueId(-17));
            BedrockActorState.clear();
            assertFalse(BedrockActorState.supportsUniqueIds());
            assertNull(BedrockActorState.uuidByUniqueId(-17));
        } finally {
            BedrockActorState.clear();
        }
    }

    private static NativeActorMessage.Snapshot snapshot(final UUID player, final UUID lifetime, final boolean charging, final Integer color) {
        return snapshot(player, lifetime, charging ? Set.of(ActorFlags.CHARGING) : Set.of(), color);
    }

    private static NativeActorMessage.Snapshot snapshot(final UUID player, final UUID lifetime, final Set<ActorFlags> flags, final Integer color) {
        return new NativeActorMessage.Snapshot(player, lifetime, false, 17, "minecraft:player", "Dinnerbone", 1F,
                flags, 0, 0, color, Map.of());
    }

}
