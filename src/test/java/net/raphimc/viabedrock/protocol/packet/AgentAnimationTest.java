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
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.api.model.NativeAgentAnimation;
import net.raphimc.viabedrock.api.model.entity.CustomEntity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.model.EntityAttribute;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AgentAnimationTest {

    @Test
    void onlyCompleteCuesReachTheCurrentAgentController() throws Exception {
        final var user = mock(UserConnection.class);
        when(user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class, RETURNS_DEEP_STUBS));
        final var tracker = mock(EntityTracker.class);
        final var channels = new ChannelStorage();
        final var agent = mock(CustomEntity.class);
        final UUID lifetime = UUID.randomUUID();
        when(tracker.nativeActorsJoined()).thenReturn(true);
        when(agent.type()).thenReturn("minecraft:agent");
        when(agent.agentSwingTicks()).thenCallRealMethod();
        final EntityAttribute[] movement = {new EntityAttribute("minecraft:movement", 0.6F, 0, 1, 0.25F, 0, 1, new EntityAttribute.Modifier[0])};
        doCallRealMethod().when(agent).updateAgentMovement(movement);
        agent.updateAgentMovement(movement);
        when(agent.nativeLifetime()).thenReturn(lifetime);
        when(tracker.getEntityByRid(7L)).thenReturn(agent);
        when(user.get(EntityTracker.class)).thenReturn(tracker);
        when(user.get(ChannelStorage.class)).thenReturn(channels);
        final var protocol = new BedrockProtocol() {
            PacketWrapperImpl cue(final int... bytes) throws Exception {
                final var input = Unpooled.buffer();
                for (int value : bytes) {
                    input.writeByte(value);
                }
                try {
                    final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.AGENT_ANIMATION, input, user);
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
        channels.addChannels(List.of(NativeAgentAnimation.CHANNEL));
        assertTrue(protocol.cue(1, 7).isCancelled());
        channels.addChannels(List.of(NativeActorMessage.DATA_CHANNEL));
        assertTrue(protocol.cue(0, 8).isCancelled());
        assertTrue(protocol.cue(0, 7, 0).isCancelled());
        assertTrue(protocol.cue(1).isCancelled());
        assertTrue(protocol.cue(2, 7).isCancelled());
        final var packet = protocol.cue(0, 7);
        assertEquals(ClientboundPackets26_4.CUSTOM_PAYLOAD, packet.getPacketType());
        assertEquals(NativeAgentAnimation.CHANNEL, packet.get(Types.STRING, 0));
        final var payload = Unpooled.buffer();
        try {
            NativeAgentAnimation.TYPE.write(payload, packet.get(NativeAgentAnimation.TYPE, 0));
            assertEquals(new NativeAgentAnimation(7, lifetime, false, 2), NativeAgentAnimation.TYPE.read(payload));
        } finally {
            payload.release();
        }
        final EntityAttribute[] limited = {new EntityAttribute("minecraft:movement", 0.6F, 0, 0.3F, 0.25F, 0, 1, new EntityAttribute.Modifier[0])};
        doCallRealMethod().when(agent).updateAgentMovement(limited);
        agent.updateAgentMovement(limited);
        assertEquals(5, protocol.cue(0, 7).get(NativeAgentAnimation.TYPE, 0).duration());
        assertEquals(30, protocol.cue(1, 7).get(NativeAgentAnimation.TYPE, 0).duration());
        when(agent.type()).thenReturn("sample:robot");
        assertTrue(protocol.cue(1, 7).isCancelled());
    }

}
