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

import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockClimbingPhysicsTest {

    @Test
    void advancesJumpClimbingBeforeGravityRatherThanMovingByThePreviousDampedImpulse() {
        double position = 250;
        double motion = -0.0784F;
        for (int tick = 0; tick < 40; tick++) {
            final double movement = BedrockClimbingPhysics.beforeMovement(motion, true, false);
            position += movement;
            motion = BedrockClimbingPhysics.afterGravity((movement - 0.08F) * 0.98F, false);
            assertEquals(0.11760000884532928, motion, 0.00000001);
        }
        assertEquals(258, position, 0.000001);
    }

    @Test
    void clampsNativeDescentAndRetainsSneakingHoldWithoutSuppressingUpwardMotion() {
        assertEquals(-0.2F, BedrockClimbingPhysics.beforeMovement(-1, false, false));
        assertEquals(-0.2744F, (BedrockClimbingPhysics.beforeMovement(-1, false, false) - 0.08F) * 0.98F, 0.00000002);
        assertEquals(0, BedrockClimbingPhysics.beforeMovement(-1, false, true));
        assertEquals(0.1, BedrockClimbingPhysics.beforeMovement(0.1, false, true));
        assertEquals(0.2F, BedrockClimbingPhysics.beforeMovement(-1, true, true));
    }

    @Test
    void wallContactAppliesItsImpulseAfterGravityAndJumpClimbingRetainsCeilingCollision() {
        assertEquals(0.2F, BedrockClimbingPhysics.afterGravity(-0.0784F, true));
        final var body = new AABB(0.2, 0, 0.2, 0.8, 1.8F, 0.8);
        final double requested = BedrockClimbingPhysics.beforeMovement(-0.0784F, true, false);
        final double clipped = BedrockCollisionContacts.collide(Shapes.box(0, 1.9, 0, 1, 2.9, 1), Direction.Axis.Y, body, requested);
        assertEquals(0.1, clipped, 0.000001);
        assertTrue(clipped < requested);
        // Entity.restituteMovementAfterCollisions clears velocity at a non-bouncing ceiling.
        final double collisionMotion = 0;
        assertEquals(-0.0784F, BedrockClimbingPhysics.afterGravity((collisionMotion - 0.08F) * 0.98F, false), 0.00000001);
    }

    @Test
    void scaffoldingAscentMovesByItsSpeedBeforeGravityAndReportsTheCapturedMotion() {
        double feet = 150;
        double motion = -0.0784F;
        for (int tick = 0; tick < 10; tick++) {
            final double movement = BedrockClimbingPhysics.beforeScaffoldingMovement(motion, true, false, true, true);
            feet += movement;
            motion = (movement - 0.08F) * 0.98F;
        }
        // Native 1.26.60.5 rose from 150.0 to 151.5 and sent a 0.0686 delta on each tick.
        assertEquals(151.5, feet, 0.00001);
        assertEquals(0.0686, motion, 0.00001);
    }

    @Test
    void scaffoldingDescentSkipsGravityAndThenKeepsItsCarriedMotion() {
        assertTrue(BedrockClimbingPhysics.descendsScaffolding(false, true, false, true));
        final double movement = BedrockClimbingPhysics.beforeScaffoldingMovement(-0.0784F, false, true, false, true);
        assertEquals(-0.15F, movement);
        assertEquals(-0.147, movement * 0.98F, 0.000001);
        // Below the last scaffolding block the player moves by the carried motion before gravity resumes.
        assertFalse(BedrockClimbingPhysics.descendsScaffolding(false, true, true, false));
        assertEquals(-0.147, BedrockClimbingPhysics.beforeScaffoldingMovement(-0.147, false, true, true, false), 0.000001);
    }

    @Test
    void scaffoldingDoesNotClampTheFallLikeJavaClimbing() {
        assertEquals(-0.5, BedrockClimbingPhysics.beforeScaffoldingMovement(-0.5, false, false, true, true));
        assertEquals(0.15F, BedrockClimbingPhysics.beforeScaffoldingMovement(-0.5, true, true, true, true));
    }

    @Test
    void scaffoldingTopReleasesTheHeldJumpOnTheSixthGroundedTick() {
        int ticks = 0;
        for (int tick = 1; tick <= 5; tick++) {
            ticks = BedrockClimbingPhysics.scaffoldingJumpTicks(ticks, true);
            assertFalse(BedrockClimbingPhysics.releasesScaffoldingJump(ticks));
        }
        ticks = BedrockClimbingPhysics.scaffoldingJumpTicks(ticks, true);
        assertTrue(BedrockClimbingPhysics.releasesScaffoldingJump(ticks));
        ticks = BedrockClimbingPhysics.scaffoldingJumpTicks(ticks, false);
        assertFalse(BedrockClimbingPhysics.releasesScaffoldingJump(BedrockClimbingPhysics.scaffoldingJumpTicks(ticks, true)));
    }

}
