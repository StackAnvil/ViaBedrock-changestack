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
package net.raphimc.viabedrock.protocol.model;

import net.pistonmaster.stackanvil.biomes.BiomeIds;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.viaversion.util.Key;
import io.netty.buffer.ByteBuf;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/** Level-specific biome definitions for the current connection. */
public record ServerBiomeRegistry(CompoundTag definitions, Map<Integer, String> customBiomes) {

    private static final int FIRST_CUSTOM_ID = BiomeIds.FIRST_CUSTOM_ID;
    private static final int NO_ID = BiomeIds.NO_ID;
    private static final Pattern IDENTIFIER = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    public static ServerBiomeRegistry read(final ByteBuf input, final CompoundTag defaults) {
        final int count = length(input, 31);
        final var records = new TreeMap<Integer, Entry>();
        for (int i = 0; i < count; i++) {
            final int name = input.readUnsignedShortLE();
            final int id = input.readUnsignedShortLE();
            final float temperature = number(input);
            final float downfall = number(input);
            final float snow = number(input);
            final float depth = number(input);
            final float scale = number(input);
            final int water = input.readIntLE();
            final boolean rain = input.readBoolean();
            final int[] tags = input.readBoolean() ? new int[length(input, 2)] : null;
            if (tags != null) {
                for (int j = 0; j < tags.length; j++) {
                    tags[j] = input.readUnsignedShortLE();
                }
            }
            if (input.readBoolean()) {
                skipGeneration(input);
            }
            if (records.put(name, new Entry(id, temperature, downfall, snow, depth, scale, water, rain, tags)) != null) {
                throw new IllegalArgumentException("Duplicate biome name index");
            }
        }
        final int size = length(input, 1);
        final var strings = new ArrayList<String>(size);
        for (int i = 0; i < size; i++) {
            strings.add(input.readCharSequence(length(input, 1), StandardCharsets.UTF_8).toString());
        }
        if (input.isReadable()) {
            throw new IllegalArgumentException("Trailing biome data");
        }

        final CompoundTag definitions = defaults.copy();
        final var custom = new BiomeIds.Registry();
        final var names = new HashSet<String>();
        for (final var record : records.entrySet()) {
            final String name = Key.namespaced(strings.get(record.getKey()));
            if (!IDENTIFIER.matcher(name).matches() || name.equals("minecraft:the_void") || !names.add(name)) {
                throw new IllegalArgumentException("Invalid biome name");
            }
            final Entry entry = record.getValue();
            CompoundTag biome = definitions.getCompoundTag(name);
            if (biome == null) {
                custom.add(name, entry.id, InvalidId::new);
                biome = new CompoundTag();
                biome.putDouble("blueSporeDensity", 0);
                biome.putDouble("whiteAshDensity", 0);
                biome.putDouble("redSporeDensity", 0);
                biome.putDouble("ashDensity", 0);
                biome.put("tags", new ListTag<>(StringTag.class));
                definitions.put(name, biome);
            } else if (entry.id < FIRST_CUSTOM_ID) {
                throw new InvalidId("VanillaBiomesWithId");
            }
            biome.putDouble("temperature", entry.temperature);
            biome.putDouble("downfall", entry.downfall);
            biome.putDouble("foliageSnow", entry.snow);
            biome.putDouble("depth", entry.depth);
            biome.putDouble("scale", entry.scale);
            biome.putBoolean("rain", entry.rain);
            final CompoundTag color = new CompoundTag();
            color.putInt("alpha", entry.water >>> 24);
            color.putInt("red", entry.water >>> 16 & 255);
            color.putInt("green", entry.water >>> 8 & 255);
            color.putInt("blue", entry.water & 255);
            biome.put("mapWaterColor", color);
            if (entry.tags != null) {
                final var tags = new ListTag<>(StringTag.class);
                for (int index : entry.tags) {
                    tags.add(new StringTag(strings.get(index)));
                }
                biome.put("tags", tags);
            }
        }
        return new ServerBiomeRegistry(definitions, custom.entries());
    }

    private static float number(final ByteBuf input) {
        final float value = input.readFloatLE();
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException("Non-finite biome data");
        }
        return value;
    }

    // Protocol 2259 interleaves optional generation rules with the biome records.
    // Java needs the climate, map colors and tags after them, but does not generate terrain here.
    private static void skipGeneration(final ByteBuf input) {
        if (input.readBoolean()) {
            input.skipBytes(4 * Float.BYTES); // climate
        }
        if (input.readBoolean()) {
            skipFeatures(input);
        }
        if (input.readBoolean()) {
            input.skipBytes(Integer.BYTES + 5); // mountain block and five flags
        }
        if (input.readBoolean()) {
            for (int i = length(input, 42); i > 0; i--) {
                input.skipBytes(3 * Float.BYTES);
                skipCoordinateRange(input);
                skipSurfaceMaterial(input);
            }
        }
        if (input.readBoolean()) {
            for (int i = 0; i < 4; i++) {
                skipWeightedBiomes(input);
            }
            skipTransformations(input);
            skipTransformations(input);
            for (int i = length(input, 5); i > 0; i--) {
                readUnsignedInt(input); // temperature category
                input.skipBytes(Integer.BYTES);
            }
        }
        if (input.readBoolean()) {
            input.skipBytes(5 * Float.BYTES); // multinoise
        }
        if (input.readBoolean()) {
            skipTransformations(input); // legacy generation
        }
        if (input.readBoolean()) {
            for (int i = length(input, 17); i > 0; i--) {
                input.skipBytes(2 * Short.BYTES);
                input.skipBytes(length(input, Short.BYTES) * Short.BYTES);
                input.skipBytes(2 * Float.BYTES + Integer.BYTES);
            }
        }
        if (input.readBoolean()) {
            input.skipBytes(1); // village type
        }
        skipSurfaceBuilder(input);
        skipSurfaceBuilder(input); // subsurface
    }

    private static void skipFeatures(final ByteBuf input) {
        for (int i = length(input, 23); i > 0; i--) {
            for (int j = length(input, 15); j > 0; j--) {
                skipCoordinateRange(input);
                input.skipBytes(2 * Integer.BYTES); // grid offset and step
                readUnsignedInt(input); // distribution
            }
            readUnsignedInt(input); // evaluation order
            readUnsignedInt(input); // chance percent type
            input.skipBytes(Short.BYTES + 2 * Integer.BYTES);
            readUnsignedInt(input); // iterations type
            input.skipBytes(4 * Short.BYTES + 1); // iterations, feature references and placement flag
        }
    }

    private static void skipCoordinateRange(final ByteBuf input) {
        readUnsignedInt(input);
        input.skipBytes(Short.BYTES);
        readUnsignedInt(input);
        input.skipBytes(Short.BYTES);
    }

    private static void skipWeightedBiomes(final ByteBuf input) {
        final int size = Short.BYTES + Integer.BYTES;
        input.skipBytes(length(input, size) * size);
    }

    private static void skipTransformations(final ByteBuf input) {
        for (int i = length(input, 7); i > 0; i--) {
            skipWeightedBiomes(input);
            input.skipBytes(Short.BYTES + Integer.BYTES);
        }
    }

    private static void skipSurfaceMaterial(final ByteBuf input) {
        input.skipBytes(6 * Integer.BYTES);
    }

    private static void skipSurfaceBuilder(final ByteBuf input) {
        if (!input.readBoolean()) {
            return;
        }
        if (input.readBoolean()) {
            skipSurfaceMaterial(input);
        }
        input.skipBytes(4); // surface flags
        if (input.readBoolean()) {
            input.skipBytes(2 * Integer.BYTES + 2); // mesa
        }
        if (input.readBoolean()) {
            input.skipBytes(length(input, Integer.BYTES) * Integer.BYTES);
            input.skipBytes(length(input, Integer.BYTES) * Integer.BYTES);
            for (int i = 0; i < 3; i++) {
                if (input.readBoolean()) {
                    input.skipBytes(Integer.BYTES);
                }
            }
        }
        if (input.readBoolean()) {
            input.skipBytes(length(input, Integer.BYTES) * Integer.BYTES);
            for (int i = length(input, 17); i > 0; i--) {
                input.skipBytes(length(input, 1)); // noise name
                input.skipBytes(3 * Float.BYTES + Integer.BYTES); // threshold, range and block
            }
            input.skipBytes(length(input, 1)); // noise descriptor name
            input.skipBytes(Integer.BYTES); // first octave
            input.skipBytes(length(input, Float.BYTES) * Float.BYTES);
        }
    }

    private static long readUnsignedInt(final ByteBuf input) {
        final int start = input.readerIndex();
        final long value = BedrockTypes.UNSIGNED_VAR_LONG.readPrimitive(input);
        if (input.readerIndex() - start > 5 || value > 0xFFFFFFFFL) {
            throw new IllegalArgumentException("Invalid biome integer");
        }
        return value;
    }

    private static int length(final ByteBuf input, final int minimumBytes) {
        final long length = readUnsignedInt(input);
        if (length > input.readableBytes() / minimumBytes || length > NO_ID + 1) {
            throw new IllegalArgumentException("Invalid biome list length");
        }
        return (int) length;
    }

    private record Entry(int id, float temperature, float downfall, float snow, float depth, float scale, int water, boolean rain, int[] tags) {
    }

    public static final class InvalidId extends IllegalArgumentException {
        private final String[] arguments;

        private InvalidId(final String key, final String... arguments) {
            super("disconnectionScreen.biomeData." + key);
            this.arguments = arguments;
        }

        public String[] arguments() {
            return this.arguments.clone();
        }
    }

}
