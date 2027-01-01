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
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class RefreshEntitlementsTest {

    @Test
    void refreshIsAnEmptyClientboundMessage() throws Exception {
        final var type = ClientboundBedrockPackets.getPacket(305);
        assertNotNull(type);
        assertNull(ServerboundBedrockPackets.getPacket(305));
        final var protocol = mock(BedrockProtocol.class);
        PlayPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(type), isNull(), handler.capture());
        final var user = mock(UserConnection.class);
        final var session = mock(GameSessionStorage.class, CALLS_REAL_METHODS);
        when(user.get(GameSessionStorage.class)).thenReturn(session);
        final var bytes = Unpooled.buffer();
        try {
            bytes.writeByte(1);
            final var malformed = new PacketWrapperImpl(type, bytes, user);
            handler.getValue().handle(malformed);
            assertTrue(malformed.isCancelled());
            assertEquals(0, session.getEntitlementRevision());
            for (int i = 1; i <= 2; i++) {
                final var refresh = new PacketWrapperImpl(type, Unpooled.EMPTY_BUFFER, user);
                handler.getValue().handle(refresh);
                assertTrue(refresh.isCancelled());
                assertEquals(i, session.getEntitlementRevision());
            }
        } finally {
            bytes.release();
        }
    }

}
