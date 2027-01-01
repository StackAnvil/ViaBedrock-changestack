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

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.exception.InformativeException;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import net.raphimc.viabedrock.protocol.storage.ScriptMessageStorage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class ScriptMessagePacketTest {

    @Test
    void deliversCompleteMessagesInOrderWithoutEchoingOrCrossingConnections() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        PlayPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.SCRIPT_MESSAGE), isNull(), handler.capture());
        final var user = mock(UserConnection.class);
        when(user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class, RETURNS_DEEP_STUBS));
        final var messages = new ScriptMessageStorage(user);
        when(user.get(ScriptMessageStorage.class)).thenReturn(messages);
        final var events = new ArrayList<String>();
        messages.listen((id, value) -> {
            events.add(id);
            if (id.equals("demo:outer")) {
                messages.receive("demo:nested", "");
                return true;
            }
            return false;
        });
        final var listener = messages.listen((id, value) -> events.add(value));
        final var bytes = Unpooled.buffer();
        try {
            BedrockTypes.STRING.write(bytes, "demo:outer");
            BedrockTypes.STRING.write(bytes, "猫\0data");
            final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.SCRIPT_MESSAGE, bytes, user);
            handler.getValue().handle(packet);
            assertTrue(packet.isCancelled());
            assertFalse(bytes.isReadable());
            assertEquals(List.of("demo:outer", "猫\0data", "demo:nested"), events);
            listener.close();
            events.clear();
            new ScriptMessageStorage(mock(UserConnection.class)).receive("demo:other", "other");
            bytes.clear();
            BedrockTypes.STRING.write(bytes, "demo:partial");
            bytes.writeByte(5).writeByte(1);
            final var partial = new PacketWrapperImpl(ClientboundBedrockPackets.SCRIPT_MESSAGE, bytes, user);
            assertThrows(InformativeException.class, () -> handler.getValue().handle(partial));
            assertTrue(events.isEmpty());
            messages.receive("demo:outer", "after");
            assertEquals(List.of("demo:outer", "demo:nested"), events);
        } finally {
            bytes.release();
        }
    }

    @Test
    void sendsOnlyExplicitMessagesWithTheIdBeforeTheValue() throws Exception {
        final var user = mock(UserConnection.class);
        final var messages = new ScriptMessageStorage(user);
        final var packet = mock(PacketWrapper.class);
        try (var wrappers = mockStatic(PacketWrapper.class)) {
            wrappers.when(() -> PacketWrapper.create(ServerboundBedrockPackets.SCRIPT_MESSAGE, user)).thenReturn(packet);
            messages.receive("demo:incoming", "no response");
            wrappers.verifyNoInteractions();
            messages.send("demo:reply", "壱");
            final var order = inOrder(packet);
            order.verify(packet).write(BedrockTypes.STRING, "demo:reply");
            order.verify(packet).write(BedrockTypes.STRING, "壱");
            order.verify(packet).sendToServer(BedrockProtocol.class);
            order.verifyNoMoreInteractions();
        }
    }

}
