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

import com.viaversion.viafabricplus.bedrock.movement.BedrockPlayerPosture.SneakShape;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BedrockPlayerPostureTest {

    @Test
    void usesNativeFloatRoundingAndInsetAtWorldCoordinates() {
        final var body = new AABB(-7.3, 104.5, 15.7, -6.7, 105.1, 16.3);
        for (final var pose : new Pose[]{Pose.STANDING, Pose.CROUCHING, Pose.SWIMMING}) {
            final var probe = BedrockPlayerPosture.probe(body, pose, SneakShape.CURRENT);
            final float height = pose == Pose.STANDING ? 1.8F : pose == Pose.CROUCHING ? 1.49F : 0.6F;
            assertEquals((double) ((float) body.minX + 0.01F), probe.minX);
            assertEquals((double) ((float) body.maxX - 0.01F), probe.maxX);
            assertEquals((double) ((float) body.minY + 0.01F), probe.minY);
            assertEquals((double) (((float) body.minY + height) - 0.01F), probe.maxY);
            assertEquals((double) ((float) body.minZ + 0.01F), probe.minZ);
            assertEquals((double) ((float) body.maxZ - 0.01F), probe.maxZ);
        }
        final var ceiling = new AABB(-8, 106, 15, -6, 107, 17);
        assertTrue(BedrockPlayerPosture.probe(body, Pose.STANDING, SneakShape.CURRENT).intersects(ceiling));
        assertFalse(BedrockPlayerPosture.probe(body, Pose.CROUCHING, SneakShape.CURRENT).intersects(ceiling));
        assertFalse(BedrockPlayerPosture.probe(body, Pose.SWIMMING, SneakShape.CURRENT).intersects(ceiling));
    }

    @Test
    void collapsesInvertedInsetAxesAndRejectsUnrelatedPoses() {
        final var probe = BedrockPlayerPosture.probe(new AABB(0, 0, 0, 0.01, 1, 0.01), Pose.SWIMMING, SneakShape.CURRENT);
        assertEquals(probe.minX, probe.maxX);
        assertEquals(probe.minZ, probe.maxZ);
        assertTrue(probe.minY < probe.maxY);
        assertThrows(IllegalArgumentException.class,
                () -> BedrockPlayerPosture.probe(new AABB(0, 0, 0, 1, 1, 1), Pose.SLEEPING, SneakShape.CURRENT));
    }

    @Test
    void worldsBelowOnePointTwentyTenKeepTheFullHeightSneakingBody() {
        for (final String version : new String[]{"1.20.0", "1.20", "1.19.80", "1.20.9-beta.1", "0.16.0"}) {
            assertSame(SneakShape.LEGACY, SneakShape.forBaseGameVersion(version), version);
        }
        for (final String version : new String[]{"1.20.10", "1.21.0", "2.0.0", "*", "", "1.x", "01.19.0"}) {
            assertSame(SneakShape.CURRENT, SneakShape.forBaseGameVersion(version), version);
        }
        final var body = new AABB(0.2, 64, 0.2, 0.8, 65.8, 0.8);
        final var ceiling = new AABB(0, 65.5, 0, 1, 66.5, 1);
        assertTrue(BedrockPlayerPosture.probe(body, Pose.CROUCHING, SneakShape.LEGACY).intersects(ceiling));
        assertFalse(BedrockPlayerPosture.probe(body, Pose.CROUCHING, SneakShape.CURRENT).intersects(ceiling));
        assertEquals(1.495F, SneakShape.LEGACY.eyeHeight());
    }

}
