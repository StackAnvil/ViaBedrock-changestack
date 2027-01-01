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
import com.viaversion.viaversion.exception.InformativeException;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class ServerStatsTest {

    @Test
    void publishesOnlyCompleteTimingPairs() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        PlayPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.SERVER_STATS), isNull(), handler.capture());
        final var user = mock(UserConnection.class);
        when(user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class, RETURNS_DEEP_STUBS));
        final var session = mock(GameSessionStorage.class, CALLS_REAL_METHODS);
        when(user.get(GameSessionStorage.class)).thenReturn(session);
        assertNull(session.getServerStats());

        final ByteBuf bytes = Unpooled.buffer();
        try {
            bytes.writeFloatLE(14.25F).writeFloatLE(3.5F);
            final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.SERVER_STATS, bytes, user);
            handler.getValue().handle(packet);
            assertTrue(packet.isCancelled());
            assertFalse(bytes.isReadable());
            assertEquals(new GameSessionStorage.ServerStats(14.25F, 3.5F), session.getServerStats());

            bytes.writeFloatLE(28F);
            final var partial = new PacketWrapperImpl(ClientboundBedrockPackets.SERVER_STATS, bytes, user);
            assertThrows(InformativeException.class, () -> handler.getValue().handle(partial));
            assertEquals(new GameSessionStorage.ServerStats(14.25F, 3.5F), session.getServerStats());
        } finally {
            bytes.release();
        }
    }

}
