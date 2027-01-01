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
package net.raphimc.viabedrock.api.chunk.light;

import net.pistonmaster.stackanvil.lighting.RegionLighting;

import net.pistonmaster.stackanvil.lighting.ChunkLight;

import java.util.BitSet;

/**
 * Computes Minecraft style sky and block light for a chunk using the block data of the chunk and
 * its eight neighbors. The propagation algorithm is a breadth first flood fill, based on the light
 * engine of Minestom (https://github.com/Minestom/Minestom, Apache License 2.0).
 * <p>
 * Light entering a block loses a level of
 * {@code max(1, opacity)} of that block. Sky light of level 15 travels downwards without losing
 * level as long as it does not enter a light filtering block. Blocks with an opacity of 15 or
 * above fully block light.
 */
public final class LightEngine {

    public static final int LIGHT_LENGTH = RegionLighting.LIGHT_LENGTH;

    private LightEngine() { }

    public static ChunkLight[] computeRegionLight(final int[][][] regionStates, final int sectionCount, final boolean skyLight, final byte[] emissionTable, final byte[] opacityTable) {
        return RegionLighting.computeRegionLight(regionStates, sectionCount, skyLight, emissionTable, opacityTable);
    }

    public static ChunkLight computeCenterLight(final int[][][] regionStates, final int sectionCount, final boolean skyLight, final byte[] emissionTable, final byte[] opacityTable) {
        return RegionLighting.computeCenterLight(regionStates, sectionCount, skyLight, emissionTable, opacityTable);
    }

    public static ChunkLight[] computeRegionLight(final int[][][] regionStates, final BitSet[][] secondaryWater,
                                                  final int sectionCount, final boolean skyLight,
                                                  final byte[] emissionTable, final byte[] opacityTable) {
        return RegionLighting.computeRegionLight(regionStates, secondaryWater, sectionCount, skyLight, emissionTable, opacityTable);
    }

    public static ChunkLight computeCenterLight(final int[][][] regionStates, final BitSet[][] secondaryWater,
                                                final int sectionCount, final boolean skyLight,
                                                final byte[] emissionTable, final byte[] opacityTable) {
        return RegionLighting.computeCenterLight(regionStates, secondaryWater, sectionCount, skyLight, emissionTable, opacityTable);
    }

    public static ChunkLight[] brightenBlockLight(final int[][][] regionStates, final int sectionCount,
                                                   final int sourceX, final int sourceY, final int sourceZ,
                                                   final int emission, final byte[] opacityTable,
                                                   final ChunkLight[] previousLights) {
        return RegionLighting.brightenBlockLight(regionStates, sectionCount, sourceX, sourceY, sourceZ, emission, opacityTable, previousLights);
    }

}
