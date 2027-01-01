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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.pistonmaster.stackanvil.movement.CollisionContact;
import net.raphimc.viabedrock.api.model.PlayerPosture;
import net.pistonmaster.stackanvil.movement.MotionVector;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Native 1.26.60.5 pushes on BDS 1.26.66.1 after a stone column filled the cells at the player's feet and head. */
class BedrockDepenetrationTest {

    private static final float STANDING = BedrockPlayerPosture.bodyHeight(PlayerPosture.STANDING, SneakShape.CURRENT);

    @Test
    void centeredBodyStepsDiagonallyOutOfTheLoneColumn() {
        // Native x per tick (z is x + 5): 12 pushes of 0.0707, then ground friction after the body left the column.
        // The capture's second input covered two ticks and skipped 5.6414.
        final List<AABB> world = world(5, 10);
        final double[] perTick = {5.5707, 5.6414, 5.7121, 5.7828, 5.8536, 5.9243, 5.9950, 6.0657, 6.1364, 6.2071, 6.2778, 6.3485, 6.3871, 6.4082};
        double x = 5.5;
        double z = 10.5;
        double motionX = 0;
        double motionZ = 0;
        for (final double expected : perTick) {
            final Vec2 push = BedrockDepenetration.push(body(x, z, STANDING), world);
            motionX = BedrockDepenetration.accumulate(motionX, push.x);
            motionZ = BedrockDepenetration.accumulate(motionZ, push.y);
            x += motionX;
            z += motionZ;
            motionX *= 0.546;
            motionZ *= 0.546;
            assertEquals(expected, x, 1.0E-4);
            assertEquals(expected + 5, z, 1.0E-4);
        }
    }

    @Test
    void pushesAwayFromTheColumnCenterAndTurnsOnlyBlockedAxes() {
        // Offset from the column center.
        assertPush(0.0894F, -0.0447F, 15.7, 10.4, world(15, 10));
        assertPush(0.0759F, -0.0651F, 25.85, 10.2, world(25, 10));
        // A centered body tries +x and +z, then the opposite side of each blocked axis.
        assertPush(0F, -0.1F, 35.5, 10.5, world(35, 10, 1, 0, -1, 0, 0, 1));
        assertPush(-0.0707F, 0.0707F, 45.5, 10.5, world(45, 10, 1, 0, 0, -1));
        // An axis blocked on both sides stops; a blocked offset side turns to the free side.
        assertPush(-0.1F, 0F, 55.3, 10.6, world(55, 10, 0, 1, 0, -1));
        assertPush(0.1F, 0F, 65.3, 10.5, world(65, 10, -1, 0, 0, 1, 0, -1));
    }

    @Test
    void stopsOnTheColumnFaceThatTheLastPushReaches() {
        // Native x per tick at a column free only on x, with the body 0.2 toward -x. The last full push ends 7.6E-6
        // inside the face. ActorMove snaps the body onto it, FinalizeMove flags the x collision and the player stays.
        final List<AABB> world = world(35, 10, 0, 1, 0, -1);
        final List<CollisionContact.Box> obstacles = new ArrayList<>();
        for (final AABB box : world) {
            obstacles.add(new CollisionContact.Box((float) box.minX, (float) box.minY, (float) box.minZ,
                    (float) box.maxX, (float) box.maxY, (float) box.maxZ));
        }
        final float x = 34.800007F;
        final float z = 10.6F;
        AABB box = new AABB(x - 0.3F, 121F, z - 0.3F, x + 0.3F, 121F + STANDING, z + 0.3F);
        double motionX = -0.1 * 0.546;
        for (final float expected : new float[]{34.700001F, 34.700001F, 34.700001F}) {
            motionX = BedrockDepenetration.accumulate(motionX, BedrockDepenetration.push(box, world).x);
            final float request = (float) motionX;
            final MotionVector recovered = CollisionContact.recover(new CollisionContact.Box((float) box.minX, (float) box.minY,
                    (float) box.minZ, (float) box.maxX, (float) box.maxY, (float) box.maxZ), new MotionVector(request, -0.0784F, 0F),
                    obstacles, new MotionVector(0.01F, 0.01F, 0.01F));
            // Without a recovery, the deep column overlap does not block and the floor stops the fall.
            final float resolved = recovered == null ? request : recovered.x();
            final var moved = BedrockMovementPosition.advance(box, new Vec3(resolved, 0, 0));
            box = moved.bounds();
            motionX = BedrockGroundState.contact(request, resolved) ? 0 : motionX * 0.546;
            assertEquals(expected, (float) moved.position().x);
        }
    }

    @Test
    void crawlingBodyIgnoresTheBlockInItsHeadCell() {
        final var crawling = BedrockPlayerPosture.bodyHeight(new PlayerPosture(false, true, false), SneakShape.CURRENT);
        final List<AABB> head = List.of(new AABB(6, 122, 0, 7, 123, 1));
        assertSame(Vec2.ZERO, BedrockDepenetration.push(body(6.5, 0.5, crawling), head));
        assertEquals(0.0707F, BedrockDepenetration.push(body(6.5, 0.5, STANDING), head).x, 1.0E-4F);
    }

    @Test
    void keepsFasterMotionAlongThePush() {
        assertEquals(0.2, BedrockDepenetration.accumulate(0.2, 0.1F));
        assertEquals(-0.15, BedrockDepenetration.accumulate(-0.15, -0.1F));
        assertEquals(0.05, BedrockDepenetration.accumulate(-0.05, 0.1F), 1.0E-7);
    }

    private static void assertPush(final float x, final float z, final double bodyX, final double bodyZ, final List<AABB> world) {
        final Vec2 push = BedrockDepenetration.push(body(bodyX, bodyZ, STANDING), world);
        assertEquals(x, push.x, 1.0E-4F);
        assertEquals(z, push.y, 1.0E-4F);
    }

    private static AABB body(final double x, final double z, final float height) {
        return new AABB(x - 0.3, 121, z - 0.3, x + 0.3, 121 + height, z + 0.3);
    }

    /** A stone floor, a stone column at feet and head height, and stone neighbor columns at the given x/z offsets. */
    private static List<AABB> world(final int x, final int z, final int... neighbors) {
        final List<AABB> boxes = new ArrayList<>();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                boxes.add(new AABB(x + dx, 120, z + dz, x + dx + 1, 121, z + dz + 1));
            }
        }
        column(boxes, x, z);
        for (int i = 0; i < neighbors.length; i += 2) {
            column(boxes, x + neighbors[i], z + neighbors[i + 1]);
        }
        return boxes;
    }

    private static void column(final List<AABB> boxes, final int x, final int z) {
        boxes.add(new AABB(x, 121, z, x + 1, 122, z + 1));
        boxes.add(new AABB(x, 122, z, x + 1, 123, z + 1));
    }

}
