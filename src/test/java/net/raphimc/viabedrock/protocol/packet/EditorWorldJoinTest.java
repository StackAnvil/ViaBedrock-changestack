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
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundConfigurationPackets26_4;
import io.netty.buffer.Unpooled;
import net.pistonmaster.cubeconverter.resource.LanguageTable;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class EditorWorldJoinTest {

    @Test
    void editorProjectSendsTheTranslatedReasonWithoutInstallingTheRejectedWorld() throws Exception {
        final var user = mock(UserConnection.class);
        final var info = mock(ProtocolInfo.class);
        when(user.getProtocolInfo()).thenReturn(info);
        when(info.getServerState()).thenReturn(State.CONFIGURATION);
        final var session = mock(GameSessionStorage.class);
        when(user.get(GameSessionStorage.class)).thenReturn(session);
        when(user.remove(JoinPackets.PendingStructures.class)).thenReturn(new JoinPackets.PendingStructures(null));
        final var packs = mock(ResourcePackStorage.class);
        final var texts = mock(LanguageTable.class);
        when(user.get(ResourcePackStorage.class)).thenReturn(packs);
        when(packs.getTexts()).thenReturn(texts);
        when(texts.get("disconnectionScreen.editor.mismatchEditorWorld")).thenReturn("Editor project rejected");
        final var disconnect = spy(new PacketWrapperImpl(ClientboundConfigurationPackets26_4.DISCONNECT, null, user));
        doNothing().when(disconnect).send(BedrockProtocol.class);
        final var protocol = new TestProtocol();
        final var input = Unpooled.buffer();
        try (var packets = mockStatic(PacketWrapper.class)) {
            packets.when(() -> PacketWrapper.create(ClientboundConfigurationPackets26_4.DISCONNECT, user)).thenReturn(disconnect);
            input.writeZero(3 + 20); // Entity ids, game type, position and rotation
            input.writeZero(8 + 2 + 1); // Seed, biome type and empty biome name
            input.writeZero(4); // Overworld, generator, game type and hardcore
            BedrockTypes.VAR_INT.write(input, 3); // Difficulty
            input.writeZero(4); // Spawn and achievements flag
            BedrockTypes.VAR_INT.write(input, 1); // Editor project
            final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.START_GAME, input, user);
            protocol.startGame(packet);
            assertTrue(packet.isCancelled());
            verify(disconnect).send(BedrockProtocol.class);
            assertEquals(TextUtil.stringToNbt("Editor project rejected"), disconnect.get(Types.TAG, 0));
            verifyNoInteractions(session);
            verify(user, never()).put(any());
        } finally {
            input.release();
        }
    }

    private static final class TestProtocol extends BedrockProtocol {
        private TestProtocol() {
            JoinPackets.register(this);
        }

        private void startGame(final PacketWrapper packet) throws Exception {
            this.clientboundMappings.mappedPacket(packet.getPacketType().state(), packet.getId()).handler().handle(packet);
        }
    }

}
