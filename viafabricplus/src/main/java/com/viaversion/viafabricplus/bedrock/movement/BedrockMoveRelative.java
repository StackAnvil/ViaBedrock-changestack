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

import net.minecraft.world.phys.Vec3;

/** Native float input impulse shared by ground, air and water travel. */
public final class BedrockMoveRelative {

    private static final float IMPULSE_CUTOFF_SQUARED = 1.0E-4F;
    private static final float DEGREES_TO_RADIANS = 0.017453292F;

    private BedrockMoveRelative() {
    }

    /** Adds the relative input impulse in the native float operation order. */
    public static Vec3 accelerate(final Vec3 motion, final Vec3 input, final float speed, final float yaw) {
        final float x = (float) input.x;
        final float y = (float) input.y;
        final float z = (float) input.z;
        final float lengthSquared = z * z + (x * x + y * y);
        if (IMPULSE_CUTOFF_SQUARED > lengthSquared) {
            // Native leaves its motion untouched here, so the entering doubles survive.
            return motion;
        }
        final float scale = speed / Math.max(1F, (float) Math.sqrt(lengthSquared));
        final float scaledX = x * scale;
        final float scaledY = y * scale;
        final float scaledZ = z * scale;
        // Native calls CRT sinf/cosf. Java's continuous functions avoid the Mth table; CRT bit parity is unmeasured.
        final float radians = yaw * DEGREES_TO_RADIANS;
        final float sin = (float) Math.sin(radians);
        final float cos = (float) Math.cos(radians);
        return new Vec3((float) motion.x + (scaledX * cos - sin * scaledZ), (float) motion.y + scaledY,
                (scaledX * sin + scaledZ * cos) + (float) motion.z);
    }

}
