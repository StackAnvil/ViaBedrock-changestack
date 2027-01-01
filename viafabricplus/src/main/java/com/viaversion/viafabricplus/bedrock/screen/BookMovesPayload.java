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
package com.viaversion.viafabricplus.bedrock.screen;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ServerboundEditBookPacket;
import net.minecraft.resources.Identifier;
import net.raphimc.viabedrock.protocol.packet.InventoryPackets;

import java.util.ArrayList;
import java.util.List;

/** Each move names the left page of an adjacent pair in the current order. */
public record BookMovesPayload(int originalCount, List<Byte> moves, ServerboundEditBookPacket save) implements CustomPacketPayload {

    public static final Type<BookMovesPayload> TYPE = new Type<>(Identifier.parse(InventoryPackets.BOOK_MOVES_CHANNEL));
    public static final StreamCodec<RegistryFriendlyByteBuf, BookMovesPayload> CODEC = CustomPacketPayload.codec(
            (payload, buffer) -> {
                buffer.writeVarInt(payload.originalCount);
                buffer.writeVarInt(payload.moves.size());
                payload.moves.forEach(buffer::writeByte);
                ServerboundEditBookPacket.STREAM_CODEC.encode(buffer, payload.save);
            },
            buffer -> {
                final int originalCount = buffer.readVarInt();
                final int count = buffer.readVarInt();
                if (count < 1 || count > BookPageMoves.MAX_MOVES) {
                    throw new IllegalArgumentException("Invalid book move count");
                }
                final List<Byte> moves = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    moves.add(buffer.readByte());
                }
                return new BookMovesPayload(originalCount, moves, ServerboundEditBookPacket.STREAM_CODEC.decode(buffer));
            });

    public BookMovesPayload {
        moves = List.copyOf(moves);
    }

    @Override
    public Type<BookMovesPayload> type() {
        return TYPE;
    }

}
