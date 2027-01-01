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
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.libs.fastutil.ints.Int2ObjectOpenHashMap;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.api.model.NativeParticlePlaybackMessage;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.model.EntityEffect;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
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
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GroundDustTest {

    @Test
    void localLandingEmitsOnceAtContactAfterMoreThanThreeAirborneBlocks() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var user = mock(UserConnection.class);
        when(user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class));
        final var chunks = mock(ChunkTracker.class);
        final var blocks = mock(BlockStateRewriter.class);
        when(user.get(ChunkTracker.class)).thenReturn(chunks);
        when(user.get(BlockStateRewriter.class)).thenReturn(blocks);
        when(user.get(ChannelStorage.class)).thenReturn(new ChannelStorage());
        when(blocks.javaId(31)).thenReturn(10);
        when(chunks.getBlockState(new BlockPosition(0, 59, 2))).thenReturn(31);
        final var player = new ClientPlayerEntity(user, 7L, UUID.randomUUID(), new PlayerAbilities(1L, (byte) 0, (byte) 0));
        player.setInitiallySpawned();
        player.entityData().put(ActorDataIds.RESERVED_053, new EntityData(53, EntityDataTypesBedrock.FLOAT, 0.6F));
        final var packet = spy(new PacketWrapperImpl(ClientboundPackets26_4.LEVEL_PARTICLES, null, user));
        doNothing().when(packet).send(BedrockProtocol.class);
        try (var mappings = new MappingOverrides();
             var packets = mockStatic(PacketWrapper.class)) {
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.LEVEL_PARTICLES, user)).thenReturn(packet);
            mappings.set("javaParticles", HashBiMap.create(Map.of("minecraft:block", 1)));
            // The centre is over air, but the right edge of the cow still overlaps a solid block.
            final var shapes = new Int2ObjectOpenHashMap<float[]>();
            shapes.put(10, new float[]{0, 0, 0, 1, 1, 1});
            mappings.set("javaCollisionBoxes", shapes);
            player.setPosition(new Position3f(0.5F, 65F, 2.5F));
            player.updatePlayerPosition(0.5, 62 - player.eyeOffset(), 2.5, (short) 0);
            player.updatePlayerPosition(0.5, 60, 2.5, (short) 1);
            player.setPosition(new Position3f(0.5F, 72F, 2.5F));
            player.updatePlayerPosition(0.5, 64, 2.5, (short) 0);
            player.setPosition(new Position3f(0.5F, 62F, 2.5F));
            player.updatePlayerPosition(0.5, 60, 2.5, (short) 1);

            player.effects().put("minecraft:slow_falling", new EntityEffect("minecraft:slow_falling", 0, 100, false, false));
            player.setPosition(new Position3f(0.5F, 72F, 2.5F));
            player.updatePlayerPosition(0.5, 61, 2.5, (short) 0);
            player.updatePlayerPosition(0.5, 60, 2.5, (short) 1);

            player.setPosition(new Position3f(0.5F, 72F, 2.5F));
            player.updatePlayerPosition(0.5, 62, 2.5, (short) 0);
            player.effects().remove("minecraft:slow_falling");
            player.updatePlayerPosition(0.5, 61, 2.5, (short) 0);
            player.updatePlayerPosition(0.5, 60, 2.5, (short) 1);
            verify(packet, never()).send(BedrockProtocol.class);

            player.setPosition(new Position3f(0.5F, 72F, 2.5F));
            player.updatePlayerPosition(0.5, 61, 2.5, (short) 0);
            assertTrue(player.updatePredictionPosition(new Position3f(0.5F, 61F, 2.5F)));
            player.updatePlayerPosition(0.5, 60, 2.5, (short) 1);
            player.updatePlayerPosition((short) 1);
            verify(packet).send(BedrockProtocol.class);
            assertEquals(60D, packet.get(Types.DOUBLE, 1), 0.0001D);

            player.setPosition(new Position3f(0.5F, 72F, 2.5F));
            player.updatePlayerPosition(0.5, 60, 2.5, (short) 0);
            final var feet = new BlockPosition(0, 60, 2);
            when(chunks.hasWater(feet)).thenReturn(true);
            final var submerged = new PacketWrapperImpl(ClientboundPackets26_4.LEVEL_PARTICLES, null, user);
            WorldEffectPackets.writeGroundDust(submerged, player);
            assertTrue(submerged.isCancelled());

            when(chunks.hasWater(feet)).thenReturn(false);
            for (final String name : List.of("minecraft:barrier", "minecraft:invisible_bedrock")) {
                when(blocks.blockState(31)).thenReturn(BlockState.fromString(name));
                final var invisible = new PacketWrapperImpl(ClientboundPackets26_4.LEVEL_PARTICLES, null, user);
                WorldEffectPackets.writeGroundDust(invisible, player);
                assertTrue(invisible.isCancelled());
            }
        }
    }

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
