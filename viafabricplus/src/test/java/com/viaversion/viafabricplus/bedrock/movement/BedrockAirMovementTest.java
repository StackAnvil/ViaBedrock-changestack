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
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockAirMovementTest {

    @Test
    void cutsEachCollisionResolvedAxisWithoutErasingSmallKnockbackOrVerticalMotion() {
        final Vec3 motion = BedrockAirMovement.afterCollision(new Vec3(-0x1.0p-23F, 0.002D, 0.002D));
        assertEquals(Double.doubleToRawLongBits(-0D), Double.doubleToRawLongBits(motion.x));
        assertEquals(0.002D, motion.y);
        assertEquals(0.002D, motion.z);
    }

    @Test
    void gravityAndDragKeepSeparateFloatStoresAtTheNativeBoundaries() {
        // Original 1.26.60.5 ApplyGravity and MobMovementDrag::Air instruction blocks.
        final float crossingZero = BedrockAirMovement.afterGravity(Float.intBitsToFloat(0x3D9D17FC), 0.08D);
        assertEquals(0xBB57E1C0, Float.floatToRawIntBits(crossingZero));
        assertEquals(0xBB539070, Float.floatToRawIntBits(BedrockAirMovement.afterVerticalDrag(crossingZero, 0.98F)));
        final float fallingFromColumn = BedrockAirMovement.afterGravity(Float.intBitsToFloat(0x3EE1AA38), 0.08D);
        assertEquals(0x3EB8B476, Float.floatToRawIntBits(fallingFromColumn));
        assertEquals(0x3EB502C6, Float.floatToRawIntBits(BedrockAirMovement.afterVerticalDrag(fallingFromColumn, 0.98F)));
        assertEquals(0x3BE0C9DB, Float.floatToRawIntBits(BedrockAirMovement.afterVerticalDrag(0.007D, 0.98F)));
    }

    @Test
    void slowFallingFromRestKeepsFullGravityForTheFirstTick() {
        // Native 1.26.60.5 auth-input motion after a teleport into the air with slow falling.
        final int[] nativeMotion = {0xBDA0902E, 0xBDB16C1E, 0xBDC1F1BD, 0xBDD222C4, 0xBDE200E5, 0xBDF18DC7};
        double motion = 0D;
        for (final int expected : nativeMotion) {
            final double javaGravity = motion <= 0D ? 0.01D : 0.08D;
            final float gravity = BedrockAirMovement.afterGravity(motion, BedrockAirMovement.effectiveGravity(motion, 0.08D, javaGravity));
            motion = BedrockAirMovement.afterVerticalDrag(gravity, 0.98F);
            assertEquals(expected, Float.floatToRawIntBits((float) motion));
        }
    }

    @Test
    void bounceAppliesGravityOnlyAfterContact() {
        // Native 1.26.60.5 auth-input rise in the tick after landing, from fall speed and distance fallen before contact.
        assertBounce(-0.37663F, 0.23152F, 1F, 0.33611D); // slime, 1-block drop; Java 26.3 rises 0.33376
        assertBounce(-0.11420F, 0.00620F, 1F, 0.03769D); // last slime bounce of that chain
        assertBounce(-0.71707F, 0.09123F, 0.75F, 0.45856D); // bed, 3-block drop; Java 26.3 rises 0.45477
        assertBounce(-0.84391F, 0.59303F, 0.75F, 0.59525D); // bed, 5-block drop
    }

    private static void assertBounce(final float fallSpeed, final float fallen, final float restitution, final double nativeRise) {
        final float motion = BedrockAirMovement.afterBounceGravity(-fallSpeed * restitution, 0.08D, fallSpeed, fallen);
        assertEquals(nativeRise, BedrockAirMovement.afterVerticalDrag(motion, 0.98F), 2.0E-5);
    }

    @Test
    void liquidReleaseKeepsCoastingBelowJavasStopSpeed() {
        // Native 1.26.60.5 auth-input steps after releasing forward at full lava and water speed.
        assertCoast(0.0392D, 0.5D, new double[]{0.0196, 0.0098, 0.0049, 0.00245, 0.001225, 0.000613, 0.000306, 0.000153});
        assertCoast(0.07839D, 0.8D, new double[]{0.06271, 0.05017, 0.04014, 0.03211, 0.02569, 0.02055, 0.01644, 0.01315,
            0.01052, 0.00842, 0.00673, 0.00539, 0.00431, 0.00345, 0.00276, 0.00221, 0.00177, 0.00141, 0.00113});
    }

    private static void assertCoast(final double releaseStep, final double liquidFriction, final double[] nativeSteps) {
        double motion = releaseStep;
        for (final double expected : nativeSteps) {
            motion = BedrockAirMovement.afterCollision(new Vec3(0D, 0D, motion)).z * liquidFriction;
            assertEquals(expected, motion, 5.0E-6);
        }
    }

}
