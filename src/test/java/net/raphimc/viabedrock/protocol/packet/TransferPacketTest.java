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

import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.TransferScreenOptions;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class TransferPacketTest {

    @Test
    void onlyCompleteTransfersCanReplaceTheConnection() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        PlayPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.TRANSFER),
                eq(ClientboundPackets26_4.TRANSFER), handler.capture());
        final var user = mock(UserConnection.class);
        when(user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class, RETURNS_DEEP_STUBS));
        final var data = Unpooled.buffer();
        try {
            BedrockTypes.STRING.write(data, "example.invalid");
            data.writeShortLE(49152);
            data.writeBoolean(false); // reload
            data.writeBoolean(false); // gatherings
            data.writeBoolean(true); // transfer screen
            data.writeBoolean(true);
            BedrockTypes.STRING.write(data, "Moving");
            data.writeBoolean(false); // body
            data.writeBoolean(false); // title visibility
            data.writeBoolean(false); // body visibility
            data.writeBoolean(false); // cancel label
            data.writeBoolean(true).writeBoolean(false); // hide cancel button
            data.writeBoolean(true).writeFloatLE(1.5F);
            final int length = data.readableBytes();
            data.writeByte(0);

            for (int size : new int[]{length + 1, length - 1, 1}) {
                final var malformed = new PacketWrapperImpl(85, data.slice(0, size), user);
                handler.getValue().handle(malformed);
                assertTrue(malformed.isCancelled());
            }
            verify(user, never()).put(any(TransferScreenOptions.class));
            final var valid = new PacketWrapperImpl(85, data.slice(0, length), user);
            handler.getValue().handle(valid);
            assertFalse(valid.isCancelled());
            assertEquals("example.invalid", valid.get(Types.STRING, 0));
            assertEquals(49152, valid.get(Types.VAR_INT, 0));
            assertEquals(0, valid.get(Types.VAR_INT, 1));
            verify(user).put(new TransferScreenOptions("example.invalid", 49152, "Moving", null, null, null, null, false, 1.5F));

            data.clear();
            BedrockTypes.STRING.write(data, "example.invalid");
            data.writeShortLE(49152).writeZero(3);
            final var plain = new PacketWrapperImpl(85, data, user);
            handler.getValue().handle(plain);
            assertFalse(plain.isCancelled());
            verify(user).remove(TransferScreenOptions.class);
        } finally {
            data.release();
        }
    }

}
