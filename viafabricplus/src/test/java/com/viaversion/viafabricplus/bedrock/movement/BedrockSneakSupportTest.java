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

import net.pistonmaster.stackanvil.movement.CollisionContact;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Expected values come from original Bedrock 1.26.60.5 SneakMovementSystem callback 0x14b328cf0. */
final class BedrockSneakSupportTest {

    private static final float REQUEST = 0.06467446684837341F;

    private static CollisionContact.Box box(final float minX, final float minY, final float minZ, final float maxX, final float maxY, final float maxZ) {
        return new CollisionContact.Box(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static CollisionContact.Box body(final float x, final float z, final float y) {
        return box(x - 0.3F, y, z - 0.3F, x + 0.3F, y + 1.8F, z + 0.3F);
    }

    private static void assertNative(final BedrockSneakSupport.Result result, final float x, final float z, final boolean clearX, final boolean clearZ) {
        assertEquals(x, result.x(), 0F);
        assertEquals(z, result.z(), 0F);
        assertEquals(clearX, result.clearMotionX());
        assertEquals(clearZ, result.clearMotionZ());
    }

    @Test
    void stopsAtTheCapturedStraightEdgeInBothSignsAndAxes() {
        final var floor = List.of(box(-8, 64, -8, 17, 65, 1));
        assertNative(BedrockSneakSupport.adjust(box(0.3499999761581421F, 65, 0.9198802232742309F, 0.9499999761581421F, 66.8F, 1.519880223274231F),
                0.6F, 0F, REQUEST, floor), 0F, 0.014674466103315353F, true, false);
        assertNative(BedrockSneakSupport.adjust(box(0.3499999761581421F, 65, -1.519880223274231F, 0.9499999761581421F, 66.8F, -0.9198802232742309F),
                0.6F, 0F, -REQUEST, List.of(box(-17, 64, -1, 8, 65, 8))), 0F, -0.014674466103315353F, true, false);
        assertNative(BedrockSneakSupport.adjust(box(0.9198802232742309F, 65, 0.3499999761581421F, 1.519880223274231F, 66.8F, 0.9499999761581421F),
                0.6F, REQUEST, 0F, List.of(box(-8, 64, -8, 1, 65, 17))), 0.014674466103315353F, 0F, false, true);
    }

    @Test
    void reducesDiagonalsThroughTheCombinedLoopAndClearsSettledMotion() {
        final var corner = List.of(box(-8, 64, -8, 1, 65, 1));
        assertNative(BedrockSneakSupport.adjust(body(1.2F, 1.2F, 65), 0.6F, 0.08F, 0.08F, corner),
                0.029999997466802597F, 0.029999997466802597F, false, false);
        assertNative(BedrockSneakSupport.adjust(body(1.31F, 1.31F, 65), 0.6F, 0.03F, 0.03F, corner), 0F, 0F, true, true);
        assertNative(BedrockSneakSupport.adjust(body(1.3F, 0.5F, 65), 0.6F, 0.04F, 0F, List.of(box(-8, 64, -8, 1, 65, 17))), 0F, 0F, true, true);
    }

    @Test
    void usesTheNarrowBodyMiddleAndTheLoweredFullHeightProbe() {
        assertNative(BedrockSneakSupport.adjust(box(1.005F, 65, 0.4F, 1.035F, 66.8F, 0.6F), 0.6F, 0.03F, 0F,
                List.of(box(-8, 64, -8, 1, 65, 17))), 0F, 0F, true, true);
        // Java probes only below the feet; the native body probe also reaches this wall.
        assertNative(BedrockSneakSupport.adjust(body(1.2F, 0.5F, 65), 0.6F, 0.1F, 0F, List.of(box(1.5F, 65, -8, 3, 68, 8))),
                0.10000000149011612F, 0F, false, true);
        assertNative(BedrockSneakSupport.adjust(body(1.25F, 0.5F, 65.6F), 0.6F, 0.1F, 0F, List.of(box(-8, 64, -8, 17, 65, 17))),
                0.10000000149011612F, 0F, false, true);
        assertNative(BedrockSneakSupport.adjust(body(0.65F, 1.2198802233F, 65), 0.6F, 0F, REQUEST, List.of(box(-8, 64, -8, 17, 65, 17))),
                0F, REQUEST, true, false);
    }

}
