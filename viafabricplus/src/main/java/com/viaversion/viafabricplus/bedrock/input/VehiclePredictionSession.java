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

import net.pistonmaster.stackanvil.movement.VehicleSession;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.api.model.VehiclePrediction;
import net.raphimc.viabedrock.api.model.VehiclePredictionContext;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.model.Position3f;
import org.jetbrains.annotations.Nullable;

/** The server epoch and actor lifetime belong to one joined client connection. */
final class VehiclePredictionSession {

    private final VehicleSession<ClientPacketListener, VehiclePredictionContext> session =
            new VehicleSession<>(VehiclePredictionContext::epoch, VehiclePredictionContext::vehicle);

    void begin(final ClientPacketListener listener) {
        this.session.begin(listener);
    }

    void end(final ClientPacketListener listener) {
        this.session.end(listener);
    }

    boolean accept(final ClientPacketListener listener, final VehiclePredictionContext value) {
        return this.session.accept(listener, value);
    }

    @Nullable
    VehiclePredictionContext context(final ClientPacketListener listener) {
        return this.session.context(listener);
    }

    @Nullable
    VehiclePrediction sample(final ClientPacketListener listener, final LocalPlayer player, final NativeActorMessage.Snapshot actor, final long frame) {
        if (!this.session.canSample(frame)) {
            return null;
        }
        final Entity mount = this.controlled(listener, player, actor);
        if (mount == null) {
            return null;
        }
        final Vec3 motion = mount.getDeltaMovement();
        final Position3f position = finitePosition(mount.getX(), mount.getY(), mount.getZ());
        final Position3f velocity = finitePosition(motion.x, motion.y, motion.z);
        if (position == null || velocity == null || !player.level().hasChunkAt(BlockPos.containing(position.x(), position.y(), position.z()))) {
            return null;
        }
        this.session.sampled(frame);
        return new VehiclePrediction(frame, this.context(listener), position, velocity, mount.verticalCollision);
    }

    /** Whether the local player's client-predicted Bedrock vehicle is this entity. */
    boolean predicts(final ClientPacketListener listener, final LocalPlayer player, final NativeActorMessage.Snapshot actor, final Entity vehicle) {
        return vehicle != null && this.controlled(listener, player, actor) == vehicle;
    }

    @Nullable
    private Entity controlled(final ClientPacketListener listener, final LocalPlayer player, final NativeActorMessage.Snapshot actor) {
        if (listener == null || this.context(listener) == null || this.context(listener).vehicle() == null
                || !player.isAlive() || player.isSpectator()) {
            return null;
        }
        final Entity mount = player.getVehicle();
        if (!(mount instanceof AbstractBoat || mount instanceof AbstractHorse) || mount != player.getRootVehicle()
                || mount.getControllingPassenger() != player || !mount.isLocalInstanceAuthoritative() || !mount.isAlive()
                || mount.level() != player.level() || player.level().getEntity(mount.getId()) != mount
                || !player.level().hasChunkAt(player.blockPosition()) || !player.level().hasChunkAt(mount.blockPosition())) {
            return null;
        }
        final VehiclePredictionContext.Identity identity = this.context(listener).vehicle();
        if (mount.getId() != identity.javaId() || !mount.getUUID().equals(identity.javaUuid()) || actor == null
                || !actor.uuid().equals(identity.javaUuid()) || !actor.lifetime().equals(identity.lifetime())
                || actor.runtimeId() != identity.runtimeId() || actor.uniqueId() == null || actor.uniqueId() != identity.uniqueId()
                || mount instanceof AbstractHorse && (!actor.flags().contains(ActorFlags.TAMED) || !actor.flags().contains(ActorFlags.SADDLED))) {
            return null;
        }
        return mount;
    }

    @Nullable
    private static Position3f finitePosition(final double x, final double y, final double z) {
        final float fx = (float) x;
        final float fy = (float) y;
        final float fz = (float) z;
        return Float.isFinite(fx) && Float.isFinite(fy) && Float.isFinite(fz) ? new Position3f(fx, fy, fz) : null;
    }

}
