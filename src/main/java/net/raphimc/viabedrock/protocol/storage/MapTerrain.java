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
package net.raphimc.viabedrock.protocol.storage;

import net.pistonmaster.stackanvil.maps.MapPixels;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.chunks.DataPalette;
import com.viaversion.viaversion.api.minecraft.chunks.PaletteType;
import com.viaversion.viaversion.libs.fastutil.ints.Int2IntOpenHashMap;
import com.viaversion.viaversion.libs.fastutil.ints.IntOpenHashSet;
import com.viaversion.viaversion.util.Key;
import net.raphimc.viabedrock.api.chunk.BedrockChunk;
import net.raphimc.viabedrock.api.chunk.section.BedrockChunkSection;
import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;

import java.util.BitSet;

final class MapTerrain {

    private static final int SIDE = 128;
    private static final int UNKNOWN = -1;
    private static final int TRANSPARENT = -2;
    private static final int WATER = -3;
    private static final int GRASS = -4;
    private static final int FOLIAGE = -5;
    private static final int BED_HEAD = -6;
    private static final int BED_FOOT = -7;
    private static final int HEIGHT_ONLY = -8;
    private static final int VINE = -9;
    private static final int[] BED_COLORS = {
        0xFEFFF9, 0x337FD8, 0xD84CB2, 0xD89966, 0x33E5E5, 0x19CC7F, 0xA57FF2, 0x4C4C4C,
        0x999999, 0x997F4C, 0xCD5A99, 0xB24C33, 0x334C66, 0x337F66, 0x333399, 0x191919
    };
    private final UserConnection user;
    private final Int2IntOpenHashMap waterColors = new Int2IntOpenHashMap();
    private final Int2IntOpenHashMap grassColors = new Int2IntOpenHashMap();
    private final Int2IntOpenHashMap foliageColors = new Int2IntOpenHashMap();
    private final ChunkTracker chunks;
    private final BlockStateRewriter states;
    private final Int2IntOpenHashMap colors = new Int2IntOpenHashMap();
    private final IntOpenHashSet cover = new IntOpenHashSet();
    private final int air;

    private MapTerrain(final UserConnection user, final ChunkTracker chunks) {
        this.user = user;
        this.chunks = chunks;
        this.states = user.get(BlockStateRewriter.class);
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
        final MapTerrain terrain = new MapTerrain(user, chunks);
        return MapPixels.paintSurfaces(map.scale(), origin.x(), origin.z(), player.x(), player.z(), pixels, sent, terrain::sample);
    }

    // A zoomed-out pixel covers a square of columns. Do not upload a guess for missing terrain.
    private float sample(final int x, final int z, final int step, final MapPixels.Surfaces samples) {
        final BedrockChunk chunk = this.chunks.getChunk(x >> 4, z >> 4);
        if (chunk == null) {
            return samples.missingChunk();
        }
        int height = 0;
        int count = 0;
        for (int dx = 0; dx < step; dx++) {
            for (int dz = 0; dz < step; dz++) {
                final int surface = this.surface(chunk.getSections(), x + dx, z + dz, count++, samples);
                if (surface < 0) {
                    return Float.NaN;
                }
                // Bedrock divides each signed world elevation before accumulating the pixel.
                height += (this.chunks.getMinY() + surface) / (step * step);
            }
        }
        return height;
    }

    private int surface(final BedrockChunkSection[] sections, final int x, final int z, final int index, final MapPixels.Surfaces samples) {
        int coverHeight = -1;
        int coverColor = UNKNOWN;
        int upperCoverColor = UNKNOWN;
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
                final int id = palette.idAt(x & 15, y, z & 15);
                if (id == this.air) {
                    continue;
                }
                int surface = section * 16 + y;
                final int base = this.colors.computeIfAbsent(id, this::color);
                int color = base == BED_HEAD || base == BED_FOOT ? this.bedColor(x, surface, z, base == BED_HEAD) : base;
                if (color == TRANSPARENT) {
                    continue;
                }
                if (color == UNKNOWN) {
                    return -1;
                }
                // Bedrock starts two blocks above the column height contributor. Keep
                // only the nearest cover and any cover immediately above it.
                if (this.cover.contains(id)) {
                    upperCoverColor = coverHeight == surface + 1 ? coverColor : UNKNOWN;
                    coverHeight = surface;
                    coverColor = color;
                    continue;
                }
                if (coverHeight == surface + 1 && upperCoverColor != UNKNOWN) {
                    color = upperCoverColor;
                    surface += 2;
                } else if (coverHeight > surface && coverHeight <= surface + 2) {
                    color = coverColor;
                    surface = coverHeight;
                }
                if (color == HEIGHT_ONLY) {
                    samples.heightOnly();
                } else if (color == WATER) {
                    this.sampleWater(sections, x, surface, z, index, samples);
                } else if (color == VINE) {
                    this.sampleVegetation(x, surface, z, index, samples, MapPixels.Vegetation.VINE);
                } else if (color == GRASS || color == FOLIAGE) {
                    this.sampleVegetation(x, surface, z, index, samples, color == GRASS ? MapPixels.Vegetation.GRASS : MapPixels.Vegetation.FOLIAGE);
                } else {
                    samples.solid(index, color);
                }
                return surface;
            }
        }
        return -1;
    }

    private void sampleWater(final BedrockChunkSection[] sections, final int x, final int surface, final int z,
                             final int index, final MapPixels.Surfaces samples) {
        int red = 0;
        int green = 0;
        int blue = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                final int biome = this.biomeId(x + dx, surface, z + dz);
                final int tint = biome == UNKNOWN ? UNKNOWN : this.waterColors.computeIfAbsent(biome, this::biomeWaterColor);
                if (tint == UNKNOWN) {
                    samples.heightOnly();
                    return;
                }
                red += tint >> 16 & 255;
                green += tint >> 8 & 255;
                blue += tint & 255;
            }
        }

        // At nine blocks below the surface even the lighter checkerboard cells are dark.
        // Zoomed pixels average all columns, so their counts cannot be clamped independently.
        int depth = 0;
        for (int y = surface - 1; y >= 0 && this.chunks.getMinY() + y > 0; y--) {
            final BedrockChunkSection section = sections[y >> 4];
            if (section == null || section.hasPendingBlockUpdates()) {
                samples.heightOnly();
                return;
            }
            if (section.palettesCount(PaletteType.BLOCKS) == 0) {
                break;
            }
            final int id = section.palettes(PaletteType.BLOCKS).get(0).idAt(x & 15, y & 15, z & 15);
            if (id == this.air || this.colors.computeIfAbsent(id, this::color) != WATER) {
                break;
            }
            depth++;
        }
        samples.water(index, red, green, blue, depth);
    }

    private void sampleVegetation(final int x, final int surface, final int z, final int index,
                                  final MapPixels.Surfaces samples, final MapPixels.Vegetation vegetation) {
        final Int2IntOpenHashMap colors = vegetation == MapPixels.Vegetation.GRASS ? this.grassColors : this.foliageColors;
        final int radius = vegetation.radius();
        int red = 0;
        int green = 0;
        int blue = 0;
        for (int dx = -radius; dx <= radius; dx += radius) {
            for (int dz = -radius; dz <= radius; dz += radius) {
                if (!vegetation.samples(dx, dz)) {
                    continue;
                }
                final int biome = this.biomeId(x + dx, surface, z + dz);
                final int tint = biome == UNKNOWN ? UNKNOWN : colors.computeIfAbsent(biome, id -> this.biomeVegetationColor(id, vegetation));
                if (tint == UNKNOWN) {
                    samples.heightOnly();
                    return;
                }
                red += tint >> 16 & 255;
                green += tint >> 8 & 255;
                blue += tint & 255;
            }
        }
        samples.vegetation(index, vegetation, red, green, blue);
    }

    private int biomeId(final int x, final int surface, final int z) {
        final BedrockChunk chunk = this.chunks.getChunk(x >> 4, z >> 4);
        if (chunk == null || surface >> 4 >= chunk.getSections().length) {
            return UNKNOWN;
        }
        final BedrockChunkSection section = chunk.getSections()[surface >> 4];
        if (section == null) {
            return UNKNOWN;
        }
        final DataPalette biomes = section.palette(PaletteType.BIOMES);
        if (biomes == null || biomes.size() == 0) {
            return UNKNOWN;
        }
        return biomes.idAt(x & 15, surface & 15, z & 15);
    }

    private int biomeWaterColor(final int id) {
        final GameSessionStorage session = this.user.get(GameSessionStorage.class);
        final String name = this.biomeName(id);
        if (session == null || name == null) {
            return UNKNOWN;
        }
        // The biome registry supplies a map tint distinct from the resource pack's water surface.
        final CompoundTag biome = session.getBedrockBiomeDefinitions().getCompoundTag(Key.namespaced(name));
        final CompoundTag color = biome == null ? null : biome.getCompoundTag("mapWaterColor");
        if (color == null) {
            return UNKNOWN;
        }
        final int red = color.getInt("red", -1);
        final int green = color.getInt("green", -1);
        final int blue = color.getInt("blue", -1);
        if (((red | green | blue) & ~255) != 0) {
            return UNKNOWN;
        }
        return red << 16 | green << 8 | blue;
    }

    private int biomeVegetationColor(final int id, final MapPixels.Vegetation vegetation) {
        final GameSessionStorage session = this.user.get(GameSessionStorage.class);
        if (session == null) {
            return UNKNOWN;
        }
        final String name = this.biomeName(id);
        // Swamp tints use native overrides and positional noise instead of the climate gradient.
        if (name == null || name.equals("swampland") || name.equals("swampland_mutated") || name.equals("mangrove_swamp")) {
            return UNKNOWN;
        }
        final CompoundTag biome = session.getBedrockBiomeDefinitions().getCompoundTag(Key.namespaced(name));
        if (biome == null || biome.getNumberTag("temperature") == null || biome.getNumberTag("downfall") == null) {
            return UNKNOWN;
        }
        return vegetation.color(biome.getNumberTag("temperature").asFloat(), biome.getNumberTag("downfall").asFloat());
    }

    private String biomeName(final int id) {
        String name = BedrockProtocol.MAPPINGS.getBedrockBiomes().inverse().get(id);
        if (name == null) {
            final GameSessionStorage session = this.user.get(GameSessionStorage.class);
            if (session != null && session.getServerBiomes() != null) {
                name = session.getServerBiomes().customBiomes().get(id);
            }
        }
        return name;
    }

    private int bedColor(final int x, final int surface, final int z, final boolean head) {
        // Only the bed half belongs to the palette. Adjacent beds can share a state but have different dyes.
        final var bed = this.chunks.getBlockEntity(new BlockPosition(x, this.chunks.getMinY() + surface, z));
        if (bed == null || bed.tag() == null || !"Bed".equals(bed.tag().getString("id"))) {
            return TRANSPARENT;
        }
        final int dye = head ? 0 : bed.tag().getByte("color", (byte) -1);
        return dye >= 0 && dye < BED_COLORS.length ? BED_COLORS[dye] : TRANSPARENT;
    }

    private int color(final int id) {
        final BlockState state = this.states.blockState(id);
        if (state == null || !"minecraft".equals(state.namespace())) {
            return UNKNOWN;
        }
        return switch (state.identifier()) {
            case "bed" -> "1".equals(state.properties().get("head_piece_bit")) ? BED_HEAD : BED_FOOT;
            case "water", "flowing_water" -> WATER;
            // The unknown element has no uploaded color but still casts a slope onto the next row.
            case "element_0" -> HEIGHT_ONLY;
            case "vine" -> {
                this.cover.add(id);
                yield VINE;
            }
            case "acacia_sapling", "allium", "azalea", "azure_bluet", "beetroot", "big_dripleaf", "birch_sapling",
                    "brown_mushroom", "bush", "cactus_flower", "carrots", "closed_eyeblossom", "crimson_fungus",
                    "crimson_roots", "firefly_bush", "glow_lichen", "hanging_roots", "spore_blossom",
                    "black_carpet", "blue_carpet", "brown_carpet", "cyan_carpet", "gray_carpet", "green_carpet",
                    "light_blue_carpet", "light_gray_carpet", "lime_carpet", "magenta_carpet", "orange_carpet",
                    "pink_carpet", "purple_carpet", "red_carpet", "white_carpet", "yellow_carpet" -> {
                this.cover.add(id);
                yield MapPixels.color(state.identifier());
            }
            case "brain_coral", "brain_coral_fan", "brain_coral_wall_fan", "bubble_coral", "bubble_coral_fan",
                    "bubble_coral_wall_fan", "fern", "fire_coral", "fire_coral_fan", "fire_coral_wall_fan",
                    "grass_block", "horn_coral", "horn_coral_fan", "horn_coral_wall_fan", "short_grass",
                    "tube_coral", "tube_coral_fan", "tube_coral_wall_fan" -> GRASS;
            case "acacia_leaves", "dark_oak_leaves", "jungle_leaves", "mangrove_leaves", "oak_leaves" -> FOLIAGE;
            default -> MapPixels.color(state.identifier(), state.properties().get("pillar_axis"));
        };
    }

}
