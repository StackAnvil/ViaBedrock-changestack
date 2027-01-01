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
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import java.util.HexFormat;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class FeedEventPacketTest {

    @Test
    void feedMatchesTheNativeClientBytes() throws Exception {
        // A native 1.26.60.5 client eating bread as runtime actor 1353 sent 1bc90a398080a81000;
        // BDS 1.26.66.1 rejects the event without the trailing fire-at-position byte.
        final var packet = new PacketWrapperImpl(ServerboundBedrockPackets.ENTITY_EVENT, null, null);
        ClientPlayerPackets.writeFeedEvent(packet, 1353, 17104896);
        final var buffer = Unpooled.buffer();
        try {
            packet.writeToBuffer(buffer);
            assertEquals(ServerboundBedrockPackets.ENTITY_EVENT.getId(), Types.VAR_INT.readPrimitive(buffer));
            final byte[] bytes = new byte[buffer.readableBytes()];
            buffer.readBytes(bytes);
            assertEquals("c90a398080a81000", HexFormat.of().formatHex(bytes));
        } finally {
            buffer.release();
        }
    }

}
