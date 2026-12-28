/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.packet;

import com.google.common.collect.HashBiMap;
import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.libs.fastutil.ints.Int2ObjectOpenHashMap;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.api.model.NativeParticlePlaybackMessage;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GroundDustTest {

    @Test
    void airborneDescentSelectsTheSupportingBlockAndIgnoresTeleportsAndAir() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var protocol = mock(BedrockProtocol.class);
        EntityPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.ENTITY_EVENT), eq(ClientboundPackets26_4.ENTITY_EVENT), handler.capture());
        final var user = mock(UserConnection.class);
        when(user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class));
        final var tracker = new EntityTracker(user);
        final var chunks = mock(ChunkTracker.class);
        final var blocks = mock(BlockStateRewriter.class);
        final var channels = new ChannelStorage();
        when(user.get(EntityTracker.class)).thenReturn(tracker);
        when(user.get(ChunkTracker.class)).thenReturn(chunks);
        when(user.get(BlockStateRewriter.class)).thenReturn(blocks);
        when(user.get(ChannelStorage.class)).thenReturn(channels);
        when(chunks.getDimension()).thenReturn(Dimension.OVERWORLD);
        when(blocks.javaId(31)).thenReturn(10);
        final var actor = tracker.addEntity(7, 7, "minecraft:cow", EntityTypes26_4.COW);
        actor.entityData().put(ActorDataIds.RESERVED_053, new EntityData(53, EntityDataTypesBedrock.FLOAT, 0.9F));
        final var feet = new Position3f(-0.2F, 60, 2);
        actor.setPosition(feet.add(0, 9, 0));
        actor.admitSpatialUpdate(feet.add(0, 5, 0), (short) 2, 0);
        actor.setPosition(feet.add(0, 5, 0));
        assertTrue(dust(user, handler.getValue()).isCancelled());
        actor.admitSpatialUpdate(feet, (short) 0, 0);
        actor.setPosition(feet);
        assertTrue(dust(user, handler.getValue()).isCancelled());
        when(chunks.getBlockState(new BlockPosition(0, 59, 2))).thenReturn(31);
        try (var mappings = new MappingOverrides()) {
            mappings.set("javaParticles", HashBiMap.create(Map.of("minecraft:block", 1)));
            // The centre is over air, but the right edge of the cow still overlaps a solid block.
            final var shapes = new Int2ObjectOpenHashMap<float[]>();
            shapes.put(10, new float[]{0, 0, 0, 1, 1, 1});
            mappings.set("javaCollisionBoxes", shapes);
            final var packet = dust(user, handler.getValue());
            assertEquals(ClientboundPackets26_4.LEVEL_PARTICLES, packet.getPacketType());
            assertEquals(34, packet.get(Types.VAR_INT, 0));
            channels.addChannels(List.of(NativeParticlePlaybackMessage.CHANNEL));
            final var message = dust(user, handler.getValue()).get(NativeParticlePlaybackMessage.TYPE, 0);
            assertEquals(feet, message.origin());
            assertEquals("minecraft:block_destruct", message.effect().identifier());
            assertEquals(4, message.variables().entries().size());
            assertTrue(message.fallback().length > 0);
            shapes.put(10, new float[]{0, 0, 0, 1, 0.5F, 1});
            assertTrue(dust(user, handler.getValue()).isCancelled());
            shapes.put(10, new float[]{0, 0, 0, 1, 1, 1});
            actor.admitSpatialUpdate(feet, (short) 1, 0);
            assertTrue(dust(user, handler.getValue()).isCancelled());
        }
    }

    private static PacketWrapperImpl dust(final UserConnection user, final PacketHandler handler) throws Exception {
        final var input = Unpooled.wrappedBuffer(new byte[]{7, 38, 0, 0});
        try {
            final var packet = new PacketWrapperImpl(ClientboundPackets26_4.ENTITY_EVENT, input, user);
            handler.handle(packet);
            assertFalse(input.isReadable());
            return packet;
        } finally {
            input.release();
        }
    }

}
