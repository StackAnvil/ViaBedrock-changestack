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
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockTeleportTravel;
import com.viaversion.viafabricplus.bedrock.movement.BedrockTeleportTravel;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.Connection;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.model.ActorMotionCommand;
import net.pistonmaster.stackanvil.movement.MovementCorrectionTiming;
import net.raphimc.viabedrock.api.model.VehiclePredictionContext;
import net.raphimc.viabedrock.protocol.model.Position3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

final class BedrockPhysicalMotionLifecycleTest {

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @AfterEach
    void clearHistory() {
        BedrockPhysicalReplay.clear();
    }

    @Test
    void appliesLiveMotionAfterTheTeleportClearsHistoryBeforeTheFollowingTick() throws Exception {
        final var f = new Fixture();
        try (var _ = MinecraftFixture.use(f.client);
             var actors = mockStatic(BedrockActorState.class)) {
            actors.when(() -> BedrockActorState.liveLifetime(f.uuid)).thenReturn(f.lifetime);
            BedrockPhysicalReplay.begin(f.player, 40);
            BedrockPhysicalReplay.motion(f.command(new Position3f(.25F, .5F, -.75F)));
            verify(f.player).lerpMotion(new Vec3(.25, .5, -.75));
            BedrockPhysicalReplay.teleport(21);
            assertTrue(f.travel.skipsTravel());
            BedrockPhysicalReplay.motion(f.command(new Position3f(-.5F, 1.25F, .125F)));
            verify(f.player).lerpMotion(new Vec3(-.5, 1.25, .125));
            assertFalse(BedrockPhysicalReplay.active());
        }
    }

    @Test
    void marksOnlyAuthoritativeTeleportsWithoutRetiringAnExistingNativeMarkerOnLocalSync() throws Exception {
        final var f = new Fixture();
        try (var _ = MinecraftFixture.use(f.client)) {
            BedrockPhysicalReplay.teleport(-1);
            BedrockPhysicalReplay.teleport(0);
            assertFalse(f.travel.skipsTravel());
            BedrockPhysicalReplay.teleport(21);
            BedrockPhysicalReplay.teleport(-2);
            assertTrue(f.travel.skipsTravel());
            f.travel.runTick(() -> {
            });
            f.client.level = mock(ClientLevel.class);
            BedrockPhysicalReplay.teleport(22);
            assertFalse(f.travel.skipsTravel());
            f.client.level = f.level;
            when(f.client.getConnection()).thenReturn(mock(ClientPacketListener.class));
            BedrockPhysicalReplay.teleport(23);
            assertFalse(f.travel.skipsTravel());
            when(f.client.getConnection()).thenReturn(f.listener);
            when(f.connection.isConnected()).thenReturn(false);
            BedrockPhysicalReplay.teleport(24);
            assertFalse(f.travel.skipsTravel());
            when(f.connection.isConnected()).thenReturn(true);
            BedrockPhysicalReplay.teleport(25);
            assertTrue(f.travel.skipsTravel());
            assertFalse(BedrockPhysicalReplay.active());
        }
    }

    @Test
    void appliesEachLiveCommandInReceiptOrderBeforeTheFirstPhysicalFrame() throws Exception {
        final var f = new Fixture();
        try (var _ = MinecraftFixture.use(f.client);
             var actors = mockStatic(BedrockActorState.class)) {
            actors.when(() -> BedrockActorState.liveLifetime(f.uuid)).thenReturn(f.lifetime);
            BedrockPhysicalReplay.clear();
            BedrockPhysicalReplay.motion(f.command(new Position3f(.25F, .5F, -.75F)));
            BedrockPhysicalReplay.motion(f.command(Position3f.ZERO));
            final var order = inOrder(f.player);
            order.verify(f.player).lerpMotion(new Vec3(.25, .5, -.75));
            order.verify(f.player).lerpMotion(Vec3.ZERO);
            assertFalse(BedrockPhysicalReplay.active());
        }
    }

    @Test
    void rejectsStaleActorWorldAndConnectionWhenNoHistoryExists() throws Exception {
        final var f = new Fixture();
        try (var _ = MinecraftFixture.use(f.client);
             var actors = mockStatic(BedrockActorState.class)) {
            actors.when(() -> BedrockActorState.liveLifetime(f.uuid)).thenReturn(UUID.randomUUID());
            BedrockPhysicalReplay.clear();
            BedrockPhysicalReplay.motion(f.command(Position3f.ZERO));
            actors.when(() -> BedrockActorState.liveLifetime(f.uuid)).thenReturn(f.lifetime);
            f.client.level = mock(ClientLevel.class);
            BedrockPhysicalReplay.motion(f.command(Position3f.ZERO));
            f.client.level = f.level;
            when(f.connection.isConnected()).thenReturn(false);
            BedrockPhysicalReplay.motion(f.command(Position3f.ZERO));
            when(f.connection.isConnected()).thenReturn(true);
            when(f.client.getConnection()).thenReturn(mock(ClientPacketListener.class));
            BedrockPhysicalReplay.motion(f.command(Position3f.ZERO));
            verify(f.player, never()).lerpMotion(any(Vec3.class));
            assertFalse(BedrockPhysicalReplay.active());
        }
    }

    @Test
    void preservesControlledVehicleIdentityAdmissionWithoutTheHistory() throws Exception {
        final var f = new Fixture();
        final var vehicle = mock(AbstractBoat.class);
        final UUID uuid = UUID.randomUUID();
        final UUID lifetime = UUID.randomUUID();
        when(f.level.getEntity(8)).thenReturn(vehicle);
        when(vehicle.level()).thenReturn(f.level);
        when(vehicle.getId()).thenReturn(8);
        when(vehicle.getUUID()).thenReturn(uuid);
        when(vehicle.getControllingPassenger()).thenReturn(f.player);
        when(vehicle.isLocalInstanceAuthoritative()).thenReturn(true);
        final var identity = new VehiclePredictionContext.Identity(8, uuid, lifetime, 12, 34);
        final var motion = new ActorMotionCommand(8, uuid, lifetime, 7,
                new MovementCorrectionTiming(100, 105, 40, 100, -1), new Position3f(.5F, .25F, -.125F));
        try (var _ = MinecraftFixture.use(f.client);
             var actors = mockStatic(BedrockActorState.class);
             var vehicles = mockStatic(BedrockVehiclePredictions.class)) {
            actors.when(() -> BedrockActorState.liveLifetime(uuid)).thenReturn(lifetime);
            vehicles.when(() -> BedrockVehiclePredictions.context(f.player)).thenReturn(new VehiclePredictionContext(7, identity));
            BedrockPhysicalReplay.clear();
            BedrockPhysicalReplay.motion(motion);
            verify(vehicle).lerpMotion(new Vec3(.5, .25, -.125));
            vehicles.when(() -> BedrockVehiclePredictions.context(f.player)).thenReturn(new VehiclePredictionContext(8, identity));
            BedrockPhysicalReplay.motion(motion);
            verify(vehicle, times(1)).lerpMotion(any(Vec3.class));
            assertFalse(BedrockPhysicalReplay.active());
        }
    }

    private static final class Fixture {
        private final Minecraft client = mock(Minecraft.class);
        private final ClientLevel level = mock(ClientLevel.class);
        private final LocalPlayer player = mock(LocalPlayer.class, withSettings().extraInterfaces(IBedrockTeleportTravel.class));
        private final BedrockTeleportTravel travel = new BedrockTeleportTravel();
        private final ClientPacketListener listener = mock(ClientPacketListener.class);
        private final Connection connection = mock(Connection.class);
        private final UUID uuid = UUID.randomUUID();
        private final UUID lifetime = UUID.randomUUID();

        private Fixture() throws Exception {
            when(((IBedrockTeleportTravel) this.player).viaFabricPlusBedrock$teleportTravel()).thenReturn(this.travel);
            this.client.player = this.player;
            this.client.level = this.level;
            final var field = LocalPlayer.class.getField("connection");
            field.setAccessible(true);
            field.set(this.player, this.listener);
            when(this.client.getConnection()).thenReturn(this.listener);
            when(this.listener.getConnection()).thenReturn(this.connection);
            when(this.connection.isConnected()).thenReturn(true);
            when(this.player.level()).thenReturn(this.level);
            when(this.player.getId()).thenReturn(1);
            when(this.player.getUUID()).thenReturn(this.uuid);
        }

        private ActorMotionCommand command(final Position3f motion) {
            return new ActorMotionCommand(1, this.uuid, this.lifetime, -1,
                    new MovementCorrectionTiming(100, 105, 40, 100, -1), motion);
        }
    }

}
