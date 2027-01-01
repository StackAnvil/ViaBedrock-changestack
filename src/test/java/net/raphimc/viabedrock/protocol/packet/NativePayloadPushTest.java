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
import com.viaversion.viaversion.api.protocol.packet.PacketType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundConfigurationPackets26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.channel.Channel;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.resourcepack.http.ConvertedResourcePackCache;
import net.raphimc.viabedrock.api.resourcepack.http.ResourcePackHttpServer;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.storage.NativeResourcePublication;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class NativePayloadPushTest {

    @Test
    void usesPlayIdOnceFinishConfigurationWasSentEvenBeforeJavaAcknowledgesIt() throws Exception {
        assertEquals(List.of(ClientboundPackets26_4.RESOURCE_PACK_PUSH), push(State.PLAY, State.CONFIGURATION));
    }

    @Test
    void usesConfigurationIdWhileConfigurationContinues() throws Exception {
        assertEquals(List.of(ClientboundConfigurationPackets26_4.RESOURCE_PACK_PUSH), push(State.CONFIGURATION, State.CONFIGURATION));
    }

    /** Returns the packet types written immediately. A deferred write could follow a later FINISH_CONFIGURATION. */
    private static List<PacketType> push(final State serverState, final State clientState) throws Exception {
        final UserConnection user = mock(UserConnection.class);
        final ProtocolInfo protocolInfo = mock(ProtocolInfo.class);
        when(protocolInfo.getServerState()).thenReturn(serverState);
        when(protocolInfo.getClientState()).thenReturn(clientState);
        when(user.getProtocolInfo()).thenReturn(protocolInfo);
        final Channel channel = mock(Channel.class);
        when(channel.isActive()).thenReturn(true);
        when(user.getChannel()).thenReturn(channel);
        final NativeResourcePublication publication = new NativeResourcePublication(null);
        when(user.get(NativeResourcePublication.class)).thenReturn(publication);
        final var pack = new ConvertedResourcePackCache.Pack(null, new byte[0], 0, "payload-hash", UUID.randomUUID(), Map.of());
        final var server = mock(ResourcePackHttpServer.class);
        when(server.getUrl()).thenReturn("http://localhost/packs");
        final List<PacketType> sent = new ArrayList<>();
        try (var via = mockStatic(ViaBedrock.class);
             var packets = mockStatic(PacketWrapper.class)) {
            via.when(ViaBedrock::getResourcePackServer).thenReturn(server);
            packets.when(() -> PacketWrapper.create(any(PacketType.class), same(user))).thenAnswer(call -> {
                final PacketType type = call.getArgument(0);
                final PacketWrapper wrapper = spy(new PacketWrapperImpl(type, null, user));
                doAnswer(ignored -> {
                    sent.add(type);
                    return null;
                }).when(wrapper).send(BedrockProtocol.class);
                doNothing().when(wrapper).scheduleSend(BedrockProtocol.class);
                return wrapper;
            });
            final var push = ResourcePackPackets.class.getDeclaredMethod("pushNativePayload", UserConnection.class,
                    NativeResourcePublication.class, ConvertedResourcePackCache.Pack.class, Throwable.class);
            push.setAccessible(true);
            push.invoke(null, user, publication, pack, null);
        }
        return sent;
    }

}
