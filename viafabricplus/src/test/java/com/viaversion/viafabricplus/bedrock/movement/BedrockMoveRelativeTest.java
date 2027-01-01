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

import net.pistonmaster.stackanvil.movement.MotionVector;
import net.minecraft.world.phys.Vec3;
import net.pistonmaster.stackanvil.movement.WaterMovement;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockMoveRelativeTest {

    // Expected bits come from the original 1.26.60.5 helper instructions with supplied trig results.
    @Test
    void retainsEnteringMotionWhenInputIsBelowNativeSquaredCutoffThatJavaAccepts() {
        final Vec3 motion = new Vec3(0.1D, -0.0784D, 0.003D);
        assertSame(motion, BedrockMoveRelative.accelerate(motion, new Vec3(0.001F, 0.001F, 0.0012F), 0.1F, 0F));
        assertSame(motion, BedrockMoveRelative.accelerate(motion, new Vec3(0.005F, 0F, 0F), 0.1F, 0F));
        assertSame(motion, BedrockMoveRelative.accelerate(motion, new Vec3(0F, 0F, Math.nextDown(0.01F)), 0.1F, 0F));
    }

    @Test
    void admitsInputWhoseSquaredLengthEqualsNativeCutoff() {
        assertMotion(0x00000000, 0x00000000, 0x3A83126F,
                BedrockMoveRelative.accelerate(Vec3.ZERO, new Vec3(0F, 0F, 0.01F), 0.1F, 0F));
    }

    @Test
    void normalizesOnlyInputLongerThanOneBeforeScaling() {
        assertMotion(0x3D90D0C3, 0x00000000, 0x3D90D0C3,
                BedrockMoveRelative.accelerate(Vec3.ZERO, new Vec3(1F, 0F, 1F), 0.1F, 0F));
        assertMotion(0x3CF5C290, 0x00000000, 0x3CF5C290,
                BedrockMoveRelative.accelerate(Vec3.ZERO, new Vec3(0.3F, 0F, 0.3F), 0.1F, 0F));
        assertMotion(0x3D77B03A, 0x3C8D8946, 0x3D9F3A6E,
                BedrockMoveRelative.accelerate(Vec3.ZERO, new Vec3(0.7F, 0.2F, 0.9F), 0.1F, 0F));
    }

    @Test
    void rotatesScaledInputByContinuousYawAndAddsFloatMotion() {
        assertMotion(0x3D9B67F9, 0xBDA0902E, 0x3D9CDC94,
                BedrockMoveRelative.accelerate(new Vec3(0.05F, -0.0784F, -0.02F), new Vec3(0.98F, 0F, 0.98F), 0.1F, 30F));
        assertMotion(0x3DE92F10, 0x3E99999A, 0x3DB06A8A,
                BedrockMoveRelative.accelerate(new Vec3(0.1F, 0.3F, 0.1F), new Vec3(0F, 0F, 0.98F), 0.02F, -135F));
        assertMotion(0xB19630F2, 0x00000000, 0x3DCCCCCD,
                BedrockMoveRelative.accelerate(Vec3.ZERO, new Vec3(1F, 0F, 0F), 0.1F, 90F));
    }

    @Test
    void roundsImpulseIntoLargerEnteringMotionAsFloat() {
        // Double-valued entering motion rounds to float before the add, as native stores float motion.
        assertMotion(0x3FC0DC81, 0x3ED70A3D, 0xC02E6488,
                BedrockMoveRelative.accelerate(new Vec3(1.5D, 0.42D, -2.75D), new Vec3(0.98F, 0F, 0.98F), 0.026F, 30F));
    }

    @Test
    void roundsTheWaterImpulseBeforeDampingFromObservedForwardMotion() {
        // Original 1.26.60.5 water-helper control, with supplied zero X/Y and captured CRT returns.
        // Double multiplication/addition instead produces 0x3DF1EBC3, then 0x3DC18969.
        final Vec3 motion = new Vec3(0F, 0F, Float.intBitsToFloat(0x3DC9C7B8));
        final Vec3 accelerated = BedrockMoveRelative.accelerate(motion, new Vec3(0F, 0F, 0.98F), 0.02F, 0F);
        assertMotion(0x00000000, 0x00000000, 0x3DF1EBC4, accelerated);
        final MotionVector damped = WaterMovement.damp(new MotionVector((float) accelerated.x, (float) accelerated.y, (float) accelerated.z),
                0, true, false, 0.8F, false);
        assertEquals(0x3DC1896A, Float.floatToRawIntBits(damped.z()));
    }

    private static void assertMotion(final int x, final int y, final int z, final Vec3 motion) {
        assertEquals(Float.intBitsToFloat(x), motion.x);
        assertEquals(Float.intBitsToFloat(y), motion.y);
        assertEquals(Float.intBitsToFloat(z), motion.z);
    }

}
