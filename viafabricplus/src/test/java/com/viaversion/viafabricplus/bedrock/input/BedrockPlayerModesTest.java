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
package com.viaversion.viafabricplus.bedrock.input;

import com.viaversion.viafabricplus.bedrock.MinecraftFixture;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalReplayContext;
import net.pistonmaster.stackanvil.movement.PhysicalReplayHistory;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalState;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.model.PlayerModeMessage;
import net.pistonmaster.stackanvil.movement.PlayerModeTiming;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.AbilitiesIndex;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.SerializedAbilitiesData_SerializedAbilitiesLayer;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BedrockPlayerModesTest {

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void historicalLocalModesDoNotChangeRemoteQueriesOrEscapeTheReplayScope() {
        final var local = mock(LocalPlayer.class);
        final var remote = mock(Player.class);
        final var client = mock(Minecraft.class);
        client.player = local;
        try (var _ = MinecraftFixture.use(client)) {
            assertEquals(GameType.CREATIVE, PhysicalReplayContext.gameMode(local, GameType.CREATIVE));
            try (var _ = PhysicalReplayContext.enter(null, null, Set.of(local, remote))) {
                assertEquals(GameType.CREATIVE, PhysicalReplayContext.gameMode(local, GameType.CREATIVE));
                for (final var historical : GameType.values()) {
                    PhysicalReplayContext.restoreGameMode(historical);
                    assertEquals(historical, PhysicalReplayContext.gameMode(local, GameType.CREATIVE));
                    assertEquals(historical, PhysicalReplayContext.gameMode(GameType.CREATIVE));
                    assertEquals(GameType.ADVENTURE, PhysicalReplayContext.gameMode(remote, GameType.ADVENTURE));
                }
            }
            assertEquals(GameType.CREATIVE, PhysicalReplayContext.gameMode(local, GameType.CREATIVE));
            assertEquals(GameType.ADVENTURE, PhysicalReplayContext.gameMode(remote, GameType.ADVENTURE));
            assertFalse(PhysicalReplayContext.replaying());
        }
    }

    @Test
    void replaysModeEventsBeforeTheirFollowingInputsAndPreservesHistoricalOwners() {
        final var actor = new Actor();
        for (int i = 0; i < 6; i++) {
            actor.tick(i);
        }
        assertEquals(12, actor.position);
        // Live delivery has already changed today's state. It must not overwrite old layers.
        actor.mode = BedrockPlayerModes.transition(actor.mode, 1);
        actor.mode = BedrockPlayerModes.transition(actor.mode, 0);
        final var survival = new PlayerModeTiming(101, 105, 5, 100, 1, 2).locate(0, 5);
        final var creative = new PlayerModeTiming(103, 105, 5, 100, 3, 4).locate(0, 5);
        actor.history.schedule(survival.frame(), _ -> true, () -> actor.mode = BedrockPlayerModes.transition(actor.mode, 0), survival.dirty());
        actor.history.schedule(creative.frame(), _ -> true, () -> actor.mode = BedrockPlayerModes.transition(actor.mode, 1), creative.dirty());
        assertTrue(actor.history.replay());
        assertEquals(8, actor.position);
        assertFalse(actor.mode.abilities().getBooleanValue(AbilitiesIndex.Flying));
        assertFalse(actor.mode.abilities().getBooleanValue(AbilitiesIndex.Invulnerable));
        assertEquals(0, actor.mode.portalDuration());
        actor.history.schedule(1, _ -> true, () -> actor.position = 0, true);
        assertTrue(actor.history.replay());
        assertEquals(6, actor.position);
        assertFalse(actor.history.replay());
    }

    @Test
    void keepsReplayOverridesPrivateAndDoesNotAdmitAbilityStateTwice() {
        final var live = state();
        final var changed = BedrockPlayerModes.transition(live, 6);
        try (var _ = PhysicalReplayContext.enter(null, null, Set.of())) {
            PhysicalReplayContext.restorePlayerMode(changed);
            assertSame(changed, PhysicalReplayContext.playerMode(live));
            PhysicalReplayContext.restorePlayerMode(null);
            assertNull(PhysicalReplayContext.playerMode(live));
        }
        assertSame(live, PhysicalReplayContext.playerMode(live));
        assertTrue(live.abilities().getBooleanValue(AbilitiesIndex.Flying));
        assertFalse(live.abilities().abilityLayers().containsKey(SerializedAbilitiesData_SerializedAbilitiesLayer.Spectator));
    }

    @Test
    void rejectsStaleIdentityAndSequenceAndCapturesLocalBaseFlightWithoutFlatteningPolicy() {
        BedrockPlayerModes.clear();
        BedrockPhysicalReplay.clear();
        final var player = mock(LocalPlayer.class);
        final var client = mock(Minecraft.class);
        client.player = player;
        final var abilities = new Abilities();
        final UUID uuid = UUID.randomUUID();
        final UUID lifetime = UUID.randomUUID();
        when(player.getId()).thenReturn(10);
        when(player.getUUID()).thenReturn(uuid);
        when(player.getAbilities()).thenReturn(abilities);
        when(player.getDeltaMovement()).thenReturn(Vec3.ZERO);
        try (var _ = MinecraftFixture.use(client);
             var nativeState = mockStatic(BedrockActorState.class)) {
            nativeState.when(() -> BedrockActorState.liveLifetime(uuid)).thenReturn(lifetime);
            final var message = new PlayerModeMessage(10, uuid, lifetime, 1, state(), false, null);
            BedrockPlayerModes.receive(player, message);
            assertTrue(abilities.flying);
            final var before = PhysicalState.builder(player);
            BedrockPlayerModes.capture(player, before);
            BedrockPlayerModes.captureAbility(player, before, Field.FLYING, abilities.flying, value -> abilities.flying = value);
            abilities.flying = false; // A local key toggle has not reached the proxy yet.
            final var capture = PhysicalState.builder(player);
            BedrockPlayerModes.capture(player, capture);
            BedrockPlayerModes.captureAbility(player, capture, Field.FLYING, abilities.flying, value -> abilities.flying = value);
            final var after = capture.build();
            assertTrue(after.changesSince(before.build()).isEmpty());
            try (var _ = PhysicalReplayContext.enter(null, null, Set.of())) {
                after.restore();
                assertFalse(BedrockPlayerModes.current(player).abilities().getBooleanValue(AbilitiesIndex.Flying));
            }
            BedrockPlayerModes.receive(player, message); // Duplicate delivery cannot undo that toggle.
            assertFalse(abilities.flying);
            final var spectator = BedrockPlayerModes.transition(state(), 6);
            BedrockPlayerModes.receive(player, new PlayerModeMessage(10, uuid, UUID.randomUUID(), 2, spectator, true, null));
            assertFalse(abilities.flying);
            BedrockPlayerModes.receive(player, new PlayerModeMessage(10, uuid, lifetime, 2, spectator, true, null));
            assertTrue(abilities.flying);
            assertFalse(abilities.mayfly);
            assertTrue(player.noPhysics);
            nativeState.when(() -> BedrockActorState.liveLifetime(uuid)).thenReturn(UUID.randomUUID());
            assertNull(BedrockPlayerModes.current(player));
        } finally {
            BedrockPlayerModes.clear();
        }
    }

    @Test
    void adventureRestoresItemRestrictionsEvenWhenTheServerRetainsBuildPermission() {
        final var player = mock(LocalPlayer.class);
        final var abilities = new Abilities();
        when(player.getAbilities()).thenReturn(abilities);
        final var incoming = new PlayerAbilities(10, (byte) 1, (byte) 0);
        final var base = incoming.getOrCreateLayer(SerializedAbilitiesData_SerializedAbilitiesLayer.Base);
        base.setAbility(AbilitiesIndex.Build, true);
        base.setAbility(AbilitiesIndex.Mine, true);
        try (var _ = PhysicalReplayContext.enter(null, null, Set.of(player))) {
            BedrockPlayerModes.restoreSnapshot(player, PlayerModeMessage.State.capture(0, 0, 0, incoming));
            assertTrue(abilities.mayBuild);
            BedrockPlayerModes.restoreSnapshot(player, PlayerModeMessage.State.capture(2, 0, 0, incoming));
            assertFalse(abilities.mayBuild);
            BedrockPlayerModes.restoreSnapshot(player, PlayerModeMessage.State.capture(0, 0, 0, incoming));
            assertTrue(abilities.mayBuild);
        }
    }

    @Test
    void creativeFlightGrantClearsFloorContactWithoutCancelingHorizontalMotion() {
        final var player = mock(LocalPlayer.class);
        final var abilities = new Abilities();
        when(player.getAbilities()).thenReturn(abilities);
        when(player.onGround()).thenReturn(true);
        when(player.getDeltaMovement()).thenReturn(new Vec3(.4, -.0784, .7));
        player.horizontalCollision = player.verticalCollision = player.verticalCollisionBelow = true;
        final var incoming = new PlayerAbilities(10, (byte) 1, (byte) 0);
        final var base = incoming.getOrCreateLayer(SerializedAbilitiesData_SerializedAbilitiesLayer.Base);
        base.setAbility(AbilitiesIndex.Flying, true);
        final var uuid = UUID.randomUUID();
        try (var _ = PhysicalReplayContext.enter(null, null, Set.of(player))) {
            BedrockPlayerModes.restoreUpdate(player, new PlayerModeMessage(10, uuid, uuid, 1,
                    PlayerModeMessage.State.capture(1, 0, 0, incoming), false, null));
            verify(player, never()).setOnGround(false);
            base.setAbility(AbilitiesIndex.MayFly, true);
            BedrockPlayerModes.restoreUpdate(player, new PlayerModeMessage(10, uuid, uuid, 2,
                    PlayerModeMessage.State.capture(1, 0, 0, incoming), false, null));
            verify(player).setOnGround(false);
            verify(player).setDeltaMovement(.4, 0, .7);
            assertTrue(abilities.flying && player.horizontalCollision);
            assertFalse(player.verticalCollision || player.verticalCollisionBelow);
        }
    }

    @Test
    void spectatorClearsCollisionFlagsAndOnlyClampsSmallNegativeVerticalMotion() {
        final var player = mock(LocalPlayer.class);
        for (double y : new double[]{-.2, -.0801F, Math.nextUp((double) -.0801F), -.01, -0.0, .01}) {
            reset(player);
            player.horizontalCollision = player.verticalCollision = player.verticalCollisionBelow = player.minorHorizontalCollision = true;
            when(player.getDeltaMovement()).thenReturn(new Vec3(.4, y, .7));
            BedrockPlayerModes.applyModeEffects(player, 6);
            verify(player).setOnGround(false);
            assertFalse(player.horizontalCollision || player.verticalCollision || player.verticalCollisionBelow || player.minorHorizontalCollision);
            if (y < 0 && y > -.0801F) {
                verify(player).setDeltaMovement(.4, 0, .7);
            } else {
                verify(player, never()).setDeltaMovement(anyDouble(), anyDouble(), anyDouble());
            }
        }
    }

    @Test
    void miningStartNeedsTheMineAbilityOrTheHeldItemThatMayBreakTheBlock() {
        final var abilities = new PlayerAbilities(10, (byte) 0, (byte) 0);
        abilities.getOrCreateLayer(SerializedAbilitiesData_SerializedAbilitiesLayer.Base).setAbility(AbilitiesIndex.Mine, true);
        final var miner = PlayerModeMessage.State.capture(0, 0, 0, abilities);
        assertFalse(BedrockPlayerModes.miningRestricted(miner, false));

        // A visitor-style policy layer turns Mine off above the survival Base layer.
        abilities.getOrCreateLayer(SerializedAbilitiesData_SerializedAbilitiesLayer.Commands).setAbility(AbilitiesIndex.Mine, false);
        final var visitor = PlayerModeMessage.State.capture(0, 0, 0, abilities);
        assertTrue(BedrockPlayerModes.miningRestricted(visitor, false));
        assertFalse(BedrockPlayerModes.miningRestricted(visitor, true));
        // Without a native mode update, Java's own restriction stays in charge.
        assertFalse(BedrockPlayerModes.miningRestricted((PlayerModeMessage.State) null, false));
    }

    private static PlayerModeMessage.State state() {
        final var abilities = new PlayerAbilities(10, (byte) 0, (byte) 0);
        abilities.getOrCreateLayer(SerializedAbilitiesData_SerializedAbilitiesLayer.Base).setAbility(AbilitiesIndex.Flying, true);
        abilities.getOrCreateLayer(SerializedAbilitiesData_SerializedAbilitiesLayer.Commands).setAbility(AbilitiesIndex.Invulnerable, false);
        return PlayerModeMessage.State.capture(1, 0, 0, abilities);
    }

    private enum Field {

        FLYING

    }

    private record State(int position, PlayerModeMessage.State mode) {
    }

    private static final class Actor {
        private int position;
        private PlayerModeMessage.State mode = state();
        private final PhysicalReplayHistory<State> history = new PhysicalReplayHistory<>(20,
                this::capture, _ -> this.capture(), value -> {
                    this.position = value.position;
                    this.mode = value.mode;
                },
                (_, _) -> () -> {
                }, _ -> true, _ -> {
                }, _ -> {
                });

        private State capture() {
            return new State(this.position, this.mode);
        }

        private void tick(final long frame) {
            this.history.begin(frame);
            final Runnable physics = () -> this.position += this.mode.abilities().getBooleanValue(AbilitiesIndex.Flying) ? 2 : 1;
            this.history.record(physics);
            physics.run();
            this.history.complete(frame);
        }
    }

}
