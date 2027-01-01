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

import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.nio.charset.StandardCharsets;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.AudioContentPlaybackType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.MusicPlaybackState;
import net.raphimc.viabedrock.protocol.model.PlaySound;
import net.raphimc.viabedrock.protocol.storage.AudioContentSession;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

public final class AudioContentPackets {

    private AudioContentPackets() {
    }

    public static void register(final BedrockProtocol protocol) {
        protocol.registerClientbound(ClientboundBedrockPackets.PLAY_AUDIO_CONTENT, null, wrapper -> handle(wrapper, true));
        protocol.registerClientbound(ClientboundBedrockPackets.ONLINE_MUSIC_PLAYBACK_RESPONSE, null, wrapper -> handle(wrapper, false));
    }

    private static void handle(final PacketWrapper wrapper, final boolean play) {
        wrapper.cancel();
        final AudioContentSession session = wrapper.user().get(AudioContentSession.class);
        if (session == null) {
            return;
        }
        final ByteBuf data = Unpooled.wrappedBuffer(wrapper.read(Types.REMAINING_BYTES));
        try {
            if (play) {
                final String metadata = field(data);
                final String playback = field(data);
                final AudioContentPlaybackType mode = AudioContentPlaybackType.getByName(BedrockTypes.STRING.read(data));
                final PlaySound sound = PlaySound.TYPE.read(data);
                if (mode != null && !data.isReadable() && !sound.name().isBlank() && Float.isFinite(sound.volume())
                        && Float.isFinite(sound.pitch()) && validTime(sound.playbackPosition()) && validTime(sound.startDelay())) {
                    session.play(metadata, playback, mode, sound);
                }
            } else {
                final int id = data.readIntLE();
                final MusicPlaybackState state = MusicPlaybackState.getByName(BedrockTypes.STRING.read(data));
                final String metadata = field(data);
                final String playback = field(data);
                if (state != null && !data.isReadable()) {
                    session.respond(id, state, metadata, playback);
                }
            }
        } catch (final IllegalArgumentException | IndexOutOfBoundsException ignored) {
            // Reject malformed content without logging signed data.
        } finally {
            data.release();
        }
    }

    private static String field(final ByteBuf data) {
        final int length = BedrockTypes.UNSIGNED_VAR_INT.readPrimitive(data);
        if (length < 0 || length > 32768 || length > data.readableBytes()) {
            throw new IllegalArgumentException("Invalid signed content length");
        }
        final String value = data.readCharSequence(length, StandardCharsets.US_ASCII).toString();
        if (value.chars().anyMatch(c -> c <= 32 || c >= 127)) {
            throw new IllegalArgumentException("Invalid signed content encoding");
        }
        return value;
    }

    private static boolean validTime(final Float seconds) {
        return seconds == null || Float.isFinite(seconds) && seconds >= 0;
    }

}
