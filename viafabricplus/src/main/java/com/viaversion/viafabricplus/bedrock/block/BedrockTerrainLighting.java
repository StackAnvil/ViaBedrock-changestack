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
package com.viaversion.viafabricplus.bedrock.block;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.pistonmaster.stackanvil.blocks.CustomBlockFaceLighting;
import net.pistonmaster.stackanvil.blocks.CustomBlockLighting;

/** Adapts client world and physical quad coordinates to the shared native face lighting calculation. */
public final class BedrockTerrainLighting {

    private BedrockTerrainLighting() {
    }

    public static void prepare(final BlockAndTintGetter level, final BlockState state, final BlockPos pos,
                               final CustomBlockLighting material, final Direction faceDirection, final Direction shadeDirection,
                               final Positions positions, final Corners output) {
        final float[][] vertices = new float[4][3];
        for (int i = 0; i < 4; i++) {
            for (int axis = 0; axis < 3; axis++) {
                vertices[i][axis] = positions.coordinate(i, axis);
            }
        }
        final Direction authored = shadeDirection == null ? faceDirection : shadeDirection;
        final float[] normal = normal(vertices, authored);
        final CardinalLighting cardinal = level.cardinalLighting();
        final float directional = CustomBlockLighting.directional(normal[0], normal[1], normal[2],
                cardinal.byFace(Direction.WEST), cardinal.byFace(Direction.EAST), cardinal.byFace(Direction.DOWN),
                cardinal.byFace(Direction.UP), cardinal.byFace(Direction.NORTH), cardinal.byFace(Direction.SOUTH));
        final BlockPos.MutableBlockPos samplePos = new BlockPos.MutableBlockPos();
        final CustomBlockFaceLighting.Neighborhood neighborhood = (x, y, z) -> {
            samplePos.setWithOffset(pos, x, y, z);
            final BlockState sample = x == 0 && y == 0 && z == 0 ? state : level.getBlockState(samplePos);
            return new CustomBlockFaceLighting.Sample(nativeLight(level, sample, samplePos), sample.getShadeBrightness(level, samplePos), sample.isSolidRender());
        };
        if (CustomBlockFaceLighting.perVertex(material, vertices)) {
            final var sampled = CustomBlockFaceLighting.sampleVertices(vertices, normal, neighborhood);
            for (int i = 0; i < 4; i++) {
                output.corner(i, sampled[i].light(), material.shade(sampled[i].ambient(), directional));
            }
            return;
        }
        // Native fallback faces share one light and use AO 1, so only directional dimming shades them.
        final int light = CustomBlockFaceLighting.faceLight(vertices, normal, neighborhood);
        final float shade = material.shade(1F, directional);
        for (int i = 0; i < 4; i++) {
            output.corner(i, light, shade);
        }
    }

    /** The face's continuous unit normal, oriented to its authored direction; degenerate quads use that direction. */
    static float[] normal(final float[][] vertices, final Direction authored) {
        final float ax = vertices[1][0] - vertices[0][0];
        final float ay = vertices[1][1] - vertices[0][1];
        final float az = vertices[1][2] - vertices[0][2];
        final float[] axis = {authored.getStepX(), authored.getStepY(), authored.getStepZ()};
        for (int third = 2; third < 4; third++) {
            final float bx = vertices[third][0] - vertices[0][0];
            final float by = vertices[third][1] - vertices[0][1];
            final float bz = vertices[third][2] - vertices[0][2];
            final float x = ay * bz - az * by;
            final float y = az * bx - ax * bz;
            final float z = ax * by - ay * bx;
            final float length = (float) Math.sqrt(x * x + y * y + z * z);
            if (length > 1E-6F) {
                final float sign = x * axis[0] + y * axis[1] + z * axis[2] < 0F ? -1F : 1F;
                return new float[]{x / length * sign, y / length * sign, z / length * sign};
            }
        }
        return axis;
    }

    private static int nativeLight(final BlockAndTintGetter level, final BlockState state, final BlockPos pos) {
        return CustomBlockFaceLighting.withBlockEmission(LightCoordsUtil.pack(level.getBrightness(LightLayer.BLOCK, pos),
                level.getBrightness(LightLayer.SKY, pos)), state.getLightEmission());
    }

    @FunctionalInterface
    public interface Positions {

        float coordinate(int vertex, int axis);

    }

    @FunctionalInterface
    public interface Corners {

        void corner(int vertex, int light, float shade);

    }

}
