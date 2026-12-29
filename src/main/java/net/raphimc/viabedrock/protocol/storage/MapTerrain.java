/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.storage;

import net.pistonmaster.stackanvil.maps.MapPixels;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.chunks.DataPalette;
import com.viaversion.viaversion.api.minecraft.chunks.PaletteType;
import com.viaversion.viaversion.libs.fastutil.ints.Int2IntOpenHashMap;
import net.raphimc.viabedrock.api.chunk.BedrockChunk;
import net.raphimc.viabedrock.api.chunk.section.BedrockChunkSection;
import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;

import java.util.BitSet;

final class MapTerrain {

    private static final int SIDE = 128;
    private static final int UNKNOWN = -1;
    private static final int TRANSPARENT = -2;
    private final ChunkTracker chunks;
    private final BlockStateRewriter states;
    private final Int2IntOpenHashMap colors = new Int2IntOpenHashMap();
    private final int air;

    private MapTerrain(final ChunkTracker chunks, final BlockStateRewriter states) {
        this.chunks = chunks;
        this.states = states;
        this.air = chunks.bedrockAirId();
    }

    static BitSet paint(final UserConnection user, final MapTracker.MapData map, final int[] pixels, final BitSet sent) {
        final BitSet changed = new BitSet();
        if (map.locked() || map.dimension() != Dimension.OVERWORLD.ordinal() || map.scale() == null
                || map.scale() < 0 || map.scale() > 4 || pixels.length != SIDE * SIDE) {
            return changed;
        }
        final ChunkTracker chunks = user.get(ChunkTracker.class);
        if (chunks == null || chunks.getDimension() != Dimension.OVERWORLD) {
            return changed;
        }
        final EntityTracker entities = user.get(EntityTracker.class);
        if (entities == null || entities.getClientPlayer() == null) {
            return changed;
        }
        final Position3f player = entities.getClientPlayer().position();
        final BlockPosition origin = map.origin();
        final MapTerrain terrain = new MapTerrain(chunks, user.get(BlockStateRewriter.class));
        return MapPixels.paint(map.scale(), origin.x(), origin.z(), player.x(), player.z(), pixels, sent, terrain::sample);
    }

    // A zoomed-out pixel covers a square of columns. Do not upload a guess for missing terrain.
    private float sample(final int x, final int z, final int step, final int[] samples) {
        final BedrockChunk chunk = this.chunks.getChunk(x >> 4, z >> 4);
        if (chunk == null) {
            return Float.NaN;
        }
        int height = 0;
        int count = 0;
        for (int dx = 0; dx < step; dx++) {
            for (int dz = 0; dz < step; dz++) {
                final int surface = this.surface(chunk.getSections(), (x + dx) & 15, (z + dz) & 15, count++, samples);
                if (surface < 0) {
                    return Float.NaN;
                }
                // Bedrock divides each signed world elevation before accumulating the pixel.
                height += (this.chunks.getMinY() + surface) / (step * step);
            }
        }
        return height;
    }

    private int surface(final BedrockChunkSection[] sections, final int x, final int z, final int index, final int[] samples) {
        for (int section = sections.length - 1; section >= 0; section--) {
            final BedrockChunkSection blocks = sections[section];
            if (blocks == null || blocks.hasPendingBlockUpdates()) {
                return -1;
            }
            if (blocks.palettesCount(PaletteType.BLOCKS) == 0) {
                continue;
            }
            final DataPalette palette = blocks.palettes(PaletteType.BLOCKS).get(0);
            if (palette.size() == 1 && palette.idByIndex(0) == this.air) {
                continue;
            }
            for (int y = 15; y >= 0; y--) {
                final int id = palette.idAt(x, y, z);
                if (id == this.air) {
                    continue;
                }
                final int color = this.colors.computeIfAbsent(id, this::color);
                if (color == TRANSPARENT) {
                    continue;
                }
                if (color == UNKNOWN) {
                    return -1;
                }
                samples[index] = color;
                return section * 16 + y;
            }
        }
        return -1;
    }

    private int color(final int id) {
        final BlockState state = this.states.blockState(id);
        if (state == null || !"minecraft".equals(state.namespace())) {
            return UNKNOWN;
        }
        return MapPixels.color(state.identifier());
    }

}
