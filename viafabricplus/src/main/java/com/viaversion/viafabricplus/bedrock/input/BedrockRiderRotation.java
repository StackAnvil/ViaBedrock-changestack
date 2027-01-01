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

import java.lang.ref.WeakReference;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;

/** Rider rotation locks: actor flag 126 and the seat rotation lock in actor data 57, 58 and 60. */
public final class BedrockRiderRotation {

    /** The local camera retains the last vehicle yaw across a direct seat transfer. */
    private static WeakReference<LivingEntity> previousRider = new WeakReference<>(null);
    private static int previousVehicleId;
    private static float transferTurn;
    private static int previousRiderTick;
    private static float previousVehicleYaw;

    private BedrockRiderRotation() {
    }

    /**
     * Native MobPassengerRotationSystem (0x14ad6d110) copies the vehicle's yaw to the rider each tick.
     * It also copies the body yaw, but only from a vehicle that has one, so a boat leaves the rider's body yaw alone.
     */
    public static void lockToVehicle(final LivingEntity rider, final Entity vehicle) {
        rider.setYRot(vehicle.getYRot());
        if (vehicle instanceof LivingEntity mob) {
            rider.setYBodyRot(mob.yBodyRot);
        }
    }

    /**
     * The rider's seat lock, or null when SEAT_LOCK_PASSENGER_ROTATION is not a non-zero BYTE. Missing FLOAT limit and offset
     * data count as zero, as in the native passenger systems (0x142d25650, 0x142cee650).
     */
    public static SeatLock seatLock(final Map<ActorDataIds, Number> data) {
        if (data == null || !(data.get(ActorDataIds.SEAT_LOCK_PASSENGER_ROTATION) instanceof Byte locked) || locked == 0) {
            return null;
        }
        return new SeatLock(floatData(data, ActorDataIds.SEAT_LOCK_PASSENGER_ROTATION_DEGREES), floatData(data, ActorDataIds.SEAT_ROTATION_OFFSET_DEGREES));
    }

    /** The seat's third-person camera radius, or 0 when the seat does not override it (native 0x146f2d480 keeps only values above 0). */
    public static float cameraRadius(final Map<ActorDataIds, Number> data) {
        return data == null ? 0F : Math.max(0F, floatData(data, ActorDataIds.SEAT_THIRD_PERSON_CAMERA_RADIUS));
    }

    /** The seat's SEAT_CAMERA_RELAX_DISTANCE_SMOOTHING spring, or 0 when the seat does not override the camera's spring. */
    public static float cameraRelaxSpring(final Map<ActorDataIds, Number> data) {
        return data == null ? 0F : Math.max(0F, floatData(data, ActorDataIds.SEAT_CAMERA_RELAX_DISTANCE_SMOOTHING));
    }

    static void clearSeatLock() {
        previousRider.clear();
        transferTurn = 0F;
    }

    /**
     * Applies the seat lock to the local rider. A tick also turns the body to the lock centre, as the native passenger systems
     * do. A mouse turn moves the previous yaw by the same correction, so the interpolated camera does not jump back.
     */
    public static void applySeatLock(final LivingEntity rider, final Entity vehicle, final SeatLock lock, final boolean tick) {
        if (lock == null) {
            clearSeatLock();
            return;
        }
        // The native camera starts without a stored vehicle yaw, so the first update after a gap adds no vehicle turn.
        final float vehicleYaw = vehicle.getYRot();
        final boolean continued = previousRider.get() == rider && rider.tickCount >= previousRiderTick
                && rider.tickCount - previousRiderTick <= 1;
        final boolean transfer = continued && previousVehicleId != vehicle.getId();
        // Mouse samples can arrive between the link and the first mounted input.
        // Leave the previous heading intact until the new seat completes that tick.
        final float vehicleYawChange = continued && !transfer ? Mth.wrapDegrees(vehicleYaw - previousVehicleYaw) + transferTurn : 0F;
        if (!transfer || tick) {
            transferTurn = transfer ? Mth.wrapDegrees(vehicleYaw - previousVehicleYaw) : 0F;
            if (previousRider.get() != rider) {
                previousRider = new WeakReference<>(rider);
            }
            previousVehicleId = vehicle.getId();
            previousRiderTick = rider.tickCount;
            previousVehicleYaw = vehicleYaw;
        }
        // Java boat yaw is already 90 degrees behind the Bedrock actor yaw.
        final float center = vehicleYaw + (vehicle instanceof AbstractBoat ? 90F : 0F) + lock.offset();
        final float yaw = rider.getYRot();
        final float lockedYaw = lockedYaw(yaw, center, lock.limit(), vehicleYawChange);
        rider.setYRot(lockedYaw);
        if (tick) {
            rider.setYBodyRot(center);
        } else {
            rider.yRotO += lockedYaw - yaw;
        }
    }

    /**
     * Native CameraVehicleRotationLookSystem (lambda 0x146f2fec0): the camera yaw relative to the lock centre, plus the vehicle's
     * yaw change, is clamped to the limit on each side of the centre. The result keeps the Java yaw continuous.
     */
    public static float lockedYaw(final float yaw, final float center, final float limit, final float vehicleYawChange) {
        final float relative = Mth.wrapDegrees(yaw - center) + vehicleYawChange;
        float clamped = relative <= -limit ? -limit : relative;
        if (limit < relative) {
            clamped = limit;
        }
        return yaw + Mth.wrapDegrees(center + clamped - yaw);
    }

    private static float floatData(final Map<ActorDataIds, Number> data, final ActorDataIds id) {
        return data.get(id) instanceof Float value ? value : 0F;
    }

    /** The lock's limit on each side of the centre and the centre's offset from the vehicle yaw, both in degrees. */
    public record SeatLock(float limit, float offset) {
    }

}
