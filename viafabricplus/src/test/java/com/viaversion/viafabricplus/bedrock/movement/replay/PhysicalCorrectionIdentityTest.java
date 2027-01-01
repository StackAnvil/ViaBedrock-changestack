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
package com.viaversion.viafabricplus.bedrock.movement.replay;

import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.phys.Vec3;
import net.pistonmaster.stackanvil.movement.MovementCorrectionTiming;
import net.raphimc.viabedrock.api.model.PlayerCorrection;
import net.raphimc.viabedrock.api.model.PlayerModeMessage;
import com.viaversion.viafabricplus.bedrock.input.BedrockPlayerModes;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.api.model.ActorMotionCommand;
import net.raphimc.viabedrock.protocol.model.Position2f;
import net.raphimc.viabedrock.protocol.model.Position3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class PhysicalCorrectionIdentityTest {

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void rejectsReplacedActorsWorldsAndNativeLifetimesEvenWhenTheJavaIdIsReused() {
        try (var nativeState = mockStatic(BedrockActorState.class)) {
            final Fixture f = new Fixture();
            nativeState.when(() -> BedrockActorState.lifetime(f.uuid)).thenReturn(f.lifetime);
            nativeState.when(() -> BedrockActorState.liveLifetime(f.uuid)).thenReturn(f.lifetime);
            final var graph = f.capture(7);
            assertNotNull(graph.correctionTarget(f.boat, f.player, f.command, 7));
            nativeState.when(() -> BedrockActorState.liveLifetime(f.uuid)).thenReturn(UUID.randomUUID());
            assertNull(graph.correctionTarget(f.boat, f.player, f.command, 7));
            nativeState.when(() -> BedrockActorState.lifetime(f.uuid)).thenReturn(f.lifetime);
            nativeState.when(() -> BedrockActorState.liveLifetime(f.uuid)).thenReturn(f.lifetime);
            when(f.level.getEntity(42)).thenReturn(mock(Entity.class));
            assertNull(graph.correctionTarget(f.boat, f.player, f.command, 7));
            when(f.level.getEntity(42)).thenReturn(f.boat);
            when(f.boat.level()).thenReturn(mock(ClientLevel.class));
            assertNull(graph.correctionTarget(f.boat, f.player, f.command, 7));
            when(f.boat.level()).thenReturn(f.level);
            when(f.boat.isRemoved()).thenReturn(true);
            assertNull(graph.correctionTarget(f.boat, f.player, f.command, 7));
            when(f.boat.isRemoved()).thenReturn(false);
            assertNotNull(graph.correctionTarget(f.boat, f.player, f.command, 7));
        }
    }

    @Test
    void requiresHistoricalPrimaryControlAndTheSameContinuousControlLease() {
        try (var nativeState = mockStatic(BedrockActorState.class)) {
            final Fixture f = new Fixture();
            nativeState.when(() -> BedrockActorState.lifetime(f.uuid)).thenReturn(f.lifetime);
            nativeState.when(() -> BedrockActorState.liveLifetime(f.uuid)).thenReturn(f.lifetime);
            final var graph = f.capture(7);
            assertNotNull(graph.correctionTarget(f.boat, f.player, f.command, 7));
            assertNull(graph.correctionTarget(f.boat, f.player, f.command, 9));
            when(f.boat.getControllingPassenger()).thenReturn(null);
            assertNull(f.capture(9).correctionTarget(f.boat, f.player, f.command, 9));
            when(f.boat.getControllingPassenger()).thenReturn(f.player);
            when(f.boat.isLocalInstanceAuthoritative()).thenReturn(false);
            assertNull(f.capture(9).correctionTarget(f.boat, f.player, f.command, 9));
            when(f.boat.isLocalInstanceAuthoritative()).thenReturn(true);
            assertNotNull(f.capture(9).correctionTarget(f.boat, f.player, f.command, 9));
            assertNull(graph.correctionTarget(mock(Entity.class), f.player, f.command, 7));
        }
    }

    @Test
    void rejectsHistoricalMotionAfterVehicleLeaseLifetimeOrAuthorityChanges() {
        try (var nativeState = mockStatic(BedrockActorState.class)) {
            final Fixture f = new Fixture();
            nativeState.when(() -> BedrockActorState.lifetime(f.uuid)).thenReturn(f.lifetime);
            nativeState.when(() -> BedrockActorState.liveLifetime(f.uuid)).thenReturn(f.lifetime);
            final var motion = new ActorMotionCommand(42, f.uuid, f.lifetime, 5, f.command.timing(), new Position3f(.5F, 1, 0));
            final var graph = f.capture(7);
            assertTrue(graph.acceptsMotion(f.boat, f.player, motion, 7));
            assertFalse(graph.acceptsMotion(f.boat, f.player, motion, 9));
            nativeState.when(() -> BedrockActorState.liveLifetime(f.uuid)).thenReturn(UUID.randomUUID());
            assertFalse(graph.acceptsMotion(f.boat, f.player, motion, 7));
            nativeState.when(() -> BedrockActorState.lifetime(f.uuid)).thenReturn(f.lifetime);
            nativeState.when(() -> BedrockActorState.liveLifetime(f.uuid)).thenReturn(f.lifetime);
            when(f.boat.getControllingPassenger()).thenReturn(null);
            assertFalse(f.capture(7).acceptsMotion(f.boat, f.player, motion, 7));
            when(f.boat.getControllingPassenger()).thenReturn(f.player);
            when(f.boat.isLocalInstanceAuthoritative()).thenReturn(false);
            assertFalse(f.capture(7).acceptsMotion(f.boat, f.player, motion, 7));
        }
    }

    @Test
    void admitsMountedPlayerMotionWhileKeepingPositionCorrectionPassengerRules() {
        final ClientLevel level = mock(ClientLevel.class);
        final LocalPlayer player = mock(LocalPlayer.class, withSettings().extraInterfaces(PhysicalStateAccess.Base.class,
                PhysicalStateAccess.Living.class, PhysicalStateAccess.Player.class, PhysicalStateAccess.Local.class));
        final UUID uuid = UUID.randomUUID();
        final UUID lifetime = UUID.randomUUID();
        when(player.level()).thenReturn(level);
        when(player.getId()).thenReturn(1);
        when(player.getUUID()).thenReturn(uuid);
        when(player.getDeltaMovement()).thenReturn(Vec3.ZERO);
        when(player.isPassenger()).thenReturn(true);
        try (var nativeState = mockStatic(BedrockActorState.class);
             var modes = mockStatic(BedrockPlayerModes.class)) {
            nativeState.when(() -> BedrockActorState.lifetime(uuid)).thenReturn(lifetime);
            nativeState.when(() -> BedrockActorState.liveLifetime(uuid)).thenReturn(lifetime);
            final var modeState = PlayerModeMessage.State.capture(6, 0, 80, new PlayerAbilities(10, (byte) 0, (byte) 0));
            modes.when(() -> BedrockPlayerModes.current(player)).thenReturn(modeState);
            final var mode = new PlayerModeMessage(1, uuid, lifetime, 1, modeState, true, null);
            final var graph = PhysicalGraphState.capture(List.of(player), List.of(), 7);
            final var timing = new MovementCorrectionTiming(100, 105, 25, 100, -1);
            assertTrue(graph.acceptsMotion(player, player, new ActorMotionCommand(1, uuid, lifetime, -1, timing, Position3f.ZERO), 7));
            assertTrue(graph.acceptsMode(player, mode));
            assertFalse(graph.acceptsMode(player, new PlayerModeMessage(1, uuid, UUID.randomUUID(), 2, modeState, true, null)));
            assertNull(graph.correctionTarget(player, player, new PlayerCorrection(1, uuid, lifetime, 1, -1, timing,
                    Position3f.ZERO, Position3f.ZERO, new Position2f(0, 0), null, 1.62001F, 0, false), 7));
        }
    }

    private static final class Fixture {
        private final ClientLevel level = mock(ClientLevel.class);
        private final LocalPlayer player = mock(LocalPlayer.class);
        private final AbstractBoat boat = mock(AbstractBoat.class, withSettings().extraInterfaces(PhysicalStateAccess.Base.class, PhysicalStateAccess.Boat.class));
        private final UUID uuid = UUID.randomUUID();
        private final UUID lifetime = UUID.randomUUID();
        private final PlayerCorrection command = new PlayerCorrection(42, this.uuid, this.lifetime, 0, 5,
                new MovementCorrectionTiming(100, 105, 25, 100, -1), Position3f.ZERO, Position3f.ZERO,
                new Position2f(0F, 0F), null, 0.375F, 90F, false);

        private Fixture() {
            when(this.boat.level()).thenReturn(this.level);
            when(this.boat.getId()).thenReturn(42);
            when(this.boat.getUUID()).thenReturn(this.uuid);
            when(this.boat.getDeltaMovement()).thenReturn(Vec3.ZERO);
            when(this.boat.getControllingPassenger()).thenReturn(this.player);
            when(this.boat.isLocalInstanceAuthoritative()).thenReturn(true);
            when(this.player.getUUID()).thenReturn(UUID.randomUUID());
            when(this.level.getEntity(42)).thenReturn(this.boat);
        }

        private PhysicalGraphState capture(final long lease) {
            return PhysicalGraphState.capture(List.of(this.boat), List.of(), lease);
        }
    }

}
