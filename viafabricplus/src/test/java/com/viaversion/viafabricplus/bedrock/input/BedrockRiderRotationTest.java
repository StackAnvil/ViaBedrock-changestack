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

import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class BedrockRiderRotationTest {

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void lockedRiderTakesTheMobVehicleYawAndBodyYaw() {
        final LivingEntity rider = mock(LivingEntity.class);
        final Horse horse = mock(Horse.class);
        when(horse.getYRot()).thenReturn(135F);
        horse.yBodyRot = 120F;

        BedrockRiderRotation.lockToVehicle(rider, horse);

        verify(rider).setYRot(135F);
        verify(rider).setYBodyRot(120F);
    }

    @Test
    void lockedRiderKeepsItsBodyYawOnTheVehicleWithoutOne() {
        final LivingEntity rider = mock(LivingEntity.class);
        final Boat boat = mock(Boat.class);
        when(boat.getYRot()).thenReturn(-45F);

        BedrockRiderRotation.lockToVehicle(rider, boat);

        verify(rider).setYRot(-45F);
        verify(rider, never()).setYBodyRot(anyFloat());
    }

    @Test
    void directTransferCarriesTheVehicleTurnButAnUnmountedTickBreaksContinuity() {
        final LivingEntity rider = mock(LivingEntity.class);
        final Boat first = mock(Boat.class);
        final Boat second = mock(Boat.class);
        final var lock = new BedrockRiderRotation.SeatLock(90F, -90F);
        when(second.getId()).thenReturn(2);
        when(first.getYRot()).thenReturn(-90F);
        when(second.getYRot()).thenReturn(59F);
        when(rider.getYRot()).thenReturn(-90F, 59F, 59F, 59F, -90F, -90F);
        first.tickCount = 300;
        second.tickCount = 10;
        BedrockRiderRotation.applySeatLock(rider, first, lock, true);
        BedrockRiderRotation.applySeatLock(rider, second, lock, false);
        rider.tickCount++;
        BedrockRiderRotation.applySeatLock(rider, second, lock, true);
        verify(rider, times(2)).setYRot(59F);
        BedrockRiderRotation.applySeatLock(rider, second, lock, false);
        verify(rider).setYRot(149F);
        rider.tickCount += 2;
        BedrockRiderRotation.applySeatLock(rider, first, lock, true);
        BedrockRiderRotation.applySeatLock(rider, first, lock, false);
        verify(rider, times(3)).setYRot(-90F);
    }

    @Test
    void exitSyncBetweenRiderTicksDropsTheOldHeading() {
        final LivingEntity rider = mock(LivingEntity.class);
        final Boat first = mock(Boat.class);
        final Boat second = mock(Boat.class);
        final var lock = new BedrockRiderRotation.SeatLock(90F, -90F);
        when(second.getId()).thenReturn(2);
        when(first.getYRot()).thenReturn(-90F);
        when(rider.getYRot()).thenReturn(-90F, 0F, 0F);
        BedrockRiderRotation.applySeatLock(rider, first, lock, true);
        BedrockRiderRotation.clearSeatLock();
        rider.tickCount++;
        BedrockRiderRotation.applySeatLock(rider, second, lock, true);
        BedrockRiderRotation.applySeatLock(rider, second, lock, false);
        verify(rider, times(2)).setYRot(0F);
    }

    @Test
    void seatLockClampsTheYawToTheLimitAroundTheVehicleYawPlusTheOffset() {
        // Vehicle yaw 90 and offset 30 put the centre at 120. A 45 degree limit allows 75 to 165.
        assertEquals(165F, BedrockRiderRotation.lockedYaw(200F, 120F, 45F, 0F), 1.0E-4F);
        assertEquals(75F, BedrockRiderRotation.lockedYaw(10F, 120F, 45F, 0F), 1.0E-4F);
        assertEquals(140F, BedrockRiderRotation.lockedYaw(140F, 120F, 45F, 0F), 1.0E-4F);
    }

    @Test
    void seatLockTurnsTheRiderWithTheVehicleAndKeepsTheJavaYawContinuous() {
        // The vehicle turned 20 degrees: the rider's relative yaw is kept, then the turn is added.
        assertEquals(130F, BedrockRiderRotation.lockedYaw(110F, 100F, 45F, 20F), 1.0E-4F);
        // A yaw of 710 is 350 after wrapping; the result stays near 710 instead of jumping by a full turn.
        assertEquals(705F, BedrockRiderRotation.lockedYaw(710F, -30F, 15F, 0F), 1.0E-4F);
    }

    @Test
    void zeroLimitHoldsTheRiderOnTheCenter() {
        assertEquals(-60F, BedrockRiderRotation.lockedYaw(-10F, -60F, 0F, 0F), 1.0E-4F);
    }

    @Test
    void seatLockNeedsTheNonZeroByteAndDefaultsMissingFloatsToZero() {
        assertNull(BedrockRiderRotation.seatLock(null));
        assertNull(BedrockRiderRotation.seatLock(Map.of(ActorDataIds.SEAT_LOCK_PASSENGER_ROTATION, (byte) 0)));
        assertNull(BedrockRiderRotation.seatLock(Map.of(ActorDataIds.SEAT_LOCK_PASSENGER_ROTATION, (short) 1)));
        assertEquals(new BedrockRiderRotation.SeatLock(0F, 0F),
                BedrockRiderRotation.seatLock(Map.of(ActorDataIds.SEAT_LOCK_PASSENGER_ROTATION, (byte) 1)));
        assertEquals(new BedrockRiderRotation.SeatLock(90F, -45F), BedrockRiderRotation.seatLock(Map.of(
                ActorDataIds.SEAT_LOCK_PASSENGER_ROTATION, (byte) 1,
                ActorDataIds.SEAT_LOCK_PASSENGER_ROTATION_DEGREES, 90F,
                ActorDataIds.SEAT_ROTATION_OFFSET_DEGREES, -45F)));
    }

    @Test
    void seatCameraRadiusAppliesOnlyAboveZero() {
        assertEquals(8F, BedrockRiderRotation.cameraRadius(Map.of(ActorDataIds.SEAT_THIRD_PERSON_CAMERA_RADIUS, 8F)));
        assertEquals(0F, BedrockRiderRotation.cameraRadius(Map.of(ActorDataIds.SEAT_THIRD_PERSON_CAMERA_RADIUS, -2F)));
        assertEquals(0F, BedrockRiderRotation.cameraRadius(Map.of()));
    }

}
