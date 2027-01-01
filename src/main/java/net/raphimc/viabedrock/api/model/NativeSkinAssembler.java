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
package net.raphimc.viabedrock.api.model;

import net.pistonmaster.stackanvil.skins.SkinTransfer;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.model.SkinData;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

/** One ordered transfer per client connection. Allocate only bytes that actually arrive. */
public final class NativeSkinAssembler {

    private final SkinTransfer transfer = new SkinTransfer();

    public SkinData accept(final NativeSkinFragment fragment) {
        final byte[] data = this.transfer.accept(fragment.player(), fragment.transfer(), fragment.localPlayer(),
                fragment.totalLength(), fragment.offset(), fragment.data());
        if (data == null) {
            return null;
        }
        final ByteBuf buffer = Unpooled.wrappedBuffer(data);
        try {
            final SkinData skin = BedrockTypes.SKIN.read(buffer);
            if (buffer.isReadable()) {
                throw new IllegalArgumentException("Unexpected native skin fields");
            }
            return skin;
        } finally {
            buffer.release();
        }
    }

    public void clear() {
        this.transfer.clear();
    }

}
