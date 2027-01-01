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
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.viaversion.api.connection.UserConnection;
import net.raphimc.viabedrock.api.model.PlayerPosture;
import net.raphimc.viabedrock.api.model.PlayerPrediction;
import net.raphimc.viabedrock.api.model.VehiclePrediction;
import net.raphimc.viabedrock.api.model.VehiclePredictionContext;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.storage.PlayerPredictionStorage;
import net.raphimc.viabedrock.protocol.storage.VehiclePredictionStorage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CompletedPredictionPairingTest {

    private static final Position3f RIDER = new Position3f(0.50786763F, 71.12046F, 0.5082658F);
    private static final Position3f BOAT = new Position3f(0.50786763F, 71.53296F, 0.5082658F);

    @Test
    void bindsValidVehicleFramesWhenTheTrackedRiderPositionIsStale() throws Exception {
        final var fixture = new Fixture();
        final var frame = fixture.record(154, RIDER);
        final var completed = ClientPlayerPackets.completedPredictions(fixture.players, fixture.vehicles, fixture.vehicle,
                new Position3f(0.5F, 72F, 0.5F));
        assertNull(completed.player());
        assertEquals(frame, completed.vehicle());
        assertEquals(154, completed.clockFrame().frameId());
        fixture.players.remember(291, completed.clockFrame());
        assertEquals(154, fixture.players.clientFrame(291));
        assertEquals(154, fixture.players.inputFrame());
        assertNull(ClientPlayerPackets.completedPredictions(fixture.players, fixture.vehicles, fixture.vehicle, RIDER).clockFrame());
    }

    @ParameterizedTest
    @EnumSource(RejectedVehicle.class)
    void rejectsMountedClocksFromUnpairedOrInvalidVehicles(final RejectedVehicle rejection) throws Exception {
        final var fixture = new Fixture();
        fixture.record(rejection == RejectedVehicle.FRAME ? 155 : 154, RIDER);
        switch (rejection) {
            case PLAYER -> fixture.players.discardPending();
            case VEHICLE -> fixture.vehicles.discardPending();
            case FRAME -> {
                fixture.players.discardPending();
                fixture.players.record(player(156, RIDER));
            }
            case CONTEXT -> set(fixture.vehicles, "context", new VehiclePredictionContext(5, fixture.context.vehicle()));
            case ACTOR -> set(fixture.vehicles, "vehicle", mock(Entity.class));
            case POSITION -> when(fixture.vehicle.javaPosition()).thenReturn(BOAT.add(1F, 0F, 0F));
            case UNLOADED -> when(fixture.chunks.isInUnloadedChunkSection(any())).thenReturn(true);
        }
        final var completed = ClientPlayerPackets.completedPredictions(fixture.players, fixture.vehicles, fixture.vehicle, RIDER);
        assertNull(completed.vehicle());
        assertNull(completed.clockFrame());
        fixture.players.remember(291, completed.clockFrame());
        assertEquals(-1, fixture.players.inputFrame());
    }

    @Test
    void unmountedClocksStillRequireMatchingPlayerPositionsAndCannotReuseRejectedFrames() {
        final var players = new PlayerPredictionStorage();
        final var first = player(154, RIDER);
        players.record(first);
        final var rejected = ClientPlayerPackets.completedPredictions(players, null, null, RIDER.add(1F, 0F, 0F));
        assertNull(rejected.player());
        assertNull(rejected.clockFrame());
        players.record(first);
        assertNull(ClientPlayerPackets.completedPredictions(players, null, null, RIDER).clockFrame());
        final var next = player(155, RIDER);
        players.record(next);
        final var accepted = ClientPlayerPackets.completedPredictions(players, null, null, RIDER.add(0F, 0.00001F, 0F));
        assertEquals(next, accepted.player());
        assertEquals(next, accepted.clockFrame());
        assertNull(accepted.vehicle());
    }

    private static PlayerPrediction player(final long frame, final Position3f position) {
        return new PlayerPrediction(frame, position, Position3f.ZERO, PlayerPosture.STANDING, false, false, false, false, 1F, false, false);
    }

    private static void set(final Object target, final String name, final Object value) throws ReflectiveOperationException {
        final var field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private enum RejectedVehicle {
        PLAYER, VEHICLE, FRAME, CONTEXT, ACTOR, POSITION, UNLOADED
    }

    private static final class Fixture {

        private final PlayerPredictionStorage players = new PlayerPredictionStorage();
        private final Entity vehicle = mock(Entity.class);
        private final ChunkTracker chunks = mock(ChunkTracker.class);
        private final VehiclePredictionStorage vehicles;
        private final VehiclePredictionContext context = new VehiclePredictionContext(4,
                new VehiclePredictionContext.Identity(8, UUID.randomUUID(), UUID.randomUUID(), 12, 17));

        private Fixture() throws ReflectiveOperationException {
            final var user = mock(UserConnection.class);
            when(user.get(ChunkTracker.class)).thenReturn(this.chunks);
            this.vehicles = spy(new VehiclePredictionStorage(user));
            doNothing().when(this.vehicles).refresh();
            set(this.vehicles, "vehicle", this.vehicle);
            set(this.vehicles, "context", this.context);
            when(this.vehicle.javaPosition()).thenReturn(BOAT);
            when(this.vehicle.position()).thenReturn(BOAT);
        }

        private VehiclePrediction record(final long frame, final Position3f position) {
            this.players.record(player(frame, position));
            final var prediction = new VehiclePrediction(frame, this.context, BOAT, new Position3f(0.1F, 0F, 0F));
            this.vehicles.record(prediction);
            return prediction;
        }

    }

}
