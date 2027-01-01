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
package net.raphimc.viabedrock.protocol.storage;

import org.junit.jupiter.api.Test;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.api.protocol.ProtocolPipeline;
import com.viaversion.viaversion.api.protocol.packet.Direction;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.exception.CancelException;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class WorldPacketBufferTest {

    @Test
    void preservesResourcePackPacketOrderUntilPlayCapabilitiesPrecedeAcknowledgment() {
        final ClientAcknowledgments client = new ClientAcknowledgments();
        final ChannelStorage channels = new ChannelStorage();
        final List<Integer> received = new ArrayList<>();
        final WorldPacketBuffer resources = new WorldPacketBuffer();
        resources.queue(ClientboundBedrockPackets.ADD_ENTITY, new byte[]{1});
        resources.queue(ClientboundBedrockPackets.SPAWN_PARTICLE_EFFECT, new byte[]{2});
        final WorldPacketBuffer initialization = spy(new WorldPacketBuffer());
        doAnswer(ignored -> {
            assertNull(client.current.get());
            assertTrue(channels.hasChannel("test:particles"));
            initialization.drain((type, payload) -> received.add((int) payload[0]));
            return null;
        }).when(initialization).drain(client.user);

        initialization.awaitClient(client.user);
        resources.drain(initialization::queue);
        initialization.queue(ClientboundBedrockPackets.SPAWN_PARTICLE_EFFECT, new byte[]{3});
        assertTrue(received.isEmpty());
        assertEquals(3, initialization.packetCount());
        channels.addChannels(List.of("test:particles"));
        client.callbacks.getFirst().run();
        client.callbacks.getFirst().run();
        assertEquals(List.of(1, 2, 3), received);
        verify(initialization, times(1)).drain(client.user);
    }

    @Test
    void ignoresAcknowledgmentsForReplacedOrDisconnectedWorlds() {
        final ClientAcknowledgments client = new ClientAcknowledgments();
        final WorldPacketBuffer previous = spy(new WorldPacketBuffer());
        final WorldPacketBuffer current = spy(new WorldPacketBuffer());
        previous.awaitClient(client.user);
        current.awaitClient(client.user);
        client.callbacks.getFirst().run();
        assertSame(current, client.current.get());
        verify(previous, never()).drain(client.user);

        when(client.channel.isActive()).thenReturn(false);
        client.callbacks.getLast().run();
        assertSame(current, client.current.get());
        verify(current, never()).drain(client.user);
    }

    @Test
    void buffersImmutablePacketsInOrderAndLimitsAccumulation() {
        final WorldPacketBuffer storage = new WorldPacketBuffer();
        final byte[] bytes = new byte[]{7};
        storage.queue(ClientboundBedrockPackets.PLAYER_LIST, bytes);
        bytes[0] = 9;
        storage.queue(ClientboundBedrockPackets.PLAYER_SKIN, bytes);
        final List<Integer> received = new ArrayList<>();
        final List<ClientboundBedrockPackets> types = new ArrayList<>();
        storage.drain((type, payload) -> {
            types.add(type);
            received.add((int) payload[0]);
        });
        assertEquals(List.of(7, 9), received);
        assertEquals(List.of(ClientboundBedrockPackets.PLAYER_LIST, ClientboundBedrockPackets.PLAYER_SKIN), types);
        assertEquals(0, storage.packetCount());
        for (int i = 0; i < 10000; i++) {
            storage.queue(ClientboundBedrockPackets.SET_TIME, new byte[0]);
        }
        assertThrows(IllegalStateException.class, () -> storage.queue(ClientboundBedrockPackets.SET_TIME, new byte[0]));
    }

    @Test
    void releasingHeldStartGameFollowersProcessesPrePlayPacketsAndKeepsWorldPacketsQueuedInOrder() {
        final WorldPacketBuffer held = WorldPacketBuffer.holdingAll();
        held.queue(ClientboundBedrockPackets.AVAILABLE_COMMANDS, new byte[]{1});
        held.queue(ClientboundBedrockPackets.LEVEL_CHUNK, new byte[]{2});
        held.queue(ClientboundBedrockPackets.SYNC_WORLD_CLOCKS, new byte[]{3});
        held.queue(ClientboundBedrockPackets.SET_TIME, new byte[]{4});
        final List<Integer> processed = new ArrayList<>();

        // Replay re-enters the protocol, which returns world packets to the installed buffer.
        held.release((type, payload) -> {
            assertFalse(held.holdsAll());
            if (type == ClientboundBedrockPackets.LEVEL_CHUNK || type == ClientboundBedrockPackets.SET_TIME) {
                held.queue(type, payload);
            } else {
                processed.add((int) payload[0]);
            }
        });

        assertEquals(List.of(1, 3), processed);
        final List<Integer> world = new ArrayList<>();
        held.drain((type, payload) -> world.add((int) payload[0]));
        assertEquals(List.of(2, 4), world);
    }

    @Test
    void resumesTypedPacketsWithoutRepeatingBaseProtocolsAndKeepsCancellationSemantics() {
        final List<ClientboundBedrockPackets> handled = new ArrayList<>();
        final List<Integer> sent = new ArrayList<>();
        final Protocol<?, ?, ?, ?> base = protocol(true, (state, wrapper) -> fail("Buffered packets already passed base protocols"));
        final Protocol<?, ?, ?, ?> translator = protocol(false, (state, wrapper) -> {
            assertEquals(State.PLAY, state);
            final ClientboundBedrockPackets type = (ClientboundBedrockPackets) wrapper.getPacketType();
            handled.add(type);
            final int value = wrapper.read(Types.INT);
            if (type == ClientboundBedrockPackets.PLAYER_LIST) {
                wrapper.cancel();
                throw new CancelException();
            }
            wrapper.setPacketType(ClientboundPackets26_4.PLAYER_INFO_UPDATE);
            wrapper.write(Types.INT, value + 1);
        });
        final Protocol<?, ?, ?, ?> downstream = protocol(false, (state, wrapper) -> {
            assertEquals(State.PLAY, state);
            assertSame(ClientboundPackets26_4.PLAYER_INFO_UPDATE, wrapper.getPacketType());
            wrapper.write(Types.INT, wrapper.read(Types.INT) + 100);
        });
        final ProtocolPipeline pipeline = (ProtocolPipeline) Proxy.newProxyInstance(ProtocolPipeline.class.getClassLoader(), new Class<?>[]{ProtocolPipeline.class}, (proxy, method, arguments) -> {
            assertEquals("pipes", method.getName());
            assertSame(BedrockProtocol.class, arguments[0]);
            assertEquals(false, arguments[1]);
            assertSame(Direction.CLIENTBOUND, arguments[2]);
            return List.of(base, translator, downstream);
        });
        final ProtocolInfo info = (ProtocolInfo) Proxy.newProxyInstance(ProtocolInfo.class.getClassLoader(), new Class<?>[]{ProtocolInfo.class}, (proxy, method, arguments) -> {
            return switch (method.getName()) {
                case "getPipeline" -> pipeline;
                case "getServerState", "getClientState" -> State.CONFIGURATION;
                default -> throw new UnsupportedOperationException(method.getName());
            };
        });
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(), new Class<?>[]{UserConnection.class}, (proxy, method, arguments) -> {
            if (method.getName().equals("getProtocolInfo")) {
                return info;
            }
            if (method.getName().equals("sendRawPacket") && arguments.length == 1) {
                final ByteBuf output = (ByteBuf) arguments[0];
                try {
                    assertEquals(ClientboundPackets26_4.PLAYER_INFO_UPDATE.getId(), Types.VAR_INT.readPrimitive(output));
                    sent.add(output.readInt());
                    assertFalse(output.isReadable());
                } finally {
                    output.release();
                }
                return null;
            }
            throw new UnsupportedOperationException(method.getName());
        });
        final WorldPacketBuffer gate = new WorldPacketBuffer();
        for (ClientboundBedrockPackets type : List.of(ClientboundBedrockPackets.PLAYER_LIST, ClientboundBedrockPackets.PLAYER_SKIN, ClientboundBedrockPackets.PLAYER_SKIN)) {
            final ByteBuf payload = Unpooled.buffer();
            try {
                payload.writeInt(handled.size() + gate.packetCount());
                final byte[] bytes = new byte[payload.readableBytes()];
                payload.readBytes(bytes);
                gate.queue(type, bytes);
            } finally {
                payload.release();
            }
        }
        gate.drain((type, bytes) -> {
            final ByteBuf payload = Unpooled.wrappedBuffer(bytes);
            try {
                PacketFactory.replayClientbound(new PacketWrapperImpl(type, payload, user));
            } finally {
                payload.release();
            }
        });
        assertEquals(List.of(ClientboundBedrockPackets.PLAYER_LIST, ClientboundBedrockPackets.PLAYER_SKIN, ClientboundBedrockPackets.PLAYER_SKIN), handled);
        assertEquals(List.of(102, 103), sent);
        assertEquals(0, gate.packetCount());
    }

    @Test
    void replaysOnlyTheLastHeldMoveOfEachActorUntilAnActorSpawns() {
        final WorldPacketBuffer buffer = new WorldPacketBuffer();
        buffer.queue(ClientboundBedrockPackets.MOVE_ENTITY_ABSOLUTE, move(7, 0, 1));
        buffer.queue(ClientboundBedrockPackets.MOVE_ENTITY_ABSOLUTE, move(8, 0, 2));
        buffer.queue(ClientboundBedrockPackets.ADD_ENTITY, new byte[]{3});
        buffer.queue(ClientboundBedrockPackets.MOVE_ENTITY_ABSOLUTE, move(7, 0, 4));
        buffer.queue(ClientboundBedrockPackets.MOVE_ENTITY_ABSOLUTE, move(7, 2, 5));
        buffer.queue(ClientboundBedrockPackets.MOVE_ENTITY_ABSOLUTE, move(8, 0, 6));
        buffer.queue(ClientboundBedrockPackets.MOVE_ENTITY_ABSOLUTE, move(7, 1, 7));
        buffer.queue(ClientboundBedrockPackets.MOVE_ENTITY_ABSOLUTE, move(8, 1, 8));

        final List<Integer> replayed = new ArrayList<>();
        buffer.drain((type, payload) -> replayed.add((int) payload[payload.length - 1]));

        // The moves before the spawn stay; after it, a teleport stays and only the last move of each actor follows.
        assertEquals(List.of(1, 2, 3, 5, 7, 8), replayed);
        assertEquals(0, buffer.packetCount());
    }

    private static byte[] move(final long runtimeId, final int flags, final int marker) {
        final ByteBuf buffer = Unpooled.buffer();
        try {
            BedrockTypes.UNSIGNED_VAR_LONG.write(buffer, runtimeId);
            buffer.writeByte(flags);
            buffer.writeZero(12 + 2);
            buffer.writeByte(marker);
            final byte[] payload = new byte[buffer.readableBytes()];
            buffer.readBytes(payload);
            return payload;
        } finally {
            buffer.release();
        }
    }

    private static Protocol<?, ?, ?, ?> protocol(final boolean base, final Transform transform) {
        return (Protocol<?, ?, ?, ?>) Proxy.newProxyInstance(Protocol.class.getClassLoader(), new Class<?>[]{Protocol.class}, (proxy, method, arguments) -> {
            if (method.getName().equals("isBaseProtocol")) {
                return base;
            }
            if (method.getName().equals("transform")) {
                assertSame(Direction.CLIENTBOUND, arguments[0]);
                transform.apply((State) arguments[1], (PacketWrapper) arguments[2]);
                return null;
            }
            throw new UnsupportedOperationException(method.getName());
        });
    }

    private static final class ClientAcknowledgments {

        private final UserConnection user = mock(UserConnection.class);
        private final Channel channel = mock(Channel.class);
        private final AtomicReference<WorldPacketBuffer> current = new AtomicReference<>();
        private final List<Runnable> callbacks = new ArrayList<>();

        private ClientAcknowledgments() {
            final PacketSyncStorage sync = mock(PacketSyncStorage.class);
            when(this.user.get(PacketSyncStorage.class)).thenReturn(sync);
            when(this.user.getChannel()).thenReturn(this.channel);
            when(this.channel.isActive()).thenReturn(true);
            when(this.user.get(WorldPacketBuffer.class)).thenAnswer(ignored -> this.current.get());
            when(this.user.remove(WorldPacketBuffer.class)).thenAnswer(ignored -> this.current.getAndSet(null));
            doAnswer(invocation -> {
                this.current.set(invocation.getArgument(0));
                return null;
            }).when(this.user).put(any(WorldPacketBuffer.class));
            doAnswer(invocation -> {
                this.callbacks.add(invocation.getArgument(0));
                return null;
            }).when(sync).syncWithClient(any(Runnable.class));
        }

    }

    @FunctionalInterface
    private interface Transform {

        void apply(State state, PacketWrapper wrapper) throws CancelException;

    }

}
