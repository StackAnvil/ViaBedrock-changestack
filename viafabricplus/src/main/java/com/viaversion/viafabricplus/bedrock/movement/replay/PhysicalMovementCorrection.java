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

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.model.PlayerCorrection;

/** The native command changes current kinematics, preserving the restored previous transform. */
public final class PhysicalMovementCorrection {

    private PhysicalMovementCorrection() {
    }

    public static void apply(final Entity actor, final PlayerCorrection correction) {
        final var position = correction.javaPosition();
        actor.setPos(position.x(), position.y(), position.z());
        actor.setDeltaMovement(new Vec3(correction.motion().x(), correction.motion().y(), correction.motion().z()));
        // Near MovePlayer commands also write the packet ground state (native 0x1410ea691 -> 0x1410e9680).
        actor.setOnGround(correction.onGround());
        if (correction.vehicle()) {
            actor.setXRot(correction.rotation().x());
            actor.setYRot(correction.javaYaw());
            if (correction.angularVelocity() != null && actor instanceof AbstractBoat) {
                ((PhysicalStateAccess.Boat) actor).correctAngularVelocity(correction.angularVelocity());
            }
        }
        final float halfWidth = actor.getBbWidth() * 0.5F;
        final float minY = correction.position().y() - correction.originOffset();
        actor.setBoundingBox(new AABB(correction.position().x() - halfWidth, minY, correction.position().z() - halfWidth,
                correction.position().x() + halfWidth, minY + actor.getBbHeight(), correction.position().z() + halfWidth));
    }

}
