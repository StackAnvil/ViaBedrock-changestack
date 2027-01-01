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
package com.viaversion.viafabricplus.bedrock.screen.container;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class NativeInventoryBlockIconTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void fullCubeTopShowsTheTextureCornerFromTheOppositeCorner() {
        final ItemQuads turned = NativeInventoryBlockIcon.turnCubeTop(cube(1F));
        final BakedQuad top = face(turned, Direction.UP);
        // The texture's (0, 0) corner, at the north-west top corner in Java's model, moves to the south-east one.
        assertEquals(uv(0, 0), uvAt(top, 1, 1, 1));
        assertEquals(uv(16, 16), uvAt(top, 0, 1, 0));
        assertEquals(uv(16, 0), uvAt(top, 0, 1, 1));
        for (final Direction side : Direction.Plane.HORIZONTAL) {
            assertEquals(face(cube(1F), side).packedUV0(), face(turned, side).packedUV0());
        }
    }

    @Test
    void shapesOtherThanTheFullCubeKeepJavasTop() {
        final ItemQuads slab = cube(.5F);
        assertSame(slab, NativeInventoryBlockIcon.turnCubeTop(slab));
    }

    @Test
    void lightEmittingBlockIconsDrawUnshadedLikeNative() {
        assertTrue(NativeInventoryBlockIcon.unshaded(Items.GLOWSTONE));
        assertTrue(NativeInventoryBlockIcon.unshaded(Items.MAGMA_BLOCK));
        assertTrue(NativeInventoryBlockIcon.unshaded(Items.ENCHANTING_TABLE));
    }

    @Test
    void dimAndUnlitBlocksKeepNativeFaceShading() {
        assertFalse(NativeInventoryBlockIcon.unshaded(Items.REDSTONE_LAMP));
        assertFalse(NativeInventoryBlockIcon.unshaded(Items.FURNACE));
        assertFalse(NativeInventoryBlockIcon.unshaded(Items.END_PORTAL_FRAME));
        assertFalse(NativeInventoryBlockIcon.unshaded(Items.STONE));
    }

    @Test
    void dragonEggIconDrawsItsOwnUnshadedMeshDespiteLightOne() {
        assertTrue(NativeInventoryBlockIcon.unshaded(Items.DRAGON_EGG));
    }

    @Test
    void dedicatedShapeIconsUseBlockFaceShadesWithoutChangingTheirQuads() {
        final ItemQuads lectern = cube(.5F);
        assertSame(lectern, NativeInventoryBlockIcon.quads(Items.LECTERN, new Vector3f(30, 225, 0), lectern));
        assertTrue(NativeInventoryBlockIcon.blockShaded(lectern));
        final ItemQuads stone = cube(1F);
        assertFalse(NativeInventoryBlockIcon.blockShaded(NativeInventoryBlockIcon.quads(Items.STONE,
                new Vector3f(30, 225, 0), stone)));
    }

    @Test
    void mipmappedQuadsOfTheDedicatedShapeKeepTheBlockFaceShades() {
        final ItemQuads sensor = cube(.5F);
        NativeInventoryBlockIcon.quads(Items.CALIBRATED_SCULK_SENSOR, new Vector3f(30, 45, 0), sensor);
        final ItemQuads mipped = cube(.5F);
        NativeInventoryBlockIcon.keepBlockShading(sensor, mipped);
        assertTrue(NativeInventoryBlockIcon.blockShaded(mipped));
        final ItemQuads stone = cube(1F);
        final ItemQuads mippedStone = cube(1F);
        NativeInventoryBlockIcon.keepBlockShading(stone, mippedStone);
        assertFalse(NativeInventoryBlockIcon.blockShaded(mippedStone));
    }

    /** A box from y 0 to height with Java's default positional UVs: u along +x, v along +z on the top. */
    private static ItemQuads cube(final float height) {
        final List<BakedQuad> quads = new ArrayList<>();
        for (final Direction direction : Direction.values()) {
            final float[][] corners = switch (direction) {
                case UP -> new float[][] {{0, height, 0}, {0, height, 1}, {1, height, 1}, {1, height, 0}};
                case DOWN -> new float[][] {{0, 0, 1}, {0, 0, 0}, {1, 0, 0}, {1, 0, 1}};
                case NORTH -> new float[][] {{1, height, 0}, {1, 0, 0}, {0, 0, 0}, {0, height, 0}};
                case SOUTH -> new float[][] {{0, height, 1}, {0, 0, 1}, {1, 0, 1}, {1, height, 1}};
                case WEST -> new float[][] {{0, height, 0}, {0, 0, 0}, {0, 0, 1}, {0, height, 1}};
                case EAST -> new float[][] {{1, height, 1}, {1, 0, 1}, {1, 0, 0}, {1, height, 0}};
            };
            final Vector3f[] positions = new Vector3f[4];
            final long[] uvs = new long[4];
            for (int i = 0; i < 4; i++) {
                positions[i] = new Vector3f(corners[i][0], corners[i][1], corners[i][2]);
                uvs[i] = direction == Direction.UP ? uv(corners[i][0] * 16, corners[i][2] * 16) : uv(i, direction.ordinal());
            }
            quads.add(new BakedQuad(positions[0], positions[1], positions[2], positions[3], uvs[0], uvs[1], uvs[2], uvs[3], direction, null));
        }
        return new ItemQuads(quads, quads, List.of());
    }

    private static BakedQuad face(final ItemQuads quads, final Direction direction) {
        return quads.all().stream().filter(quad -> quad.direction() == direction).findFirst().orElseThrow();
    }

    private static long uvAt(final BakedQuad quad, final float x, final float y, final float z) {
        for (int i = 0; i < 4; i++) {
            if (quad.position(i).equals(new Vector3f(x, y, z))) {
                return quad.packedUV(i);
            }
        }
        throw new AssertionError("No vertex at " + x + ", " + y + ", " + z);
    }

    private static long uv(final float u, final float v) {
        return ((long) Float.floatToIntBits(u) << 32) | (Float.floatToIntBits(v) & 0xFFFFFFFFL);
    }

}
