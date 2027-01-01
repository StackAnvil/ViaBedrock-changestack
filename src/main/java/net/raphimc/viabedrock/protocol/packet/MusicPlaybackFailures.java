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
package net.raphimc.viabedrock.protocol.packet;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.pistonmaster.cubeconverter.resource.LanguageTable;
import net.raphimc.viabedrock.platform.ViaBedrockPlatform.MusicPlaybackRestrictions;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.MusicPlaybackState;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;

final class MusicPlaybackFailures {

    // Native notification order is independent of the order of the failures in the packet.
    private enum Reason {
        OWNERSHIP("ownershipRequired"),
        OFFLINE("offline"),
        OWNERSHIP_OR_CONNECTIVITY("ownershipOrConnectivity"),
        ONLINE_AUDIO_DISABLED("onlineAudioDisabled"),
        CELLULAR_DATA_DISABLED("cellularDataDisabled");

        private final String key;

        Reason(final String key) {
            this.key = "disc." + key + ".failedSong";
        }
    }

    private MusicPlaybackFailures() {
    }

    static List<String> messages(final byte[] payload, final LanguageTable texts, final MusicPlaybackRestrictions restrictions) {
        final var groups = new EnumMap<Reason, List<String>>(Reason.class);
        final ByteBuf input = Unpooled.wrappedBuffer(payload);
        try {
            final int count = length(input, 28);
            for (int i = 0; i < count; i++) {
                // Cereal carries the lowercase name here, not the underlying uint8 enum value.
                final String name = string(input, 8);
                final MusicPlaybackState state = MusicPlaybackState.getByName(name);
                if (state == null || !state.name().toLowerCase(Locale.ROOT).equals(name)) {
                    return List.of();
                }
                final String description = string(input, 65536);
                final Reason reason = classify(state, restrictions);
                if (reason != null) {
                    groups.computeIfAbsent(reason, ignored -> new ArrayList<>()).add(description);
                }
            }
            if (input.isReadable()) {
                return List.of();
            }
        } catch (final IndexOutOfBoundsException | IllegalArgumentException malformed) {
            return List.of();
        } finally {
            input.release();
        }

        final List<String> messages = new ArrayList<>(groups.size());
        groups.forEach((reason, songs) -> messages.add(texts.translate(reason.key + (songs.size() == 1 ? "" : "s"), String.join(", ", songs))));
        return messages;
    }

    private static Reason classify(final MusicPlaybackState state, final MusicPlaybackRestrictions restrictions) {
        return switch (state) {
            case Local -> null;
            case NotFound -> restrictions.offline() ? Reason.OWNERSHIP_OR_CONNECTIVITY : Reason.OWNERSHIP;
            case Pending -> restrictions.offline() ? Reason.OFFLINE : null;
            case Online -> {
                if (restrictions.onlineAudioDisabled()) {
                    yield Reason.ONLINE_AUDIO_DISABLED;
                }
                if (restrictions.offline()) {
                    yield Reason.OFFLINE;
                }
                yield restrictions.cellularDataDisabled() ? Reason.CELLULAR_DATA_DISABLED : null;
            }
        };
    }

    private static String string(final ByteBuf input, final int limit) {
        return input.readCharSequence(length(input, limit), StandardCharsets.UTF_8).toString();
    }

    // All lengths in this payload fit in three unsigned VarInt bytes.
    private static int length(final ByteBuf input, final int limit) {
        int value = 0;
        for (int shift = 0; shift <= 14; shift += 7) {
            final int next = input.readUnsignedByte();
            value |= (next & 127) << shift;
            if (value > limit) {
                throw new IllegalArgumentException("Invalid music playback failure length");
            }
            if (next < 128) {
                return value;
            }
        }
        throw new IllegalArgumentException("Oversized music playback failure length");
    }

}
