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

import net.minecraft.world.phys.AABB;

/**
 * The wall check of native 1.26.60.5 IntentSprintTriggerSystem (per-entity callback 0x14b341890).
 * Native keeps a sprint while the last move covered at least 5e-5 blocks along the dominant horizontal
 * axis of its requested movement. Java instead stops on any horizontal collision that is not minor.
 */
public final class BedrockSprintCollision {

    private static final float MIN_DISPLACEMENT = 5.0E-5F;

    private BedrockSprintCollision() {
    }

    // Native sprint takeoffs start with 0.7305 blocks of clearance but wait at 0.767.
    // Probe from the leading face of the body, independent of the sprint speed bonus.
    public static AABB autoJumpProbe(final AABB body, final double dx, final double dz) {
        final double distance = Math.hypot(dx, dz);
        if (distance < MIN_DISPLACEMENT) {
            return body;
        }
        final double scale = 0.75D / distance;
        return body.expandTowards(dx * scale, 0D, dz * scale);
    }

    /** Whether a move that requested the given horizontal movement and covered the given displacement stops a sprint. */
    public static boolean blocksSprint(final double requestedX, final double requestedZ, final double movedX, final double movedZ) {
        final double x = Math.abs(requestedX);
        final double z = Math.abs(requestedZ);
        // An equal request on both axes checks neither, so native does not stop the sprint.
        return z > x && Math.abs(movedZ) < MIN_DISPLACEMENT || x > z && Math.abs(movedX) < MIN_DISPLACEMENT;
    }

}
