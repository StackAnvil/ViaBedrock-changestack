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

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockBlockSlowdownTest {

    @Test
    void walkingFromRestOnSoulSandMatchesNativeSteps() {
        // Native 1.26.60.5 auth-input steps from rest on soul sand. Java's 0.4 velocity factor gives 0.098 first.
        final double[] nativeSteps = {0.053314, 0.082420, 0.098312, 0.106987, 0.111725, 0.114311, 0.115730, 0.116501};
        final float speed = BedrockBlockSlowdown.groundSpeed(0.1F, true, true, false);
        double motion = 0D;
        for (final double expected : nativeSteps) {
            motion = BedrockMoveRelative.accelerate(new Vec3(0D, 0D, motion), new Vec3(0D, 0D, 0.98D), speed, 0F).z;
            assertEquals(expected, motion, 1.5E-5);
            // The ordinary 0.6 ground friction follows; native coasts from 0.11742 to 0.06412 after a release.
            motion *= 0.546F;
        }
    }

    @Test
    void airTicksAndSoulSpeedKeepTheFullImpulse() {
        assertEquals(0.1F, BedrockBlockSlowdown.groundSpeed(0.1F, false, true, false));
        // Soul Speed III: BDS sends 0.1615 movement and native accelerates by 0.15827 from rest without the factor.
        assertEquals(0.1615F, BedrockBlockSlowdown.groundSpeed(0.1615F, true, true, true));
        assertEquals(0.1F, BedrockBlockSlowdown.groundSpeed(0.1F, true, false, false));
    }

    @Test
    void groundFrictionComesFromTheBlockTheTenthBelowTheFeet() {
        // Paired lanes over ice at y 199: native walked at stone speed on a bottom slab (feet 200.5), a closed trapdoor
        // (200.1825) and a repeater (200.125), and slid like ice on a carpet (200.0625) and an open trapdoor (200.0).
        assertEquals(200, BedrockBlockSlowdown.groundPos(20.5D, 200.5D, 0.5D).getY());
        assertEquals(200, BedrockBlockSlowdown.groundPos(20.5D, 200.1825D, 0.5D).getY());
        assertEquals(200, BedrockBlockSlowdown.groundPos(20.5D, 200.125D, 0.5D).getY());
        assertEquals(199, BedrockBlockSlowdown.groundPos(20.5D, 200.0625D, 0.5D).getY());
        assertEquals(199, BedrockBlockSlowdown.groundPos(20.5D, 200D, 0.5D).getY());
        // With its box still on an ice strip at z 53 and its center over an air gap at z 54, native walked at stone
        // speed: the block under the center is air, not the supporting ice.
        assertEquals(new BlockPos(20, 199, 54), BedrockBlockSlowdown.groundPos(20.5D, 200D, 54.2D));
    }

    @Test
    void stuckBlocksUseTheBoxAfterTheMove() {
        // Native stays stuck in a sweet berry bush at x 116 until its box clears x 117, one tick before Java.
        final BlockPos bush = new BlockPos(116, 200, 68);
        assertTrue(BedrockBlockSlowdown.touches(player(117.27710D, 68.5D), bush));
        assertFalse(BedrockBlockSlowdown.touches(player(117.35550D, 68.5D), bush));
        // Native sticks in powder snow at x 115 once the box front overlaps it, before the center enters the block.
        final BlockPos snow = new BlockPos(115, 200, 56);
        assertFalse(BedrockBlockSlowdown.touches(player(114.69415D, 56.5D), snow));
        assertTrue(BedrockBlockSlowdown.touches(player(114.91000D, 56.5D), snow));
    }

    private static AABB player(final double x, final double z) {
        return new AABB(x - 0.3D, 200D, z - 0.3D, x + 0.3D, 201.8D, z + 0.3D);
    }

}
