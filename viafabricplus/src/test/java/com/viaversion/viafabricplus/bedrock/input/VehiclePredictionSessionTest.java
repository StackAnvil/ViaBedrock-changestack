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

import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.api.model.VehiclePrediction;
import net.raphimc.viabedrock.api.model.VehiclePredictionContext;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.model.Position3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class VehiclePredictionSessionTest {

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void fencesEveryAcceptedControlTransferButKeepsTheLeaseForSameActorRevisions() {
        final Fixture f = new Fixture(false);
        final var identity = f.context.vehicle();
        final long epoch = f.context.epoch();
        assertFalse(f.session.accept(f.listener, new VehiclePredictionContext(epoch + 1, identity)));
        assertFalse(f.session.accept(f.listener, new VehiclePredictionContext(epoch, null)));
        assertTrue(f.session.accept(f.listener, new VehiclePredictionContext(epoch + 2, null)));
        assertTrue(f.session.accept(f.listener, new VehiclePredictionContext(epoch + 3, identity)));
        assertFalse(f.session.accept(f.listener, new VehiclePredictionContext(epoch + 3, identity)));
        final var replacement = new VehiclePredictionContext.Identity(identity.javaId(), identity.javaUuid(), UUID.randomUUID(), identity.runtimeId(), identity.uniqueId());
        assertTrue(f.session.accept(f.listener, new VehiclePredictionContext(epoch + 4, replacement)));
        assertFalse(f.session.accept(mock(ClientPacketListener.class), new VehiclePredictionContext(epoch + 5, null)));
    }

    @Test
    void samplesActualRootMotionSeparatelyFromCurrentPositionAndPlayerMotion() {
        final Fixture f = new Fixture(false);
        final var result = f.sample(7);
        assertNotNull(result);
        assertEquals(7, result.frameId());
        assertEquals(f.context, result.context());
        assertEquals(new Position3f(7, 63, -9), result.position());
        assertEquals(new Position3f(-.125F, .25F, .375F), result.motion());
        verify(f.player, never()).getDeltaMovement();
        verify(f.mount).getDeltaMovement();
        assertNull(f.sample(7));
        when(f.mount.getDeltaMovement()).thenReturn(Vec3.ZERO);
        assertEquals(new Position3f(0, 0, 0), f.sample(8).motion());
        when(f.mount.getDeltaMovement()).thenReturn(new Vec3(.125, -.25, -.375));
        assertEquals(new Position3f(.125F, -.25F, -.375F), f.sample(9).motion());
    }

    @Test
    void retainsFrameWatermarkAcrossCorrectionClearAndReRegistration() {
        final Fixture f = new Fixture(false);
        assertNotNull(f.sample(10));
        f.session.accept(f.listener, new VehiclePredictionContext(2, null));
        assertNull(f.sample(11));
        f.session.accept(f.listener, f.context);
        assertNull(f.sample(12));
        f.context = new VehiclePredictionContext(3, f.context.vehicle());
        f.session.accept(f.listener, f.context);
        assertNull(f.sample(10));
        assertNotNull(f.sample(11));
        f.session.accept(f.listener, new VehiclePredictionContext(3, null));
        assertNotNull(f.sample(12));
        f.session.accept(f.listener, f.context);
        f.session.begin(f.listener);
        assertNull(f.sample(12));
        assertNotNull(f.sample(13));
    }

    @Test
    void rejectsOldConnectionCallbacksAndStartsFreshConnectionClock() {
        final Fixture f = new Fixture(false);
        assertNotNull(f.sample(50));
        final ClientPacketListener next = mock(ClientPacketListener.class);
        f.session.begin(next);
        assertNull(f.session.context(f.listener));
        assertNull(f.session.context(next));
        f.session.accept(f.listener, f.context);
        f.session.end(f.listener);
        assertNull(f.session.sample(next, f.player, f.actor, 1));
        f.session.accept(next, f.context);
        assertSame(f.context, f.session.context(next));
        assertNull(f.sample(51));
        assertNotNull(f.session.sample(next, f.player, f.actor, 1));
        f.session.end(next);
        assertNull(f.session.sample(next, f.player, f.actor, 2));
    }

    @Test
    void rejectsStaleEpochAndConflictingEqualEpochIdentity() {
        final Fixture f = new Fixture(false);
        final var identity = f.context.vehicle();
        f.session.accept(f.listener, new VehiclePredictionContext(0, null));
        f.session.accept(f.listener, new VehiclePredictionContext(1, new VehiclePredictionContext.Identity(
                identity.javaId(), identity.javaUuid(), UUID.randomUUID(), identity.runtimeId(), identity.uniqueId())));
        assertEquals(f.context, f.sample(1).context());
    }

    @Test
    void requiresExactNativeLifetimeRuntimeAndSignedUniqueIdentity() {
        final Fixture f = new Fixture(false);
        final var a = f.actor;
        f.actor = actor(a.uuid(), UUID.randomUUID(), a.runtimeId(), a.uniqueId(), a.flags());
        assertNull(f.sample(1));
        f.actor = actor(a.uuid(), a.lifetime(), a.runtimeId() + 1, a.uniqueId(), a.flags());
        assertNull(f.sample(1));
        f.actor = actor(a.uuid(), a.lifetime(), a.runtimeId(), a.uniqueId() + 1, a.flags());
        assertNull(f.sample(1));
        f.actor = actor(a.uuid(), a.lifetime(), a.runtimeId(), null, a.flags());
        assertNull(f.sample(1));
        f.actor = actor(UUID.randomUUID(), a.lifetime(), a.runtimeId(), a.uniqueId(), a.flags());
        assertNull(f.sample(1));
        f.actor = null;
        assertNull(f.sample(1));
        f.actor = a;
        assertEquals(-17L, f.sample(1).context().vehicle().uniqueId());
    }

    @Test
    void requiresExactJavaIdentityAndTrackedObject() {
        final Fixture f = new Fixture(false);
        when(f.mount.getId()).thenReturn(3);
        assertNull(f.sample(1));
        when(f.mount.getId()).thenReturn(2);
        when(f.mount.getUUID()).thenReturn(UUID.randomUUID());
        assertNull(f.sample(1));
        when(f.mount.getUUID()).thenReturn(f.context.vehicle().javaUuid());
        when(f.level.getEntity(2)).thenReturn(mock(AbstractBoat.class));
        assertNull(f.sample(1));
        when(f.level.getEntity(2)).thenReturn(f.mount);
        assertNotNull(f.sample(1));
    }

    @Test
    void rejectsSecondaryNestedNonlocalAndMissingMounts() {
        final Fixture f = new Fixture(false);
        when(f.mount.getControllingPassenger()).thenReturn(mock(LocalPlayer.class));
        assertNull(f.sample(1));
        when(f.mount.getControllingPassenger()).thenReturn(f.player);
        when(f.player.getRootVehicle()).thenReturn(mock(AbstractBoat.class));
        assertNull(f.sample(1));
        when(f.player.getRootVehicle()).thenReturn(f.mount);
        when(f.mount.isLocalInstanceAuthoritative()).thenReturn(false);
        assertNull(f.sample(1));
        when(f.mount.isLocalInstanceAuthoritative()).thenReturn(true);
        when(f.player.getVehicle()).thenReturn(null);
        assertNull(f.sample(1));
        when(f.player.getVehicle()).thenReturn(mock(Entity.class));
        assertNull(f.sample(1));
        when(f.player.getVehicle()).thenReturn(f.mount);
        assertNotNull(f.sample(1));
    }

    @Test
    void rejectsDeathSpectatorDimensionAndUnloadedChunks() {
        final Fixture f = new Fixture(false);
        when(f.player.isAlive()).thenReturn(false);
        assertNull(f.sample(1));
        when(f.player.isAlive()).thenReturn(true);
        when(f.player.isSpectator()).thenReturn(true);
        assertNull(f.sample(1));
        when(f.player.isSpectator()).thenReturn(false);
        when(f.mount.isAlive()).thenReturn(false);
        assertNull(f.sample(1));
        when(f.mount.isAlive()).thenReturn(true);
        when(f.mount.level()).thenReturn(mock(ClientLevel.class));
        assertNull(f.sample(1));
        when(f.mount.level()).thenReturn(f.level);
        when(f.level.hasChunkAt(any())).thenReturn(false);
        assertNull(f.sample(1));
        when(f.level.hasChunkAt(any())).thenReturn(true);
        assertNotNull(f.sample(1));
    }

    @Test
    void gatesHorseByNativeTamedAndSaddledState() {
        final Fixture f = new Fixture(true);
        final var a = f.actor;
        f.actor = actor(a.uuid(), a.lifetime(), a.runtimeId(), a.uniqueId(), Set.of());
        assertNull(f.sample(1));
        f.actor = actor(a.uuid(), a.lifetime(), a.runtimeId(), a.uniqueId(), Set.of(ActorFlags.TAMED));
        assertNull(f.sample(1));
        f.actor = actor(a.uuid(), a.lifetime(), a.runtimeId(), a.uniqueId(), Set.of(ActorFlags.SADDLED));
        assertNull(f.sample(1));
        f.actor = a;
        assertNotNull(f.sample(1));
    }

    @Test
    void predictsOnlyTheControlledVehicleOfTheCurrentLeaseWithoutConsumingFrames() {
        final Fixture f = new Fixture(true);
        assertTrue(f.session.predicts(f.listener, f.player, f.actor, f.mount));
        assertFalse(f.session.predicts(f.listener, f.player, f.actor, mock(AbstractHorse.class)));
        assertFalse(f.session.predicts(mock(ClientPacketListener.class), f.player, f.actor, f.mount));
        final var a = f.actor;
        assertFalse(f.session.predicts(f.listener, f.player, actor(a.uuid(), a.lifetime(), a.runtimeId(), a.uniqueId(), Set.of(ActorFlags.TAMED)), f.mount));
        when(f.mount.getControllingPassenger()).thenReturn(null);
        assertFalse(f.session.predicts(f.listener, f.player, f.actor, f.mount));
        when(f.mount.getControllingPassenger()).thenReturn(f.player);
        assertNotNull(f.sample(1));
        assertTrue(f.session.predicts(f.listener, f.player, f.actor, f.mount));
        f.session.accept(f.listener, new VehiclePredictionContext(2, null));
        assertFalse(f.session.predicts(f.listener, f.player, f.actor, f.mount));
    }

    @Test
    void rejectsNonfiniteOrOverflowingFloatCoordinatesWithoutConsumingFrame() {
        final Fixture f = new Fixture(false);
        when(f.mount.getX()).thenReturn(Double.MAX_VALUE);
        assertNull(f.sample(1));
        when(f.mount.getX()).thenReturn(Double.NaN);
        assertNull(f.sample(1));
        when(f.mount.getX()).thenReturn(7.0000000001);
        when(f.mount.getDeltaMovement()).thenReturn(new Vec3(0, Double.POSITIVE_INFINITY, 0));
        assertNull(f.sample(1));
        when(f.mount.getDeltaMovement()).thenReturn(new Vec3(Double.MAX_VALUE, 0, 0));
        assertNull(f.sample(1));
        when(f.mount.getDeltaMovement()).thenReturn(Vec3.ZERO);
        assertEquals(7F, f.sample(1).position().x());
    }

    @Test
    void cannotRebindConsumedFrameAfterLongMaximum() {
        final Fixture f = new Fixture(false);
        assertNull(f.sample(-1));
        assertNotNull(f.sample(Long.MAX_VALUE));
        f.session.accept(f.listener, new VehiclePredictionContext(2, f.context.vehicle()));
        assertNull(f.sample(Long.MAX_VALUE));
        assertNull(f.sample(Long.MIN_VALUE));
        assertNull(f.sample(0));
    }

    private static NativeActorMessage.Snapshot actor(final UUID uuid, final UUID lifetime, final long runtimeId,
                                                      final Long uniqueId, final Set<ActorFlags> flags) {
        return new NativeActorMessage.Snapshot(uuid, lifetime, false, runtimeId, "minecraft:boat", "", 1F,
                flags, 0, 0, null, Map.of(), uniqueId);
    }

    private static final class Fixture {
        final VehiclePredictionSession session = new VehiclePredictionSession();
        final ClientPacketListener listener = mock(ClientPacketListener.class);
        final ClientLevel level = mock(ClientLevel.class);
        final LocalPlayer player = mock(LocalPlayer.class);
        final Entity mount;
        VehiclePredictionContext context;
        NativeActorMessage.Snapshot actor;

        Fixture(final boolean horse) {
            this.mount = horse ? mock(AbstractHorse.class) : mock(AbstractBoat.class);
            final UUID uuid = UUID.randomUUID();
            final UUID lifetime = UUID.randomUUID();
            this.context = new VehiclePredictionContext(1, new VehiclePredictionContext.Identity(2, uuid, lifetime, 23, -17));
            this.actor = actor(uuid, lifetime, 23, -17L, Set.of(ActorFlags.TAMED, ActorFlags.SADDLED));
            when(this.player.isAlive()).thenReturn(true);
            when(this.player.getVehicle()).thenReturn(this.mount);
            when(this.player.getRootVehicle()).thenReturn(this.mount);
            when(this.player.level()).thenReturn(this.level);
            when(this.player.blockPosition()).thenReturn(BlockPos.ZERO);
            when(this.mount.getControllingPassenger()).thenReturn(this.player);
            when(this.mount.isLocalInstanceAuthoritative()).thenReturn(true);
            when(this.mount.isAlive()).thenReturn(true);
            when(this.mount.level()).thenReturn(this.level);
            when(this.mount.getId()).thenReturn(2);
            when(this.mount.getUUID()).thenReturn(uuid);
            when(this.mount.blockPosition()).thenReturn(BlockPos.ZERO);
            when(this.mount.getX()).thenReturn(7D);
            when(this.mount.getY()).thenReturn(63D);
            when(this.mount.getZ()).thenReturn(-9D);
            when(this.mount.getDeltaMovement()).thenReturn(new Vec3(-.125, .25, .375));
            when(this.level.getEntity(2)).thenReturn(this.mount);
            when(this.level.hasChunkAt(any())).thenReturn(true);
            this.session.begin(this.listener);
            this.session.accept(this.listener, this.context);
        }

        VehiclePrediction sample(final long frame) {
            return this.session.sample(this.listener, this.player, this.actor, frame);
        }
    }

}
