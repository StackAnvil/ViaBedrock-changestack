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
package net.raphimc.viabedrock.api.model;

import net.pistonmaster.cubeconverter.molang.BedrockTrigonometry;
import net.pistonmaster.cubeconverter.molang.MoLangMath;
import net.pistonmaster.stackanvil.movement.GlidePhysics;
import net.pistonmaster.stackanvil.movement.MotionVector;
import net.raphimc.viabedrock.protocol.model.Position3f;

/** Native glide travel before collision resolution, with confirmed rocket boosts. */
public final class GlideMovement {

    private static final float RADIANS = (float) Math.PI / 180F;

    private GlideMovement() {
    }

    public static Position3f calculate(final Position3f motion, final float pitch, final float yaw,
                                      final float previousPitch, final float previousYaw, final boolean slowFalling, final boolean glideBoost) {
        final float viewYaw = (MoLangMath.minAngle(yaw - previousYaw) + previousYaw) * -RADIANS - (float) Math.PI;
        final float viewPitch = (MoLangMath.minAngle(pitch - previousPitch) + previousPitch) * -RADIANS;
        final float pitchCosine = -BedrockTrigonometry.cosine(viewPitch);
        final float lookX = BedrockTrigonometry.sine(viewYaw) * pitchCosine;
        final float lookY = BedrockTrigonometry.sine(viewPitch);
        final float lookZ = BedrockTrigonometry.cosine(viewYaw) * pitchCosine;
        final float radians = pitch * RADIANS;
        final MotionVector result = GlidePhysics.calculate(new MotionVector(motion.x(), motion.y(), motion.z()),
                lookX, lookY, lookZ, radians, BedrockTrigonometry.sine(radians), BedrockTrigonometry.cosine(radians),
                slowFalling, glideBoost);
        return new Position3f(result.x(), result.y(), result.z());
    }

}
