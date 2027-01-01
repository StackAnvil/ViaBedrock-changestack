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

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ServerboundEditBookPacket;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Keep moves local to the editor until the player saves or signs the book. */
public final class BookPageMoves {

    static final int MAX_MOVES = 4096;

    private final int originalCount;
    private final List<Byte> moves = new ArrayList<>();

    public BookPageMoves(final int originalCount) {
        this.originalCount = originalCount;
    }

    public boolean canSwap(final int left, final int pageCount) {
        return left >= 0 && left < pageCount - 1
                && (this.moves.size() < MAX_MOVES || this.moves.getLast() == left);
    }

    public void swap(final List<String> pages, final int left) {
        if (!this.canSwap(left, pages.size())) {
            throw new IllegalArgumentException("Invalid book page move");
        }
        Collections.swap(pages, left, left + 1);
        if (!this.moves.isEmpty() && this.moves.getLast() == left) {
            this.moves.removeLast();
        } else {
            this.moves.add((byte) left);
        }
    }

    public Packet<?> withMoves(final Packet<?> packet) {
        if (this.moves.isEmpty() || !(packet instanceof ServerboundEditBookPacket save)) {
            return packet;
        }
        // Java removes trailing blank pages before saving. Keep every page targeted by
        // a move, including a captionless photo moved onto a newly appended page.
        final int required = Collections.max(this.moves) + 2;
        if (required > this.originalCount && required > save.pages().size()) {
            final List<String> pages = new ArrayList<>(save.pages());
            while (pages.size() < required) {
                pages.add("");
            }
            return new ServerboundCustomPayloadPacket(new BookMovesPayload(this.originalCount, this.moves,
                    new ServerboundEditBookPacket(save.slot(), pages, save.title())));
        }
        return new ServerboundCustomPayloadPacket(new BookMovesPayload(this.originalCount, this.moves, save));
    }

}
