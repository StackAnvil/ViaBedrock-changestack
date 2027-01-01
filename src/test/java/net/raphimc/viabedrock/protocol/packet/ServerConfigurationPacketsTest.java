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
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class ServerConfigurationPacketsTest {

    private final UserConnection user = mock(UserConnection.class);
    private final GameSessionStorage session = mock(GameSessionStorage.class, CALLS_REAL_METHODS);

    @Test
    void updatesAndClearsJoinOverridesIndependently() throws Exception {
        final ByteBuf join = Unpooled.buffer();
        try {
            join.writeBoolean(true).writeBoolean(false).writeBoolean(true);
            BedrockTypes.STRING.write(join, "a");
            BedrockTypes.STRING.write(join, "First");
            join.writeBoolean(true).writeBoolean(true);
            BedrockTypes.STRING.write(join, "hub");
            join.writeBoolean(true).writeBoolean(true).writeByte(77);
            JoinPackets.readServerConfiguration(new PacketWrapperImpl(ClientboundBedrockPackets.START_GAME, join, this.user), this.session);
            assertEquals(77, join.readByte());
            assertEquals(new GameSessionStorage.StoreEntry("a", "First"), this.session.getStoreEntry());
            assertEquals("hub", this.session.getRichPresenceId());
        } finally {
            join.release();
        }
        this.apply(346, 1, 1, 'b', 1, 'B');
        assertEquals(new GameSessionStorage.StoreEntry("b", "B"), this.session.getStoreEntry());
        assertEquals("hub", this.session.getRichPresenceId());
        this.apply(347, 1, 1, 1, 'x');
        this.apply(346, 0);
        assertNull(this.session.getStoreEntry());
        assertEquals("x", this.session.getRichPresenceId());
        this.apply(347, 1, 0);
        assertNull(this.session.getRichPresenceId());
        this.apply(347, 1, 1, 1, 'y');
        this.apply(347, 1, 1, 0);
        assertNull(this.session.getRichPresenceId());
        this.apply(347, 1, 1, 1, 'z');
        this.apply(347, 0);
        assertNull(this.session.getRichPresenceId());
    }

    @Test
    void rejectsIncompleteOrTrailingUpdatesWithoutReplacingPreviousValues() throws Exception {
        this.apply(346, 1, 1, 'a', 1, 'A');
        this.apply(347, 1, 1, 1, 'b');
        this.apply(346, 0, 1);
        this.apply(347, 0, 1);
        assertThrows(Exception.class, () -> this.apply(346, 1, 1, 'c', 1));
        final int[] oversized = new int[54];
        oversized[0] = oversized[1] = 1;
        oversized[2] = 51;
        assertThrows(IllegalArgumentException.class, () -> this.apply(347, oversized));
        assertEquals(new GameSessionStorage.StoreEntry("a", "A"), this.session.getStoreEntry());
        assertEquals("b", this.session.getRichPresenceId());
    }

    @Test
    void joiningWithoutConfigurationDropsBothPreviousOverrides() throws Exception {
        this.apply(346, 1, 1, 'a', 1, 'A');
        this.apply(347, 1, 1, 1, 'x');
        final ByteBuf join = Unpooled.buffer().writeBoolean(false);
        try {
            JoinPackets.readServerConfiguration(new PacketWrapperImpl(ClientboundBedrockPackets.START_GAME, join, this.user), this.session);
            assertNull(this.session.getStoreEntry());
            assertNull(this.session.getRichPresenceId());
        } finally {
            join.release();
        }
    }

    private void apply(final int id, final int... fields) throws Exception {
        final var type = ClientboundBedrockPackets.getPacket(id);
        final var protocol = mock(BedrockProtocol.class);
        ServerConfigurationPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(type), isNull(), handler.capture());
        when(this.user.get(GameSessionStorage.class)).thenReturn(this.session);
        final ByteBuf bytes = Unpooled.buffer();
        try {
            for (int field : fields) {
                bytes.writeByte(field);
            }
            final var packet = new PacketWrapperImpl(type, bytes, this.user);
            handler.getValue().handle(packet);
            assertTrue(packet.isCancelled());
        } finally {
            bytes.release();
        }
    }

}
