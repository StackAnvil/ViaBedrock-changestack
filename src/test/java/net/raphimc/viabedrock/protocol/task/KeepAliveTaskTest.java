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
package net.raphimc.viabedrock.protocol.task;

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.ViaManager;
import com.viaversion.viaversion.api.platform.providers.ViaProviders;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundConfigurationPackets26_4;
import io.netty.channel.Channel;
import io.netty.channel.EventLoop;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.provider.NettyPipelineProvider;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.Queue;
import java.util.Set;

import static org.mockito.Mockito.*;

class KeepAliveTaskTest {

    @Test
    void sendsKeepAlivesAfterProtocolAcknowledgmentAndNativeEncoderReadiness() throws Exception {
        final UserConnection user = mock(UserConnection.class, RETURNS_DEEP_STUBS);
        final Channel channel = mock(Channel.class);
        final EventLoop loop = mock(EventLoop.class);
        final ViaManager manager = mock(ViaManager.class, RETURNS_DEEP_STUBS);
        final NettyPipelineProvider pipeline = mock(NettyPipelineProvider.class);
        final ViaProviders providers = new ViaProviders();
        providers.use(NettyPipelineProvider.class, pipeline);
        when(manager.getProviders()).thenReturn(providers);
        final PacketWrapper packet = mock(PacketWrapper.class);
        final Queue<Runnable> pending = new ArrayDeque<>();
        when(user.getChannel()).thenReturn(channel);
        when(user.getProtocolInfo().protocolVersion()).thenReturn(ProtocolVersion.v1_20_2);
        when(channel.eventLoop()).thenReturn(loop);
        when(channel.isActive()).thenReturn(true);
        when(user.getProtocolInfo().getServerState()).thenReturn(State.CONFIGURATION);
        when(user.getProtocolInfo().getClientState()).thenReturn(State.PLAY);
        when(user.getProtocolInfo().getPipeline().contains(BedrockProtocol.class)).thenReturn(true);
        when(manager.getConnectionManager().getConnections()).thenReturn(Set.of(user));
        doAnswer(call -> {
            pending.add(call.getArgument(0));
            return null;
        }).when(loop).submit(any(Runnable.class));
        try (var via = mockStatic(Via.class);
             var packets = mockStatic(PacketWrapper.class)) {
            via.when(Via::getManager).thenReturn(manager);
            packets.when(() -> PacketWrapper.create(ClientboundConfigurationPackets26_4.KEEP_ALIVE, user)).thenReturn(packet);
            final KeepAliveTask task = new KeepAliveTask();
            task.run();
            pending.remove().run();
            packets.verifyNoInteractions();

            when(user.getProtocolInfo().getClientState()).thenReturn(State.CONFIGURATION);
            task.run();
            pending.remove().run();
            packets.verifyNoInteractions();

            when(pipeline.isJavaOutboundReady(user)).thenReturn(true);
            task.run();
            pending.remove().run();
            verify(packet).send(BedrockProtocol.class);

            task.run();
            when(user.getProtocolInfo().getServerState()).thenReturn(State.PLAY);
            pending.remove().run();
            verify(packet, times(1)).send(BedrockProtocol.class);
            packets.verify(() -> PacketWrapper.create(ClientboundConfigurationPackets26_4.KEEP_ALIVE, user), times(1));
            packets.verifyNoMoreInteractions();

            when(user.getProtocolInfo().protocolVersion()).thenReturn(ProtocolVersion.v1_20);
            when(user.getProtocolInfo().getServerState()).thenReturn(State.CONFIGURATION);
            when(user.getProtocolInfo().getClientState()).thenReturn(State.PLAY);
            task.run();
            pending.remove().run();
            verify(packet, times(2)).send(BedrockProtocol.class);
        }
    }

}
