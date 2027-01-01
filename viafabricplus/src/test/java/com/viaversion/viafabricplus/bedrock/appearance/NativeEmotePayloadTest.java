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
package com.viaversion.viafabricplus.bedrock.appearance;

import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.UUID;
import net.raphimc.viabedrock.protocol.provider.EmoteProvider;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NativeEmotePayloadTest {

    @Test
    void decodesTheCorePlaybackWireAndPreservesUnsignedFlags() {
        final UUID player = UUID.randomUUID();
        final UUID emote = UUID.randomUUID();
        for (final long ticks : new long[]{0, 20, 12000}) {
            final ByteBuf wire = header(0, player);
            final ByteBuf encoded = Unpooled.buffer();
            try {
                Types.UUID.write(wire, emote);
                Types.VAR_LONG.writePrimitive(wire, ticks);
                wire.writeByte(255);
                final var decoded = NativeEmotePayload.read(wire);
                assertEquals(new NativeEmotePayload.Play(player, emote, ticks, 255), decoded);
                assertFalse(wire.isReadable());
                NativeEmotePayload.write(encoded, decoded);
                wire.readerIndex(0);
                assertEquals(wire, encoded);
            } finally {
                wire.release();
                encoded.release();
            }
        }
    }

    @Test
    void copiesAvailableListsAndRejectsBoundsBeforeReadingEntries() {
        final UUID player = UUID.randomUUID();
        final var emotes = new ArrayList<UUID>();
        for (int index = 0; index < 256; index++) {
            emotes.add(UUID.randomUUID());
        }
        final var expected = new NativeEmotePayload.Available(player, emotes);
        final ByteBuf wire = header(1, player);
        try {
            Types.UUID_ARRAY.write(wire, emotes.toArray(UUID[]::new));
            assertEquals(expected, NativeEmotePayload.read(wire));
            assertFalse(wire.isReadable());
            emotes.clear();
            assertEquals(256, expected.emotes().size());
            assertThrows(UnsupportedOperationException.class, () -> expected.emotes().clear());
        } finally {
            wire.release();
        }
        for (final int count : new int[]{-1, 257, Integer.MAX_VALUE}) {
            final ByteBuf invalid = header(1, player);
            try {
                Types.VAR_INT.writePrimitive(invalid, count);
                assertThrows(IllegalArgumentException.class, () -> NativeEmotePayload.read(invalid));
            } finally {
                invalid.release();
            }
        }
    }

    @Test
    void rejectsInvalidPlaybackAndUnknownProtocolShapes() {
        final UUID player = UUID.randomUUID();
        for (final long ticks : new long[]{-1, Long.MIN_VALUE, 12001}) {
            final ByteBuf invalid = header(0, player);
            try {
                Types.UUID.write(invalid, UUID.randomUUID());
                Types.VAR_LONG.writePrimitive(invalid, ticks);
                invalid.writeByte(0);
                assertThrows(IllegalArgumentException.class, () -> NativeEmotePayload.read(invalid));
            } finally {
                invalid.release();
            }
        }
        final ByteBuf unknown = header(2, player);
        try {
            assertThrows(IllegalArgumentException.class, () -> NativeEmotePayload.read(unknown));
        } finally {
            unknown.release();
        }
        final ByteBuf version = Unpooled.buffer();
        try {
            Types.VAR_INT.writePrimitive(version, EmoteProvider.VERSION + 1);
            assertThrows(IllegalArgumentException.class, () -> NativeEmotePayload.read(version));
        } finally {
            version.release();
        }
    }

    private static ByteBuf header(final int kind, final UUID player) {
        final ByteBuf buffer = Unpooled.buffer();
        Types.VAR_INT.writePrimitive(buffer, EmoteProvider.VERSION);
        Types.VAR_INT.writePrimitive(buffer, kind);
        Types.UUID.write(buffer, player);
        return buffer;
    }

}
