/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.storage;

import org.junit.jupiter.api.Test;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.api.util.PacketFactory;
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
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;

class CustomBlockPackStorageTest {

    @Test
    void ignoresOtherPackAcknowledgmentsAndCompletesOnce() {
        final List<Boolean> completed = new ArrayList<>();
        final CustomBlockPackStorage storage = new CustomBlockPackStorage(completed::add);
        final UUID id = UUID.randomUUID();
        assertFalse(storage.complete(id, true));
        storage.expect(id);
        assertFalse(storage.complete(UUID.randomUUID(), true));
        assertTrue(storage.complete(id, false));
        assertFalse(storage.complete(id, true));
        assertEquals(List.of(false), completed);
    }

    @Test
    void buffersImmutablePacketsInOrderAndLimitsAccumulation() {
        final CustomBlockPackStorage storage = new CustomBlockPackStorage(ignored -> { });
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
            wrapper.setPacketType(ClientboundPackets26_3.PLAYER_INFO_UPDATE);
            wrapper.write(Types.INT, value + 1);
        });
        final Protocol<?, ?, ?, ?> downstream = protocol(false, (state, wrapper) -> {
            assertEquals(State.PLAY, state);
            assertSame(ClientboundPackets26_3.PLAYER_INFO_UPDATE, wrapper.getPacketType());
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
                    assertEquals(ClientboundPackets26_3.PLAYER_INFO_UPDATE.getId(), Types.VAR_INT.readPrimitive(output));
                    sent.add(output.readInt());
                    assertFalse(output.isReadable());
                } finally {
                    output.release();
                }
                return null;
            }
            throw new UnsupportedOperationException(method.getName());
        });
        final CustomBlockPackStorage gate = new CustomBlockPackStorage(ignored -> { });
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

    @FunctionalInterface
    private interface Transform {

        void apply(State state, PacketWrapper wrapper) throws CancelException;

    }

}
