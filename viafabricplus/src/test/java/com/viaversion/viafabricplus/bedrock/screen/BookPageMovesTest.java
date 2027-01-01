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

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ServerboundEditBookPacket;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

final class BookPageMovesTest {

    @Test
    void signingSendsTheMovedPagesAndTitleTogether() {
        final var pages = new ArrayList<>(List.of("one", "two", "three"));
        final var moves = new BookPageMoves(pages.size());
        moves.swap(pages, 0);
        moves.swap(pages, 1);
        final var save = new ServerboundEditBookPacket(2, pages, Optional.of("Journal"));
        final var packet = assertInstanceOf(ServerboundCustomPayloadPacket.class, moves.withMoves(save));
        final var payload = assertInstanceOf(BookMovesPayload.class, packet.payload());
        final var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            BookMovesPayload.CODEC.encode(buffer, payload);
            final var decoded = BookMovesPayload.CODEC.decode(buffer);
            assertEquals(List.of((byte) 0, (byte) 1), decoded.moves());
            assertEquals(List.of("two", "three", "one"), decoded.save().pages());
            assertEquals(Optional.of("Journal"), decoded.save().title());
            assertFalse(buffer.isReadable());
        } finally {
            buffer.release();
        }
    }

    @Test
    void savingRetainsTheCaptionlessPhotoMovedOntoTheNewPage() {
        final var pages = new ArrayList<>(List.of("one", ""));
        final var moves = new BookPageMoves(pages.size());
        pages.add("new");
        moves.swap(pages, 1);
        final var save = new ServerboundEditBookPacket(2, List.of("one", "new"), Optional.empty());
        final var packet = assertInstanceOf(ServerboundCustomPayloadPacket.class, moves.withMoves(save));
        final var payload = assertInstanceOf(BookMovesPayload.class, packet.payload());
        assertEquals(List.of("one", "new", ""), payload.save().pages());
    }

    @Test
    void reversingTheMoveReturnsToTheOrdinarySaveAndKeepsCaptionChanges() {
        final var pages = new ArrayList<>(List.of("one", "two"));
        final var moves = new BookPageMoves(pages.size());
        moves.swap(pages, 0);
        pages.set(1, "revised");
        moves.swap(pages, 0);
        pages.add("new");
        assertFalse(moves.canSwap(2, pages.size()));
        assertEquals(List.of("revised", "two", "new"), pages);
        final var save = new ServerboundEditBookPacket(2, pages, Optional.empty());
        assertSame(save, moves.withMoves(save));
    }

}
