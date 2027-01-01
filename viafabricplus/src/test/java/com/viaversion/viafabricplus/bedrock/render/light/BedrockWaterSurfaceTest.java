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

import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.NoiseBiomeResolver;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockWaterSurfaceTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static int blockLevel(final BlockState[] blocks, final int... levels) {
        final int[] light = new int[4];
        for (int i = 0; i < 4; i++) {
            light[i] = LightCoordsUtil.pack(levels[i], 0);
        }
        return LightCoordsUtil.block(BedrockWaterSurface.topVertexLight(blocks, light));
    }

    private static BlockState[] cells(final Block... blocks) {
        final BlockState[] states = new BlockState[4];
        for (int i = 0; i < 4; i++) {
            states[i] = blocks[i].defaultBlockState();
        }
        return states;
    }

    @Test
    void waterLightFollowsEachCornerAcrossBothWindingsAndIsScopedToTheEmittedQuad() {
        final var nw = new Vector3f(0, 0.9F, 0);
        final var ne = new Vector3f(1, 0.8F, 0);
        final var sw = new Vector3f(0, 0.7F, 1);
        final var se = new Vector3f(1, 0.6F, 1);
        final var top = new BakedQuad(nw, sw, se, ne, 0, 0, 0, 0, Direction.UP, null);
        final var underside = new BakedQuad(ne, se, sw, nw, 0, 0, 0, 0, Direction.DOWN, null);
        final long corners = BedrockWaterSurface.cornerLight(0, LightCoordsUtil.pack(1, 5))
                | BedrockWaterSurface.cornerLight(1, LightCoordsUtil.pack(2, 6))
                | BedrockWaterSurface.cornerLight(2, LightCoordsUtil.pack(3, 7))
                | BedrockWaterSurface.cornerLight(3, LightCoordsUtil.pack(4, 8));
        final var output = BedrockWaterSurface.litOutput((_, _, _, _, quad, _, _, _) -> {
            assertEquals(quad == top ? 0x6020804070305010L : 0x5010703080406020L, BedrockWaterSurface.sectionLight(quad, 0));
            assertEquals(42L, BedrockWaterSurface.sectionLight(quad == top ? underside : top, 42L));
        }, corners);
        output.put(ChunkSectionLayer.TRANSLUCENT, 0, 0, 0, top, -1, 255, 0);
        output.put(ChunkSectionLayer.TRANSLUCENT, 0, 0, 0, underside, -1, 255, 0);
        assertEquals(42L, BedrockWaterSurface.sectionLight(underside, 42L));
    }

    @Test
    void topVertexAveragesTheFourCellsAboveAndRoundsHalfUp() {
        final BlockState[] open = cells(Blocks.AIR, Blocks.AIR, Blocks.AIR, Blocks.AIR);
        // Native pools under a row of level 9 light: a vertex between the 9 and 8 cells drew level 9, not 8.
        assertEquals(9, blockLevel(open, 9, 8, 9, 8));
        // One level 9 cell in a level 8 layer: its four vertices average 8.25 and drew level 8.
        assertEquals(8, blockLevel(open, 9, 8, 8, 8));
        // Below a point light the vertex takes the mean, one level under the brightest cell.
        assertEquals(12, blockLevel(open, 13, 12, 12, 11));
    }

    @Test
    void topVertexAveragesSkyLightSeparately() {
        final int light = BedrockWaterSurface.topVertexLight(cells(Blocks.AIR, Blocks.AIR, Blocks.AIR, Blocks.AIR), new int[] {
            LightCoordsUtil.pack(14, 15), LightCoordsUtil.pack(0, 15), LightCoordsUtil.pack(0, 13), LightCoordsUtil.pack(0, 12)});
        assertEquals(4, LightCoordsUtil.block(light));
        assertEquals(14, LightCoordsUtil.sky(light));
    }

    @Test
    void topVertexBesideTheWallKeepsTheLightOfTheOpenCells() {
        // A one-block tank under an open or glass top with a glowstone or sea lantern background has level 14 above
        // the water and solid blocks beside it. Native draws the top face's underside at level 14: seen from below it adds
        // the same color as native only at 14, not at the level 7 that Java's light of 0 in the solid blocks gives.
        assertEquals(14, blockLevel(cells(Blocks.AIR, Blocks.AIR, Blocks.STONE, Blocks.STONE), 14, 14, 0, 0));
        assertEquals(14, blockLevel(cells(Blocks.GLASS, Blocks.STONE, Blocks.GLASS, Blocks.STONE), 14, 0, 14, 0));
    }

    @Test
    void topVertexCountsHiddenCellsAsTheDimmestOpenCell() {
        // Along a walled channel lit from one end, native vertices between level 13 and 12 cells drew level 12, not
        // the 12.5 rounded up to 13 that a mean of only the open cells gives.
        assertEquals(12, blockLevel(cells(Blocks.STONE, Blocks.STONE, Blocks.AIR, Blocks.AIR), 0, 0, 13, 12));
    }

    @Test
    void stillAndFlowingWaterTakeTheNativeTextureBrightness() {
        assertEquals(0xAF * 163.98F / 177.09F, ARGB.green(BedrockWaterSurface.color(0xFF44AFF5, true, BedrockWaterSurface.SURFACE_TRANSPARENCY)), 1F);
        assertEquals(0xAF, ARGB.green(BedrockWaterSurface.color(0xFF44AFF5, false, BedrockWaterSurface.SURFACE_TRANSPARENCY)), 1F);
    }

    @Test
    void waterAlphaCarriesTheSurfaceTransparencyBelowTheOpaqueTerrainAlpha() {
        // bedrock_water.glsl leaves alpha 254 and 255 to other terrain and reads the transparency from the upper bits.
        for (final boolean still : new boolean[] {true, false}) {
            final int alpha = ARGB.alpha(BedrockWaterSurface.color(0xFF44AFF5, still, BedrockWaterSurface.SURFACE_TRANSPARENCY));
            assertEquals(0.65F, (alpha >> 1) / 126F, 0.005F);
            assertEquals(still ? 0 : 1, alpha & 1);
        }
    }

    @Test
    void waterUndersideIsHiddenOnlyByAnOpaqueBlockDirectlyAbove() {
        // Sealed native tanks let 0.37 of the background through from below, the same as one layer from above;
        // under air or glass they let 0.14 through, so the underside of the top face was drawn as a second layer.
        assertFalse(BedrockWaterSurface.drawsTopUnderside(Blocks.STONE.defaultBlockState()));
        assertTrue(BedrockWaterSurface.drawsTopUnderside(Blocks.AIR.defaultBlockState()));
        assertTrue(BedrockWaterSurface.drawsTopUnderside(Blocks.GLASS.defaultBlockState()));
    }

    @Test
    void waterTransparencyRampIsHalfwayOneBlockBeforeTheBiomeBorderOnBothAxes() {
        // Native pools crossing desert to warm ocean borders on both axes fit a 16-column box from x - 7 to x + 8:
        // across a border at x 0 the vertex transparency leaves 0.65 after x -9, is halfway at x -1 and is 0.55 from x 7.
        BedrockWaterSurface.biomeTransparency(Map.of("minecraft:warm_ocean", 0.55F));
        try {
            final ResourceKey<Biome> desert = ResourceKey.create(Registries.BIOME, Identifier.withDefaultNamespace("desert"));
            final ResourceKey<Biome> warmOcean = ResourceKey.create(Registries.BIOME, Identifier.withDefaultNamespace("warm_ocean"));
            final NoiseBiomeResolver alongX = (quartX, _, _) ->
                Holder.Reference.createStandAlone(null, quartX < 0 ? desert : warmOcean);
            assertEquals(0.65F, BedrockWaterSurface.vertexTransparency(alongX, -9, 62, 5), 1E-6F);
            assertEquals(0.625F, BedrockWaterSurface.vertexTransparency(alongX, -5, 62, 5), 1E-6F);
            assertEquals(0.60F, BedrockWaterSurface.vertexTransparency(alongX, -1, 62, 5), 1E-6F);
            assertEquals(0.55F, BedrockWaterSurface.vertexTransparency(alongX, 7, 62, 5), 1E-6F);
            // The box sits on the same side of the vertex along z, so with the warm ocean at negative z the ramp is
            // still halfway at z -1.
            final NoiseBiomeResolver alongZ = (_, _, quartZ) ->
                Holder.Reference.createStandAlone(null, quartZ < 0 ? warmOcean : desert);
            assertEquals(0.55F, BedrockWaterSurface.vertexTransparency(alongZ, 5, 62, -9), 1E-6F);
            assertEquals(0.60F, BedrockWaterSurface.vertexTransparency(alongZ, 5, 62, -1), 1E-6F);
            assertEquals(0.65F, BedrockWaterSurface.vertexTransparency(alongZ, 5, 62, 7), 1E-6F);
        } finally {
            BedrockWaterSurface.biomeTransparency(Map.of());
        }
    }

}
