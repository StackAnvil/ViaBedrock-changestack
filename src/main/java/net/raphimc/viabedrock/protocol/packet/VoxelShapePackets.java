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

import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.VoxelShapeRegistry;

public final class VoxelShapePackets {

    private VoxelShapePackets() {
    }

    public static void register(final BedrockProtocol protocol) {
        final PacketHandler handler = wrapper -> {
            wrapper.cancel();
            final var input = Unpooled.wrappedBuffer(wrapper.read(Types.REMAINING_BYTES));
            try {
                wrapper.user().get(VoxelShapeRegistry.class).read(input);
            } catch (final IllegalArgumentException | IndexOutOfBoundsException | NegativeArraySizeException malformed) {
                // The registry publishes only complete snapshots. Keep the last valid shapes.
                return;
            } finally {
                input.release();
            }
        };
        protocol.registerClientboundTransition(ClientboundBedrockPackets.VOXEL_SHAPES,
                State.CONFIGURATION, handler, State.PLAY, handler);
    }

}
