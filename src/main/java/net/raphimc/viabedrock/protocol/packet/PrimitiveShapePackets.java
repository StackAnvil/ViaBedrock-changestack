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

import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.PrimitiveShape;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.PrimitiveShapeTracker;

import java.util.List;

public final class PrimitiveShapePackets {

    private PrimitiveShapePackets() {
    }

    public static void register(final BedrockProtocol protocol) {
        protocol.registerClientbound(ClientboundBedrockPackets.PRIMITIVE_SHAPES, null, wrapper -> {
            wrapper.cancel();
            final var input = Unpooled.wrappedBuffer(wrapper.read(Types.REMAINING_BYTES));
            final List<PrimitiveShape> shapes;
            try {
                shapes = PrimitiveShape.readList(input);
            } catch (final IllegalArgumentException | IndexOutOfBoundsException malformed) {
                return;
            } finally {
                input.release();
            }
            wrapper.user().get(PrimitiveShapeTracker.class).apply(shapes);
        });
    }

}
