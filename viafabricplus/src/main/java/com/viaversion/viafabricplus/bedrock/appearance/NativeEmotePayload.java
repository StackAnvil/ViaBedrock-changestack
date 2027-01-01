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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.raphimc.viabedrock.protocol.provider.EmoteProvider;

/** The core's existing versioned emote transport, including bounded available-emote lists. */
public record NativeEmotePayload(Message message) implements CustomPacketPayload {

    public static final Type<NativeEmotePayload> TYPE = new Type<>(Identifier.parse(EmoteProvider.CHANNEL));
    public static final StreamCodec<RegistryFriendlyByteBuf, NativeEmotePayload> CODEC = CustomPacketPayload.codec(
            (payload, buffer) -> write(buffer, payload.message), buffer -> new NativeEmotePayload(read(buffer)));

    static Message read(final ByteBuf buffer) {
        if (Types.VAR_INT.readPrimitive(buffer) != EmoteProvider.VERSION) {
            throw new IllegalArgumentException("Unknown emote payload version");
        }
        final int kind = Types.VAR_INT.readPrimitive(buffer);
        final UUID player = Types.UUID.read(buffer);
        return switch (kind) {
            case 0 -> new Play(player, Types.UUID.read(buffer), Types.VAR_LONG.readPrimitive(buffer), buffer.readUnsignedByte());
            case 1 -> {
                final int count = Types.VAR_INT.readPrimitive(buffer);
                if (count < 0 || count > 256) {
                    throw new IllegalArgumentException("Invalid available-emote count");
                }
                final var emotes = new ArrayList<UUID>(count);
                for (int index = 0; index < count; index++) {
                    emotes.add(Types.UUID.read(buffer));
                }
                yield new Available(player, emotes);
            }
            default -> throw new IllegalArgumentException("Unknown emote payload kind");
        };
    }

    static void write(final ByteBuf buffer, final Message message) {
        Types.VAR_INT.writePrimitive(buffer, EmoteProvider.VERSION);
        Types.VAR_INT.writePrimitive(buffer, message instanceof Play ? 0 : 1);
        Types.UUID.write(buffer, message.player());
        switch (message) {
            case Play play -> {
                Types.UUID.write(buffer, play.emote);
                Types.VAR_LONG.writePrimitive(buffer, play.ticks);
                buffer.writeByte(play.flags);
            }
            case Available available -> {
                Types.VAR_INT.writePrimitive(buffer, available.emotes.size());
                for (final UUID emote : available.emotes) {
                    Types.UUID.write(buffer, emote);
                }
            }
        }
    }

    @Override
    public Type<NativeEmotePayload> type() {
        return TYPE;
    }

    sealed interface Message permits Play, Available {
        UUID player();
    }

    record Play(UUID player, UUID emote, long ticks, int flags) implements Message {
        Play {
            if (Long.compareUnsigned(ticks, 12000) > 0 || flags < 0 || flags > 255) {
                throw new IllegalArgumentException("Invalid emote playback");
            }
        }
    }

    record Available(UUID player, List<UUID> emotes) implements Message {
        Available {
            emotes = List.copyOf(emotes);
            if (emotes.size() > 256) {
                throw new IllegalArgumentException("Invalid available-emote count");
            }
        }
    }

}
