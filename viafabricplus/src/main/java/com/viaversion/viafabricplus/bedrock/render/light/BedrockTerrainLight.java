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
package com.viaversion.viafabricplus.bedrock.render.light;

import net.minecraft.core.Direction;

/**
 * How native classic terrain reads the light image. Each vertex keeps the per-channel maximum of the cells around it,
 * and the terrain shader samples the 16x16 image at level / 15 with bilinear filtering. Java averages the cells and
 * samples at texel centers, so block-lit and partly sky-lit terrain drew darker and warmer than native.
 */
public final class BedrockTerrainLight {

    private static final int FULL_BLOCK_LIGHT = 15 << 4;
    private static volatile boolean active;

    private BedrockTerrainLight() {
    }

    public static boolean active() {
        return active;
    }

    /** Returns true when the state changed, so compiled terrain must be rebuilt. */
    public static boolean active(final boolean value) {
        final boolean changed = active != value;
        active = value;
        return changed;
    }

    /** Native vertex light: the brightest block and sky level of the cells around the vertex, taken separately. */
    public static int vertexLight(final int first, final int second, final int third, final int fourth) {
        final int block = Math.max(Math.max(first & 0xFF, second & 0xFF), Math.max(third & 0xFF, fourth & 0xFF));
        final int sky = Math.max(Math.max(first >>> 16 & 0xFF, second >>> 16 & 0xFF), Math.max(third >>> 16 & 0xFF, fourth >>> 16 & 0xFF));
        return block | sky << 16;
    }

    /** The same rule for light caches that flag emissive cells instead of storing full block light for them. */
    public static int vertexLight(final int first, final int second, final int third, final int fourth, final boolean firstEmissive,
                                  final boolean secondEmissive, final boolean thirdEmissive, final boolean fourthEmissive) {
        return vertexLight(emissive(first, firstEmissive), emissive(second, secondEmissive), emissive(third, thirdEmissive),
                emissive(fourth, fourthEmissive));
    }

    /**
     * The quad vertex to emit at {@code vertex}. Quads draw as two triangles split between their first and third
     * vertices, so the split decides how corner shading spreads across a face. Native classic terrain splits north,
     * east and west faces along the other diagonal than Java's face vertex order, so those faces start one vertex
     * later. The same rule keeps the winding.
     */
    public static int quadVertex(final Direction face, final int vertex) {
        return face == Direction.NORTH || face == Direction.EAST || face == Direction.WEST ? vertex + 1 & 3 : vertex;
    }

    private static int emissive(final int light, final boolean emissive) {
        return emissive ? light & 0xFF0000 | FULL_BLOCK_LIGHT : light;
    }

    /**
     * Moves packed light coordinates (16 per level) to where Sodium's sampler, (uv + 8) / 256, reads the native
     * coordinate level / 15. Levels 0 and 15 land on the edge texels, like native clamp-to-edge sampling.
     */
    public static int sampleCoords(final int lightCoords) {
        return coordinate(lightCoords & 0xFFFF) | coordinate(lightCoords >>> 16 & 0xFFFF) << 16;
    }

    private static int coordinate(final int value) {
        return Math.clamp(Math.round(value * 16F / 15F) - 8, 0, 255);
    }

}
