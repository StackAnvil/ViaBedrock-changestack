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
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockSprintCollisionTest {

    @Test
    void delaysSprintAutoJumpUntilTheStepReachesTheNativeTakeoffRange() {
        final AABB step = new AABB(0, 0, 3, 1, 1, 4);
        final AABB body = new AABB(.2, 0, 1.555, .8, 1.8, 2.155);
        assertFalse(BedrockSprintCollision.autoJumpProbe(body, 0, .273).intersects(step));
        assertTrue(BedrockSprintCollision.autoJumpProbe(body.move(0, 0, .277), 0, .277).intersects(step));
        assertFalse(BedrockSprintCollision.autoJumpProbe(body.move(0, 0, .277), 0, -.277).intersects(step));
    }

    @Test
    void stopsTheSprintOnceTheFlatWallHoldsTheMoveInPlace() {
        // Native 1.26.60.5 capture: the first wall tick still moved 0.1749, the next move covered nothing.
        assertFalse(BedrockSprintCollision.blocksSprint(0D, 0.2806, 0D, 0.1749));
        assertTrue(BedrockSprintCollision.blocksSprint(0D, 0.1274, 0D, 0D));
    }

    @Test
    void keepsTheSprintWhileSlidingAlongTheWallAtAnAngle() {
        // At yaw -30 and -45 the blocked z request is smaller than the x slide, so native keeps sprinting.
        assertFalse(BedrockSprintCollision.blocksSprint(0.1403, 0.1103, 0.1403, 0D));
        assertFalse(BedrockSprintCollision.blocksSprint(0.1984, 0.0901, 0.1984, 0D));
    }

    @Test
    void stopsWhenTheBlockedAxisDominatesTheRequest() {
        assertTrue(BedrockSprintCollision.blocksSprint(-0.2, 0.05, 0.00004, 0.05));
        assertFalse(BedrockSprintCollision.blocksSprint(-0.2, 0.05, -0.00005, 0.05));
    }

    @Test
    void keepsTheSprintForAnEqualRequestOnBothAxes() {
        assertFalse(BedrockSprintCollision.blocksSprint(0.1, -0.1, 0D, 0D));
        assertFalse(BedrockSprintCollision.blocksSprint(0D, 0D, 0D, 0D));
    }

}
