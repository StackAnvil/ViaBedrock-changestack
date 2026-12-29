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
package net.raphimc.viabedrock.protocol.model;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.viaversion.util.Key;
import io.netty.buffer.ByteBuf;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/** Level-specific biome definitions for the negotiated server-side generation path. */
public record ServerBiomeRegistry(CompoundTag definitions, Map<Integer, String> customBiomes) {

    private static final int FIRST_CUSTOM_ID = 30000;
    private static final int NO_ID = 65535;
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
                // A server can still send generation rules despite CompatibleWithClientSideChunkGen=false.
                // Keep the installed registry rather than interpreting those rules as the next entry.
                return null;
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
        final var custom = new LinkedHashMap<Integer, String>();
        final var names = new HashSet<String>();
        Boolean explicit = null;
        for (final var record : records.entrySet()) {
            final String name = Key.namespaced(strings.get(record.getKey()));
            if (!IDENTIFIER.matcher(name).matches() || name.equals("minecraft:the_void") || !names.add(name)) {
                throw new IllegalArgumentException("Invalid biome name");
            }
            final Entry entry = record.getValue();
            CompoundTag biome = definitions.getCompoundTag(name);
            if (biome == null) {
                final boolean hasId = entry.id != NO_ID;
                if (explicit != null && explicit != hasId) {
                    throw new InvalidId("MixedIdPresence");
                }
                explicit = hasId;
                final int id = hasId ? entry.id : FIRST_CUSTOM_ID + custom.size();
                if (id < FIRST_CUSTOM_ID || id >= NO_ID) {
                    throw new InvalidId("ReservedRange", name, "30000", "65534");
                }
                final String previous = custom.put(id, name);
                if (previous != null) {
                    throw new InvalidId("IdDuplication", name, previous);
                }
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
        return new ServerBiomeRegistry(definitions, Collections.unmodifiableMap(custom));
    }

    private static float number(final ByteBuf input) {
        final float value = input.readFloatLE();
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException("Non-finite biome data");
        }
        return value;
    }

    private static int length(final ByteBuf input, final int minimumBytes) {
        final int start = input.readerIndex();
        final long length = BedrockTypes.UNSIGNED_VAR_LONG.readPrimitive(input);
        if (input.readerIndex() - start > 5 || length > input.readableBytes() / minimumBytes || length > NO_ID + 1) {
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
