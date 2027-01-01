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

import com.viaversion.nbt.tag.ByteTag;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.IntTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import net.raphimc.viabedrock.api.model.BedrockBlockState;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;

import java.nio.charset.StandardCharsets;
import java.util.TreeMap;

/** Checks the versioned block identity in a passenger packet once its section is available. */
public final class BlockSeatSupport {

    private static final long OFFSET_BASIS = 0xCBF29CE484222325L;
    private static final long PRIME = 0x100000001B3L;

    private final BlockPosition position;
    private final long expected;
    private BedrockBlockState checked;

    public BlockSeatSupport(final PassengerOfBlocks seat) {
        this.position = seat.position();
        this.expected = seat.blockType();
    }

    public boolean replaced(final ChunkTracker chunks, final BlockStateRewriter blocks) {
        final var section = chunks.getChunkSection(this.position);
        if (section == null || section.hasPendingBlockUpdates()) {
            return false;
        }
        if (!(blocks.blockState(chunks.getBlockState(this.position)) instanceof BedrockBlockState state)
                || state == this.checked || "minecraft:client_request_placeholder_block".equals(state.namespacedIdentifier())) {
            return false;
        }
        final CompoundTag tag = state.blockStateTag();
        if (!(tag.get("version") instanceof IntTag version) || !(tag.get("states") instanceof CompoundTag states)) {
            return false;
        }
        long properties = 0;
        for (final var entry : new TreeMap<>(states.getValue()).entrySet()) {
            final long value;
            if (entry.getValue() instanceof ByteTag flag) {
                value = number(flag.asByte(), 1);
            } else if (entry.getValue() instanceof IntTag integer) {
                value = number(integer.asInt(), Integer.BYTES);
            } else if (entry.getValue() instanceof StringTag text) {
                value = string(text.getValue());
            } else {
                return false;
            }
            properties = append(properties, entry.getKey(), value);
        }
        // Only these three entries belong to the native state compound. Palette IDs are transport metadata.
        long identity = append(0, "name", string(state.namespacedIdentifier()));
        identity = append(identity, "states", properties);
        identity = append(identity, "version", number(version.asInt(), Integer.BYTES));
        if (identity != this.expected) {
            return true;
        }
        this.checked = state;
        return false;
    }

    private static long append(final long hash, final String key, final long value) {
        return combine(combine(hash, string(key)), number(value, Long.BYTES));
    }

    private static long combine(final long seed, final long value) {
        return seed ^ (value + 0x9E3779B9L + (seed << 6) + (seed >>> 2));
    }

    private static long string(final String text) {
        long hash = OFFSET_BASIS;
        for (final byte b : text.getBytes(StandardCharsets.UTF_8)) {
            hash = (hash ^ (b & 0xFF)) * PRIME;
        }
        return hash;
    }

    private static long number(long value, final int bytes) {
        long hash = OFFSET_BASIS;
        for (int i = 0; i < bytes; i++) {
            hash = (hash ^ (value & 0xFF)) * PRIME;
            value >>>= 8;
        }
        return hash;
    }

}
