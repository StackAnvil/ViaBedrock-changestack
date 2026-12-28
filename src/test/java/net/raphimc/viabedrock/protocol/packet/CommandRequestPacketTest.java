/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.storage.CommandsStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class CommandRequestPacketTest {

    @Test
    void commandRequestsUseTheRetailVersionAndPlayerOrigin() throws Exception {
        final var commands = mock(CommandsStorage.class);
        final var user = mock(UserConnection.class);
        when(user.get(CommandsStorage.class)).thenReturn(commands);
        when(commands.execute("/list")).thenReturn(CommandsStorage.RESULT_ALLOW_SEND);
        final var protocol = new TestProtocol();
        for (final var type : new ServerboundPackets26_3[]{ServerboundPackets26_3.CHAT_COMMAND, ServerboundPackets26_3.CHAT_COMMAND_SIGNED}) {
            final var input = Unpooled.buffer();
            final var output = Unpooled.buffer();
            try {
                Types.STRING.write(input, "list");
                if (type == ServerboundPackets26_3.CHAT_COMMAND_SIGNED) {
                    input.writeLong(123).writeLong(456).writeZero(6);
                }
                final var packet = new PacketWrapperImpl(type, input, user);
                protocol.translate(packet);
                assertFalse(packet.isCancelled());
                packet.writeToBuffer(output);
                assertEquals(77, Types.VAR_INT.readPrimitive(output));
                assertEquals("/list", BedrockTypes.STRING.read(output));
                assertEquals("player", BedrockTypes.STRING.read(output));
                output.skipBytes(16); // Each request has a fresh origin UUID.
                assertEquals("", BedrockTypes.STRING.read(output));
                assertEquals(0, output.readLongLE());
                assertFalse(output.readBoolean());
                assertEquals("sameactorblockreplacementretainsitemsfix", BedrockTypes.STRING.read(output));
                assertFalse(output.isReadable());
            } finally {
                input.release();
                output.release();
            }
        }
    }

    private static final class TestProtocol extends BedrockProtocol {

        private TestProtocol() {
            ChatPackets.register(this);
        }

        private void translate(final PacketWrapperImpl packet) throws Exception {
            final var mapping = this.serverboundMappings.mappedPacket(State.PLAY, packet.getId());
            mapping.applyType(packet);
            mapping.handler().handle(packet);
        }
    }

}
