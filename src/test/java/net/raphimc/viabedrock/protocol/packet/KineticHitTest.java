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
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.api.model.NativeKineticHit;
import net.raphimc.viabedrock.api.model.entity.PlayerEntity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class KineticHitTest {

    @Test
    void forwardsSignedTargetsOnlyWhenTheClientCanResolveTheAttacker() throws Exception {
        final var user = mock(UserConnection.class);
        final var tracker = mock(EntityTracker.class);
        final var channels = new ChannelStorage();
        final var player = mock(PlayerEntity.class);
        final UUID lifetime = UUID.randomUUID();
        when(player.nativeLifetime()).thenReturn(lifetime);
        when(tracker.getEntityByRid(7L)).thenReturn(player);
        when(user.get(EntityTracker.class)).thenReturn(tracker);
        when(user.get(ChannelStorage.class)).thenReturn(channels);
        final var protocol = new BedrockProtocol() {
            PacketWrapperImpl hit() throws Exception {
                final var input = Unpooled.wrappedBuffer(new byte[]{7, 80, 83, 0});
                try {
                    final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.ENTITY_EVENT, input, user);
                    final var mapping = this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
                    mapping.applyType(packet);
                    mapping.handler().handle(packet);
                    assertEquals(0, input.readableBytes());
                    return packet;
                } finally {
                    input.release();
                }
            }
        };
        EntityPackets.register(protocol);
        channels.addChannels(List.of(NativeKineticHit.CHANNEL));
        assertTrue(protocol.hit().isCancelled());
        channels.addChannels(List.of(NativeActorMessage.DATA_CHANNEL));
        final var packet = protocol.hit();
        assertEquals(ClientboundPackets26_4.CUSTOM_PAYLOAD, packet.getPacketType());
        assertEquals(NativeKineticHit.CHANNEL, packet.get(Types.STRING, 0));
        final var payload = Unpooled.buffer();
        try {
            NativeKineticHit.TYPE.write(payload, packet.get(NativeKineticHit.TYPE, 0));
            assertEquals(new NativeKineticHit(7, lifetime, -42), NativeKineticHit.TYPE.read(payload));
        } finally {
            payload.release();
        }
    }

}
