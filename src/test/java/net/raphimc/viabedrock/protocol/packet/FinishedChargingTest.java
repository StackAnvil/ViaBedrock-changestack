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
import net.raphimc.viabedrock.api.model.ItemUsePrediction;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.model.entity.PlayerEntity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FinishedChargingTest {

    @Test
    void onlyTheLocalPlayerCanFinishTheCurrentInputOnSupportingClients() throws Exception {
        final var user = mock(UserConnection.class);
        final var tracker = mock(EntityTracker.class);
        final var channels = new ChannelStorage();
        final var player = mock(ClientPlayerEntity.class);
        when(player.javaId()).thenReturn(31);
        when(tracker.getEntityByRid(8L)).thenReturn(mock(PlayerEntity.class));
        when(tracker.getEntityByRid(7L)).thenReturn(player);
        when(user.get(EntityTracker.class)).thenReturn(tracker);
        when(user.get(ChannelStorage.class)).thenReturn(channels);
        final var protocol = new BedrockProtocol() {
            PacketWrapperImpl finish(final int actor) throws Exception {
                final var input = Unpooled.wrappedBuffer(new byte[]{(byte) actor, 74, 0, 0});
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
        assertTrue(protocol.finish(7).isCancelled());
        channels.addChannels(List.of(ItemUsePrediction.CHARGE_FINISHED_CHANNEL));
        assertTrue(protocol.finish(8).isCancelled());
        final var packet = protocol.finish(7);
        assertEquals(ClientboundPackets26_4.CUSTOM_PAYLOAD, packet.getPacketType());
        assertEquals(ItemUsePrediction.CHARGE_FINISHED_CHANNEL, packet.get(Types.STRING, 0));
        assertEquals(31, packet.get(Types.VAR_INT, 0));
    }

}
