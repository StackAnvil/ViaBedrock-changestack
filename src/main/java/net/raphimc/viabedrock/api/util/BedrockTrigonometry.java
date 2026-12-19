/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.api.util;

/** The native float lookup shared by actor expressions, view bobbing and the camera's angle step. */
public final class BedrockTrigonometry {

    private static final float[] SINE = BedrockSineTable.create();
    private static final float DEGREES_TO_RADIANS = (float) (Math.PI / 180D);

    private BedrockTrigonometry() {
    }

    public static float sine(final float radians) {
        return SINE[index(radians * 10430.378F)];
    }

    public static float cosine(final float radians) {
        return SINE[index(radians * 10430.378F + 16384F)];
    }

    /**
     * Rounds an angle in degrees down to the camera's 1/65536-turn step. The native interact rotation lies on this
     * step, rounded toward negative infinity, so -0.00002 becomes -0.0055 and an exact multiple can drop one step.
     */
    public static float cameraStep(final float degrees) {
        return (float) Math.floor(degrees * DEGREES_TO_RADIANS * 10430.378F) * (360F / 65536F);
    }

    /**
     * Converts a yaw to the native interact yaw. The camera derives it as atan2(z, x) - 90 degrees from its look
     * vector, so it lies in (-270, 90]: a yaw of 132.46 is sent as -227.54. It then takes the camera step.
     */
    public static float interactYaw(final float yaw) {
        float wrapped = MathUtil.wrapDegrees(yaw);
        if (wrapped > 90F) {
            wrapped -= 360F;
        }
        return cameraStep(wrapped);
    }

    private static int index(final float value) {
        // Native cvttss2si yields INT_MIN for invalid conversions, whose low 16 bits are zero.
        return value >= -0x1p31F && value < 0x1p31F ? (int) value & 65535 : 0;
    }

}
