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
import com.viaversion.viaversion.api.minecraft.Particle;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.MolangVariables;
import net.raphimc.viabedrock.api.model.NativeParticlePlaybackMessage;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.BedrockMappingData;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class CriticalHitPacketTest {

    @Test
    void criticalHitsCarryTheRequestedCountToOneActorBoundEmitterOrStockParticles() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var protocol = mock(BedrockProtocol.class);
        EntityPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.ANIMATE), eq(ClientboundPackets26_4.ANIMATE), handler.capture());
        final var user = mock(UserConnection.class);
        final var actor = mock(Entity.class);
        final var tracker = mock(EntityTracker.class);
        final var chunks = mock(ChunkTracker.class);
        final var channels = new ChannelStorage();
        when(user.get(EntityTracker.class)).thenReturn(tracker);
        when(user.get(ChunkTracker.class)).thenReturn(chunks);
        when(user.get(ChannelStorage.class)).thenReturn(channels);
        when(chunks.getDimension()).thenReturn(Dimension.OVERWORLD);
        when(tracker.getEntityByRid(7)).thenReturn(actor);
        when(actor.javaPosition()).thenReturn(new Position3f(1, 2, 3));
        when(actor.boundingBoxDimensions()).thenReturn(new Entity.BoundingBoxDimensions(Optional.empty(), Optional.of(2F)));
        when(actor.javaId()).thenReturn(11);
        when(actor.javaUuid()).thenReturn(UUID.randomUUID());
        when(actor.uniqueId()).thenReturn(42L);

        final var field = BedrockMappingData.class.getDeclaredField("bedrockToJavaParticles");
        field.setAccessible(true);
        final Object previous = field.get(BedrockProtocol.MAPPINGS);
        try {
            final var particle = new BedrockMappingData.JavaParticle(new Particle(1), 0, 0, 0, 0, 10);
            field.set(BedrockProtocol.MAPPINGS, Map.of("minecraft:critical_hit_emitter", particle, "minecraft:magic_critical_hit_emitter", particle));
            final var stock = receive(user, handler.getValue(), 4, 55.8F);
            assertEquals(ClientboundPackets26_4.LEVEL_PARTICLES, stock.getPacketType());
            assertEquals(55, stock.get(Types.VAR_INT, 0));
            assertEquals(3D, stock.get(Types.DOUBLE, 1));
            assertTrue(receive(user, handler.getValue(), 4, 0F).isCancelled());
            channels.addChannels(List.of(NativeParticlePlaybackMessage.CHANNEL));
            final var packet = receive(user, handler.getValue(), 5, 15F);
            assertEquals(ClientboundPackets26_4.CUSTOM_PAYLOAD, packet.getPacketType());
            final var message = packet.get(NativeParticlePlaybackMessage.TYPE, 0);
            assertEquals("minecraft:magic_critical_hit_emitter", message.effect().identifier());
            assertEquals(new NativeParticlePlaybackMessage.Actor(11, actor.javaUuid()), message.actor());
            assertEquals(List.of(new MolangVariables.Member("variable.particle_count", new MolangVariables.Scalar(15F))), message.variables().entries());
            assertTrue(message.fallback().length > 0);
        } finally {
            field.set(BedrockProtocol.MAPPINGS, previous);
        }
    }

    private static PacketWrapperImpl receive(final UserConnection user, final PacketHandler handler, final int action, final float count) throws Exception {
        final var input = Unpooled.buffer();
        try {
            input.writeByte(action).writeByte(7).writeFloatLE(count).writeBoolean(false).writeByte(0);
            final var packet = new PacketWrapperImpl(ClientboundPackets26_4.ANIMATE, input, user);
            handler.handle(packet);
            assertFalse(input.isReadable());
            return packet;
        } finally {
            input.release();
        }
    }

}
