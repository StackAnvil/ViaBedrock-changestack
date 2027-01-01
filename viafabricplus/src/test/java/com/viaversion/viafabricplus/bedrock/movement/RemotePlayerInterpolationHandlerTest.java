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
package com.viaversion.viafabricplus.bedrock.movement;

import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.injection.mixin.features.movement.RemotePlayerRotationAccess;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalReplayContext;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import net.pistonmaster.stackanvil.actors.BedrockPlayerBodyRotation;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.Connection;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.PositionPath;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.model.RemotePlayerMovement;
import net.raphimc.viabedrock.protocol.model.Position3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RemotePlayerInterpolationHandlerTest {

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void followsTheActorDurationUntilAnUnpairedJavaPathTakesOver() {
        try (var f = new Fixture()) {
            final var move = f.movement(RemotePlayerMovement.ACTOR, false);
            final var target = new Position3f(30F, 0F, 5.5F);
            assertTrue(f.handler.receive(new RemotePlayerMovement(17, f.uuid, f.lifetime, move.mode(), false,
                    target, move.rotation(), move.originOffset(), move.flags(), 30, false,
                    new RemotePlayerMovement.JavaTarget(true, 30, -move.originOffset(), 5.5, 0, 0, false))));
            for (int tick = 1; tick <= 15; tick++) {
                f.tick();
                assertEquals(tick, f.position.get().x, 0.00001);
            }
            final var path = PositionPath.of(new Vec3(4, 5, 6));
            f.handler.interpolateTo(path, 45F, 10F, true);
            f.tick();
            assertEquals(15D, f.position.get().x, 0.00001);
            verify(f.host).interpolateTo(path, 45F, 10F, true);
            verify(f.host).interpolate();
        }
    }

    @Test
    void appliesNativeFloatStepsWithoutTheHostDistanceCutoffOrPreviousPositionReset() {
        try (var f = new Fixture()) {
            assertTrue(f.handler.receive(f.movement(0, false)));
            f.handler.interpolate();
            assertEquals(.5D, f.position.get().x);
            assertEquals((double) 24.413341522216797F - 1.62001F, f.position.get().y);
            f.handler.interpolate();
            assertEquals(1D, f.position.get().x);
            f.handler.interpolate();
            assertEquals(1.5D, f.position.get().x);
            assertEquals((double) 73.24002F - 1.62001F, f.position.get().y);
            assertFalse(f.handler.hasActiveInterpolation());
            verify(f.player, times(3)).setDeltaMovement(Vec3.ZERO);
            verify(f.player, never()).snapTo(any(Vec3.class), anyFloat(), anyFloat());
            verify(f.host, never()).interpolate();
        }
    }

    @Test
    void leavesOrdinaryJavaInterpolationHistoryIntactAcrossUnpairedPackets() {
        try (var f = new Fixture()) {
            final var first = PositionPath.of(new Vec3(1, 2, 3));
            final var second = PositionPath.of(new Vec3(4, 5, 6));
            when(f.host.interpolateTo(any(), anyFloat(), anyFloat(), anyBoolean())).thenReturn(true);
            assertFalse(f.handler.receive(null));
            assertTrue(f.handler.interpolateTo(first, 1, 2, true));
            assertFalse(f.handler.receive(null));
            assertTrue(f.handler.interpolateTo(second, 3, 4, true));
            f.handler.interpolate();
            verify(f.host, never()).cancel();
            verify(f.host).interpolateTo(first, 1, 2, true);
            verify(f.host).interpolateTo(second, 3, 4, true);
            verify(f.host).interpolate();
        }
    }

    @Test
    void headOnlyReceiptAppliesRawPitchAndKeepsTheActiveMovement() {
        try (var f = new Fixture()) {
            assertTrue(f.handler.receive(f.movement(0, false)));
            f.handler.interpolate();
            assertEquals(.5D, f.position.get().x);
            clearInvocations(f.host, f.player);
            final var head = new RemotePlayerMovement(17, f.uuid, f.lifetime, 3, false,
                    new Position3f(37, 123, 19), new Position3f(-22.75F, 135, -135.25F), 1.62001F, (short) 0, 0, false,
                    new RemotePlayerMovement.JavaTarget(false, 0, 0, 0, 0, -22.5F, false));
            f.player.lerpHeadSteps = 3;
            assertTrue(f.handler.receive(head));
            assertEquals(-22.75F, f.player.getXRot());
            verify(f.player).setYRot(0F);
            assertEquals(.5D, f.position.get().x);
            assertTrue(f.handler.hasActiveInterpolation());
            f.handler.interpolate();
            assertEquals(1D, f.position.get().x);
            f.handler.interpolate();
            assertEquals(1.5D, f.position.get().x);
            assertFalse(f.handler.hasActiveInterpolation());
            verify(f.host, never()).interpolateTo(any(), anyFloat(), anyFloat(), anyBoolean());
            assertEquals(0, f.player.lerpHeadSteps);
        }
    }

    @Test
    void retainsNativePitchBeyondJavaLookLimitsAcrossMovementAndHeadOnlyUpdates() {
        try (var f = new Fixture()) {
            final var target = new RemotePlayerMovement(17, f.uuid, f.lifetime, 0, false,
                    new Position3f(.5F, 73.24002F, 4.5F), new Position3f(179F, 0F, 0F), 1.62001F,
                    (short) 0, 3, false, f.movement(0, false).javaTarget());
            assertTrue(f.handler.receive(target));
            f.tick();
            f.tick();
            f.tick();
            assertEquals(179F, f.player.getXRot());
            final var head = new RemotePlayerMovement(17, f.uuid, f.lifetime, 3, false,
                    target.position(), new Position3f(-179F, 0F, 0F), 1.62001F,
                    (short) 0, 0, false, new RemotePlayerMovement.JavaTarget(false, 0, 0, 0, 0, 0F, false));
            assertTrue(f.handler.receive(head));
            assertEquals(-179F, f.player.getXRot());
        }
    }

    @Test
    void retainsNativePitchHistoryAcrossHostNormalizationAndHeadOnlyInput() {
        try (var f = new Fixture()) {
            ((RemotePlayerRotationAccess) f.player).bedrockRemotePitch(179F);
            f.player.xRotO = 179F;
            final var target = new RemotePlayerMovement(17, f.uuid, f.lifetime, 0, false,
                    new Position3f(.5F, 73.24002F, 4.5F), new Position3f(-179F, 0F, 0F), 1.62001F,
                    (short) 0, 3, false, f.movement(0, false).javaTarget());
            assertTrue(f.handler.receive(target));
            f.tick();
            f.player.xRotO = f.player.getXRot();
            f.tick();
            // Live native component after the second interpolation step, before Java's tick normalization.
            assertEquals(-179.66666F, f.player.getXRot());
            assertEquals(179.66669F, f.handler.previousPitch());
            f.player.xRotO = -180.33331F;
            assertEquals(179.66669F, f.handler.previousPitch());
            final var head = new RemotePlayerMovement(17, f.uuid, f.lifetime, 3, false,
                    target.position(), new Position3f(-179F, 0F, 0F), 1.62001F,
                    (short) 0, 0, false, new RemotePlayerMovement.JavaTarget(false, 0, 0, 0, 0, 0F, false));
            assertTrue(f.handler.receive(head));
            assertEquals(179.66669F, f.handler.previousPitch());
            f.handler.cancel();
            f.player.xRotO = 22F;
            assertEquals(22F, f.handler.previousPitch());
        }
    }

    @Test
    void resetModesApplyImmediatelyAndPreserveTheLiveHeadAndDistinctPreviousPositions() {
        for (int mode : new int[]{1, 2}) {
            try (var f = new Fixture()) {
                f.player.setXRot(11.25F);
                f.player.setYRot(90F);
                f.player.setYHeadRot(90F);
                f.player.xRotO = 11.25F;
                f.player.yRotO = 90F;
                final Vec3 previous = f.oldPosition.get();
                assertTrue(f.handler.receive(f.movement(0, false)));
                final var reset = new RemotePlayerMovement(17, f.uuid, f.lifetime, mode, false,
                        new Position3f(.5F, 73.24002F, 4.5F), new Position3f(22.75F, 370.5F, -135.25F), 1.62001F,
                        (short) 0, 3, false, f.movement(mode, false).javaTarget());
                assertTrue(f.handler.receive(reset));
                assertEquals(new Vec3(.5D, (double) 73.24002F - 1.62001F, 4.5D), f.position.get());
                assertEquals(mode == 1 ? 0F : 22.75F, f.player.getXRot());
                assertEquals(10.5F, f.player.getYRot());
                assertEquals(11.25F, f.player.xRotO);
                assertEquals(90F, f.player.yRotO);
                assertEquals(90F, f.player.getYHeadRot());
                assertEquals(mode == 1 ? previous : f.position.get(), f.oldPosition.get());
                assertFalse(f.handler.hasActiveInterpolation());
                f.handler.interpolate();
                assertEquals(.5D, f.position.get().x);
                verify(f.player).setDeltaMovement(Vec3.ZERO);
                verify(f.host, never()).interpolate();
            }
        }
    }

    @Test
    void headOnlyMotionUsesTheRawPacketPositionAndLastCompletedNativePosition() {
        try (var f = new Fixture()) {
            assertTrue(f.handler.receive(f.movement(0, false)));
            f.tick();
            f.tick();
            assertEquals(1D, f.position.get().x);
            final var head = new RemotePlayerMovement(17, f.uuid, f.lifetime, 3, false,
                    new Position3f(37, 123, 19), new Position3f(22.75F, 135, -135.25F), 1.62001F,
                    (short) 0, 0, false, new RemotePlayerMovement.JavaTarget(false, 0, 0, 0, 0, 22.5F, false));
            assertTrue(f.handler.receive(head));
            verify(f.player).setDeltaMovement(new Vec3(36F, 123F - 48.826683044433594F, 13.5F));
            assertEquals(1D, f.position.get().x);
            assertTrue(f.handler.hasActiveInterpolation());
        }
    }

    @Test
    void packetMotionRetainsPreviousEyePrecisionAcrossTheJavaFeetConversion() {
        try (var f = new Fixture()) {
            final var source = f.movement(0, false);
            assertTrue(f.handler.receive(new RemotePlayerMovement(17, f.uuid, f.lifetime, 0, false,
                    new Position3f(1.5F, .3F, 5.5F), Position3f.ZERO, source.originOffset(), (short) 0, 3, false, source.javaTarget())));
            f.tick();
            f.tick();
            final var head = new RemotePlayerMovement(17, f.uuid, f.lifetime, 3, false,
                    new Position3f(37, .125F, 19), Position3f.ZERO, source.originOffset(),
                    (short) 0, 0, false, new RemotePlayerMovement.JavaTarget(false, 0, 0, 0, 0, 0, false));
            assertTrue(f.handler.receive(head));
            verify(f.player).setDeltaMovement(new Vec3(36F, -.07500001788139343F, 13.5F));
        }
    }

    @Test
    void bodyControlUsesTheRespawnDisplacementBeforeCopyingPreviousPosition() {
        try (var f = new Fixture()) {
            assertTrue(f.handler.receive(f.movement(0, false)));
            for (int i = 0; i < 3; i++) {
                f.tick();
            }
            final var reset = new RemotePlayerMovement(17, f.uuid, f.lifetime, 1, false,
                    new Position3f(.5F, 73.24002F, 4.5F), new Position3f(22.75F, 370.5F, -135.25F), 1.62001F,
                    (short) 0, 3, false, f.movement(1, false).javaTarget());
            assertTrue(f.handler.receive(reset));
            // Java copies its render history before interpolation; native body control still needs the pre-reset position.
            f.oldPosition.set(f.position.get());
            f.handler.interpolate();
            final var displacement = f.handler.bodyDisplacement();
            assertEquals(new Position3f(-1, 0, -1), displacement);
            float body = BedrockPlayerBodyRotation.tick(40F, f.player.getYRot(), displacement.x(), displacement.z(), false, false);
            assertEquals(62.5F, body);
            f.handler.finishBodyTick();
            assertEquals(Position3f.ZERO, f.handler.bodyDisplacement());
            for (int tick = 0; tick < 25; tick++) {
                body = BedrockPlayerBodyRotation.tick(body, 10.5F, 0, 0, false, false);
            }
            assertEquals(60.5F, body);
        }
    }

    @Test
    void historicalBodyTicksDoNotAdvanceTheLiveNativePositionHistory() {
        try (var f = new Fixture()) {
            assertTrue(f.handler.receive(f.movement(0, false)));
            f.oldPosition.set(f.position.get());
            f.handler.interpolate();
            final var displacement = f.handler.bodyDisplacement();
            assertEquals(.5F, displacement.x());
            try (var _ = PhysicalReplayContext.enter(f.level, f.connection, Set.of(f.player))) {
                assertNull(f.handler.bodyDisplacement());
                f.handler.finishBodyTick();
            }
            assertEquals(displacement, f.handler.bodyDisplacement());
            f.handler.finishBodyTick();
            assertEquals(Position3f.ZERO, f.handler.bodyDisplacement());
        }
    }

    @Test
    void queuedActorMovementResumesAfterAnImmediatePlayerReset() {
        for (int mode : new int[]{1, 2}) {
            try (var f = new Fixture()) {
                final var source = f.movement(0, false);
                for (boolean forced : new boolean[]{true, false}) {
                    assertTrue(f.handler.receive(new RemotePlayerMovement(17, f.uuid, f.lifetime, RemotePlayerMovement.ACTOR, false,
                            new Position3f(forced ? -2 : 2.5F, 73.24002F, forced ? 6.5F : 4.5F), new Position3f(11.25F, 45, 45),
                            source.originOffset(), (short) (forced ? 8 : 0), 6, false, source.javaTarget())));
                }
                assertTrue(f.handler.receive(f.movement(mode, false)));
                assertEquals(1.5D, f.position.get().x);
                assertTrue(f.handler.hasActiveInterpolation());
                f.tick();
                assertEquals(1.5D, f.position.get().x);
                for (int i = 0; i < 6; i++) {
                    f.tick();
                }
                assertEquals(new Vec3(2.5D, (double) 73.24002F - 1.62001F, 4.5D), f.position.get());
                assertEquals(11.25F, f.player.getXRot());
                assertEquals(45F, f.player.getYRot());
                assertFalse(f.handler.hasActiveInterpolation());
                verify(f.host, never()).interpolate();
            }
        }
    }

    @Test
    void resetsAndHeadOnlyUpdatesApplyWithoutNormalMovementTickAdmission() {
        for (int mode : new int[]{1, 2, 3}) {
            try (var f = new Fixture()) {
                when(f.level.isTickingEntity(f.player)).thenReturn(false);
                assertFalse(f.handler.receive(f.movement(0, false)));
                assertTrue(f.handler.receive(f.movement(mode, false)));
                assertEquals(mode == 3 ? 0D : 1.5D, f.position.get().x);
                verify(f.host, never()).interpolateTo(any(), anyFloat(), anyFloat(), anyBoolean());
            }
        }
    }

    @Test
    void resolvedRiderTurnsImmediatelyWithoutMovingOffTheSeat() {
        try (var f = new Fixture()) {
            assertTrue(f.handler.receive(f.movement(0, false)));
            when(f.player.isPassenger()).thenReturn(true);
            final var seated = f.movement(0, true);
            final var turn = new RemotePlayerMovement(17, f.uuid, f.lifetime, 0, true,
                    seated.position(), new Position3f(30F, 135F, -180F), 1.62001F, (short) 0, 3, false, seated.javaTarget());
            assertTrue(f.handler.receive(turn));
            assertEquals(30F, f.player.getXRot());
            assertEquals(135F, f.player.getYRot());
            assertEquals(-180F, f.player.getYHeadRot());
            when(f.player.isPassenger()).thenReturn(false);
            f.handler.interpolate();
            verify(f.host).interpolate();
            verify(f.player, never()).setPos(anyDouble(), anyDouble(), anyDouble());
        }
    }

    @Test
    void ridingReceiptWithoutTheSeatRetainsTheHostFallback() {
        try (var f = new Fixture()) {
            assertTrue(f.handler.receive(f.movement(0, false)));
            assertFalse(f.handler.receive(f.movement(0, true)));
            f.handler.interpolate();
            verify(f.host).interpolate();
            verify(f.player, never()).setPos(anyDouble(), anyDouble(), anyDouble());
        }
    }

    @Test
    void retiresPendingMovementWhenItsWorldConnectionActorOrNativeLifetimeChanges() {
        for (int change = 0; change < 7; change++) {
            try (var f = new Fixture()) {
                assertTrue(f.handler.receive(f.movement(0, false)));
                switch (change) {
                    case 0 -> f.client.level = mock(ClientLevel.class);
                    case 1 -> when(f.client.getConnection()).thenReturn(mock(ClientPacketListener.class));
                    case 2 -> when(f.level.getEntity(17)).thenReturn(mock(RemotePlayer.class));
                    case 3 -> f.actors.when(() -> BedrockActorState.liveLifetime(f.uuid)).thenReturn(new UUID(5, 6));
                    case 4 -> when(f.player.isPassenger()).thenReturn(true);
                    case 5 -> f.permissions.when(BedrockInputPermissions::isBedrockConnection).thenReturn(false);
                    case 6 -> when(f.connection.isConnected()).thenReturn(false);
                    default -> fail();
                }
                f.handler.interpolate();
                assertFalse(f.handler.hasActiveInterpolation());
                verify(f.player, never()).setPos(anyDouble(), anyDouble(), anyDouble());
            }
        }
    }

    private static final class Fixture implements AutoCloseable {
        private final UUID uuid = new UUID(1, 2);
        private final UUID lifetime = new UUID(3, 4);
        private final Minecraft client = mock(Minecraft.class);
        private final ClientLevel level = mock(ClientLevel.class);
        private final ClientPacketListener listener = mock(ClientPacketListener.class);
        private final Connection connection = mock(Connection.class);
        private final RemotePlayer player = mock(RemotePlayer.class, withSettings().extraInterfaces(RemotePlayerRotationAccess.class));
        private final InterpolationHandler host = mock(InterpolationHandler.class);
        private final AtomicReference<Vec3> position = new AtomicReference<>(new Vec3(0, -(double) 1.62001F, 5.5));
        private final AtomicReference<Vec3> oldPosition = new AtomicReference<>(this.position.get());
        private final AtomicReference<Float> pitch = new AtomicReference<>(0F);
        private final AtomicReference<Float> yaw = new AtomicReference<>(0F);
        private final AtomicReference<Float> headYaw = new AtomicReference<>(0F);
        private final RemotePlayerInterpolationHandler handler = new RemotePlayerInterpolationHandler(this.player, this.host);
        private final MockedStatic<Minecraft> game = mockStatic(Minecraft.class);
        private final MockedStatic<BedrockActorState> actors = mockStatic(BedrockActorState.class);
        private final MockedStatic<BedrockInputPermissions> permissions = mockStatic(BedrockInputPermissions.class);

        private Fixture() {
            this.client.level = this.level;
            this.client.player = mock(LocalPlayer.class);
            this.game.when(Minecraft::getInstance).thenReturn(this.client);
            this.permissions.when(BedrockInputPermissions::isBedrockConnection).thenReturn(true);
            this.actors.when(() -> BedrockActorState.liveLifetime(this.uuid)).thenReturn(this.lifetime);
            when(this.client.getConnection()).thenReturn(this.listener);
            when(this.listener.getConnection()).thenReturn(this.connection);
            when(this.connection.isConnected()).thenReturn(true);
            when(this.player.getId()).thenReturn(17);
            when(this.player.getUUID()).thenReturn(this.uuid);
            when(this.player.level()).thenReturn(this.level);
            when(this.level.getEntity(17)).thenReturn(this.player);
            when(this.level.isTickingEntity(this.player)).thenReturn(true);
            when(this.player.position()).thenAnswer(_ -> this.position.get());
            when(this.player.oldPosition()).thenAnswer(_ -> this.oldPosition.get());
            when(this.player.getXRot()).thenAnswer(_ -> this.pitch.get());
            when(this.player.getYRot()).thenAnswer(_ -> this.yaw.get());
            when(this.player.getYHeadRot()).thenAnswer(_ -> this.headYaw.get());
            // Entity.setXRot in Java 26.3 bounds look pitch, unlike the native rotation component.
            doAnswer(call -> {
                this.pitch.set(Math.clamp((float) call.getArgument(0) % 360F, -90F, 90F));
                return null;
            }).when(this.player).setXRot(anyFloat());
            doAnswer(call -> {
                this.pitch.set(call.getArgument(0));
                return null;
            }).when((RemotePlayerRotationAccess) this.player).bedrockRemotePitch(anyFloat());
            doAnswer(call -> {
                this.yaw.set(call.getArgument(0));
                return null;
            }).when(this.player).setYRot(anyFloat());
            doAnswer(call -> {
                this.headYaw.set(call.getArgument(0));
                return null;
            }).when(this.player).setYHeadRot(anyFloat());
            doAnswer(call -> {
                this.oldPosition.set(call.getArgument(0));
                this.player.yRotO = call.getArgument(1);
                this.player.xRotO = call.getArgument(2);
                return null;
            }).when(this.player).setOldPosAndRot(any(Vec3.class), anyFloat(), anyFloat());
            when(this.player.getX()).thenAnswer(_ -> this.position.get().x);
            when(this.player.getY()).thenAnswer(_ -> this.position.get().y);
            when(this.player.getZ()).thenAnswer(_ -> this.position.get().z);
            doAnswer(call -> {
                this.position.set(new Vec3(call.getArgument(0), call.getArgument(1), call.getArgument(2)));
                return null;
            }).when(this.player).setPos(anyDouble(), anyDouble(), anyDouble());
        }

        private void tick() {
            this.oldPosition.set(this.position.get());
            this.handler.interpolate();
            this.handler.finishBodyTick();
        }

        private RemotePlayerMovement movement(final int mode, final boolean riding) {
            return new RemotePlayerMovement(17, this.uuid, this.lifetime, mode, riding,
                    new Position3f(1.5F, 73.24002F, 5.5F), Position3f.ZERO, 1.62001F, (short) 0, 3, false,
                    new RemotePlayerMovement.JavaTarget(mode != 3, 0, 0, 0, 0, 0, false));
        }

        @Override
        public void close() {
            this.permissions.close();
            this.actors.close();
            this.game.close();
        }
    }

}
