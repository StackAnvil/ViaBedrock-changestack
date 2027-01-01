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

import com.google.common.collect.HashBiMap;
import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.libs.fastutil.ints.IntObjectImmutablePair;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SingleBlockUpdateTest {

    @Test
    void incompleteActorUpdatesCannotChangeBlocksOrAcknowledgePredictions() throws Exception {
        final var user = mock(UserConnection.class);
        when(user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class, RETURNS_DEEP_STUBS));
        final var tracker = mock(ChunkTracker.class);
        when(user.get(ChunkTracker.class)).thenReturn(tracker);
        final var payload = mock(PacketWrapperImpl.class);
        final var channels = mock(ChannelStorage.class);
        when(user.get(ChannelStorage.class)).thenReturn(channels);
        when(channels.hasChannel("viabedrock:block_actor_sync")).thenReturn(true);
        final var position = new BlockPosition(-3, 64, 11);
        final var protocol = new BedrockProtocol() {
            PacketWrapperImpl update(final ClientboundBedrockPackets type, final int... tail) throws Exception {
                final var input = Unpooled.buffer();
                try {
                    BedrockTypes.BLOCK_POSITION.write(input, position);
                    BedrockTypes.UNSIGNED_VAR_INT.write(input, 123);
                    BedrockTypes.UNSIGNED_VAR_INT.write(input, 3);
                    for (int value : tail) {
                        input.writeByte(value);
                    }
                    final var packet = spy(new PacketWrapperImpl(type, input, user));
                    doReturn(payload).when(packet).create(ClientboundPackets26_4.CUSTOM_PAYLOAD);
                    final var mapping = this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
                    mapping.applyType(packet);
                    mapping.handler().handle(packet);
                    return packet;
                } finally {
                    input.release();
                }
            }
        };
        WorldPackets.register(protocol);
        try (var mappings = new MappingOverrides()) {
            mappings.set("javaBlockStates", HashBiMap.create());
            final var synced = ClientboundBedrockPackets.UPDATE_BLOCK_SYNCED;
            assertTrue(protocol.update(synced, 0, 7, 0x80).isCancelled());
            assertTrue(protocol.update(synced, 0, 7, 2, 0).isCancelled());
            assertTrue(protocol.update(ClientboundBedrockPackets.UPDATE_BLOCK, 1, 0).isCancelled());
            assertTrue(protocol.update(synced, 2, 7, 1).isCancelled());
            verifyNoInteractions(tracker, payload);

            when(tracker.handleBlockChange(position, 0, 123)).thenReturn(new IntObjectImmutablePair<>(456, null));
            // A full-width unknown mode must not wrap to CREATE.
            protocol.update(synced, 0, 7, 0x81, 0x80, 0x80, 0x80, 0x10);
            verifyNoInteractions(payload);
            final var packet = protocol.update(synced, 0, 0x81, 1, 2);
            assertEquals(ClientboundPackets26_4.BLOCK_UPDATE, packet.getPacketType());
            assertEquals(position, packet.get(Types.BLOCK_POSITION1_14, 0));
            assertEquals(456, packet.get(Types.VAR_INT, 0));
            verify(payload).write(Types.BLOCK_POSITION1_14, position);
            verify(payload).write(Types.LONG, 129L);
            verify(payload).write(Types.BYTE, (byte) 2);
            verify(payload).send(BedrockProtocol.class);
            verify(tracker, times(2)).observeBlockUpdates(List.of(position));

            when(tracker.handleBlockChange(position, 1, 123)).thenReturn(new IntObjectImmutablePair<>(457, null));
            final var water = protocol.update(ClientboundBedrockPackets.UPDATE_BLOCK, 1);
            assertEquals(457, water.get(Types.VAR_INT, 0));
        }
    }

}
