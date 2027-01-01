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
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import io.netty.buffer.Unpooled;
import java.util.Map;
import net.pistonmaster.cubeconverter.resource.LanguageTable;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ChatRestrictionLevel;
import net.raphimc.viabedrock.protocol.storage.AuthData;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class ManagedChatTest {

    @Test
    void selfSignedPlayersCanUseOrdinaryChatButCannotPostToManagedChat() throws Exception {
        final var protocol = new BedrockProtocol() {
            boolean cancelled(final UserConnection user) throws Exception {
                final var input = Unpooled.buffer();
                try {
                    Types.STRING.write(input, "hello");
                    final var packet = new PacketWrapperImpl(ServerboundPackets26_3.CHAT, input, user);
                    this.serverboundMappings.mappedPacket(State.PLAY, packet.getId()).handler().handle(packet);
                    return packet.isCancelled();
                } finally {
                    input.release();
                }
            }
        };
        ChatPackets.register(protocol);
        final var user = mock(UserConnection.class);
        final var session = mock(GameSessionStorage.class, CALLS_REAL_METHODS);
        final var entities = mock(EntityTracker.class, RETURNS_DEEP_STUBS);
        final var packs = mock(ResourcePackStorage.class);
        when(packs.getTexts()).thenReturn(new LanguageTable(Map.of("chat.managedChat.signInRequired", "Sign in")));
        when(user.get(GameSessionStorage.class)).thenReturn(session);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(user.get(ResourcePackStorage.class)).thenReturn(packs);
        when(user.get(AuthData.class)).thenReturn(mock(AuthData.class));
        session.setChatRestrictionLevel(ChatRestrictionLevel.None);
        session.setSelfSigned(true);
        try (var chat = mockStatic(ChatPackets.class)) {
            assertFalse(protocol.cancelled(user));
            session.setManagedChat(true);
            assertTrue(protocol.cancelled(user));
            chat.verify(() -> ChatPackets.sendSystemChat(user, "§eSign in"));
        }
    }

}
