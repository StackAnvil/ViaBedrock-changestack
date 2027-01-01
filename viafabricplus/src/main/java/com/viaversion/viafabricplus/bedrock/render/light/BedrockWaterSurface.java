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

import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.NoiseBiomeResolver;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LightEngine;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Native classic water shading. The renderchunk material multiplies the texture by the vertex color, so water draws
 * as texture * water_surface_color * light, with texture alpha * water_surface_transparency. Its vertex shader then
 * moves the transparency toward opaque with camera distance, which the add-on's terrain shaders reproduce in
 * {@code bedrock_water.glsl} from the alpha that {@link #color} encodes.
 * <p>
 * The transparency is the biome's {@code surface_opacity}, averaged per vertex over the 16 by 16 columns from
 * {@code x - 7} and {@code z - 7}, so it ramps over 16 blocks at a biome border and reaches its midpoint one block
 * before the border like native. Top-face vertices average the light of the cells above them, where a cell that hides
 * the surface counts as the dimmest open one. Side and bottom faces take the flat light of the cell they face and a fixed native
 * shade instead of Java's directional shade; sides also draw more transparent. The top face's underside is drawn only
 * when the block above the water does not hide it.
 */
public final class BedrockWaterSurface {

    /** The native default {@code surface_opacity} for biomes whose client definition does not set one. */
    static final float SURFACE_TRANSPARENCY = 0.65F;
    /** Native side faces draw at this share of the surface transparency. */
    public static final float SIDE_TRANSPARENCY = 0.69F;
    /** The native shade of side faces, which does not depend on their direction. */
    public static final float SIDE_SHADE = 0.57F;
    /** The native shade of bottom faces. */
    public static final float BOTTOM_SHADE = 0.5F;
    /** The first and last blended column relative to the vertex, inclusive. */
    private static final int BLEND_MIN = -7;
    private static final int BLEND_MAX = 8;
    private static final int CACHE_LIMIT = 4096;
    private static volatile Map<ResourceKey<Biome>, Float> biomeTransparency = Map.of();
    private static final ThreadLocal<Cache> CACHE = ThreadLocal.withInitial(Cache::new);
    // Mean grey of the vanilla Bedrock textures (still_water_grey, flowing_water_grey) over Java's (water_still,
    // water_flow), so Java's textures draw with the native texture's brightness. bedrock_water.glsl scales the alpha.
    private static final float STILL_GREY = 163.98F / 177.09F;
    private static final float FLOWING_GREY = 167.96F / 168.75F;

    private BedrockWaterSurface() {
    }

    /** Replaces the per-biome {@code surface_opacity} values; biomes without one use the native default. */
    public static void biomeTransparency(final Map<String, Float> transparency) {
        final Map<ResourceKey<Biome>, Float> keyed = new HashMap<>();
        transparency.forEach((biome, value) -> {
            final Identifier identifier = Identifier.tryParse(biome);
            if (identifier != null) {
                keyed.put(ResourceKey.create(Registries.BIOME, identifier), value);
            }
        });
        biomeTransparency = Map.copyOf(keyed);
    }

    /** Whether any biome sets a transparency other than the default, so a world needs to remesh its water. */
    public static boolean hasBiomeTransparency() {
        return !biomeTransparency.isEmpty();
    }

    /**
     * The native transparency at a water vertex: the mean {@code surface_opacity} of the 16 by 16 columns from
     * {@code x - 7} to {@code x + 8} and {@code z - 7} to {@code z + 8}, read from the biome cells at the vertex height.
     */
    public static float vertexTransparency(final @Nullable NoiseBiomeResolver biomes, final int x, final int y, final int z) {
        final Map<ResourceKey<Biome>, Float> transparency = biomeTransparency;
        if (biomes == null || transparency.isEmpty()) {
            return SURFACE_TRANSPARENCY;
        }
        final Cache cache = CACHE.get();
        cache.reset(biomes, transparency);
        final int quartY = QuartPos.fromBlock(y);
        float sum = 0F;
        for (int quartX = QuartPos.fromBlock(x + BLEND_MIN); quartX <= QuartPos.fromBlock(x + BLEND_MAX); quartX++) {
            final int columnsX = overlap(x, quartX);
            for (int quartZ = QuartPos.fromBlock(z + BLEND_MIN); quartZ <= QuartPos.fromBlock(z + BLEND_MAX); quartZ++) {
                sum += columnsX * overlap(z, quartZ) * cache.transparency(quartX, quartY, quartZ);
            }
        }
        final int columns = BLEND_MAX - BLEND_MIN + 1;
        return sum / (columns * columns);
    }

    private static int overlap(final int vertex, final int quart) {
        final int start = QuartPos.toBlock(quart);
        return Math.min(vertex + BLEND_MAX + 1, start + 4) - Math.max(vertex + BLEND_MIN, start);
    }

    /**
     * Whether native draws the underside of a water top face below {@code above}. Native omits it under a block that
     * hides the surface, while Java also draws it when one of the eight cells beside that block is open. Sodium draws a
     * source block's underside only when its neighbours expose it.
     */
    public static boolean drawsTopUnderside(final BlockState above) {
        return !above.isSolidRender();
    }

    /**
     * Native light at the top-face vertex at block corner {@code x, z}, from the four cells at height {@code y} that meet
     * there. See {@link #topVertexLight(BlockState[], int[])}.
     */
    public static int topVertexLight(final BlockAndTintGetter level, final int x, final int y, final int z) {
        final BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();
        final BlockState[] blocks = new BlockState[4];
        final int[] light = new int[4];
        for (int i = 0; i < 4; i++) {
            cell.set(x - 1 + (i & 1), y, z - 1 + (i >> 1));
            blocks[i] = level.getBlockState(cell);
            light[i] = LightCoordsUtil.getLightCoords(level, cell);
        }
        return topVertexLight(blocks, light);
    }

    /**
     * Native light at a top-face vertex: the block and sky levels of the four cells above the water that meet at the
     * vertex, each averaged and rounded half up. A cell whose block hides the surface counts as the dimmest open cell
     * instead of with Java's light of 0 inside it, so a pool along a wall or under a narrow opening stays as bright as
     * the open water. Light is given as Java light coordinates.
     */
    public static int topVertexLight(final BlockState[] blocks, final int[] light) {
        int openBlock = LightEngine.MAX_LEVEL;
        int openSky = LightEngine.MAX_LEVEL;
        boolean open = false;
        for (int i = 0; i < 4; i++) {
            if (blocks[i].isSolidRender()) {
                continue;
            }
            open = true;
            openBlock = Math.min(openBlock, LightCoordsUtil.block(light[i]));
            openSky = Math.min(openSky, LightCoordsUtil.sky(light[i]));
        }
        int block = 0;
        int sky = 0;
        for (int i = 0; i < 4; i++) {
            final boolean hidden = open && blocks[i].isSolidRender();
            block += hidden ? openBlock : LightCoordsUtil.block(light[i]);
            sky += hidden ? openSky : LightCoordsUtil.sky(light[i]);
        }
        return LightCoordsUtil.pack(block + 2 >> 2, sky + 2 >> 2);
    }

    /**
     * The vertex color that draws Java's water texture like the native texture. Its alpha byte stays below 254, which
     * marks it as water for the terrain shaders: the upper bits carry the transparency in 126ths and the low bit is set
     * for flowing water, whose native texture is opaque.
     */
    public static int color(final int color, final boolean still, final float transparency) {
        final int encoded = Math.round(Math.clamp(transparency, 0F, 1F) * 126F);
        return ARGB.color(encoded << 1 | (still ? 0 : 1), ARGB.scaleRGB(color, still ? STILL_GREY : FLOWING_GREY));
    }

    /** The section buffer stores one block byte and one sky byte per vertex. */
    public static long cornerLight(final int corner, final int light) {
        return ((light & 255L) | (light >>> 8 & 0xFF00L)) << (corner * 16);
    }

    /** The fluid API exposes only a scalar light. Scope the four samples to the synchronous section write. */
    public static FluidRenderer.Output litOutput(final FluidRenderer.Output output, final long corners) {
        return (layer, x, y, z, quad, color, brightness, light) -> {
            final Cache cache = CACHE.get();
            final BakedQuad previous = cache.quad;
            final long previousLight = cache.corners;
            cache.quad = quad;
            cache.corners = corners;
            try {
                output.put(layer, x, y, z, quad, color, brightness, light);
            } finally {
                cache.quad = previous;
                cache.corners = previousLight;
            }
        };
    }

    public static long sectionLight(final BakedQuad quad, final long fallback) {
        final Cache cache = CACHE.get();
        if (cache.quad != quad) {
            return fallback;
        }
        // The underside uses a different winding. Follow the emitted vertices on both sides.
        long result = 0;
        for (int i = 0; i < 4; i++) {
            final var vertex = quad.position(i);
            final int corner = Math.round(vertex.x()) + 2 * Math.round(vertex.z());
            result |= (cache.corners >>> (corner * 16) & 0xFFFFL) << (i * 16);
        }
        return result;
    }

    private static final class Cache {
        @Nullable
        private BakedQuad quad;
        private long corners;
        private final Long2FloatOpenHashMap values = new Long2FloatOpenHashMap();
        @Nullable
        private NoiseBiomeResolver biomes;
        @Nullable
        private Map<ResourceKey<Biome>, Float> transparency;

        void reset(final NoiseBiomeResolver biomes, final Map<ResourceKey<Biome>, Float> transparency) {
            if (this.biomes != biomes || this.transparency != transparency || this.values.size() > CACHE_LIMIT) {
                this.values.clear();
                this.biomes = biomes;
                this.transparency = transparency;
            }
        }

        float transparency(final int quartX, final int quartY, final int quartZ) {
            final long key = BlockPos.asLong(quartX, quartY, quartZ);
            if (this.values.containsKey(key)) {
                return this.values.get(key);
            }
            final float value = this.biomes.getNoiseBiome(quartX, quartY, quartZ).unwrapKey()
                .map(this.transparency::get).orElse(SURFACE_TRANSPARENCY);
            this.values.put(key, value);
            return value;
        }
    }

}
