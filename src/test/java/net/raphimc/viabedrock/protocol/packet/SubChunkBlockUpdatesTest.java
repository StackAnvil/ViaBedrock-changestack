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
import com.viaversion.viaversion.api.minecraft.BlockChangeRecord;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.blockentity.BlockEntity;
import com.viaversion.viaversion.api.minecraft.chunks.PaletteType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.libs.fastutil.ints.IntObjectImmutablePair;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.api.chunk.datapalette.BedrockDataPalette;
import net.raphimc.viabedrock.api.chunk.section.BedrockChunkSectionImpl;
import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.model.BlockChangeEntry;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SubChunkBlockUpdatesTest {

    private static PacketHandler handler() {
        final var protocol = mock(BedrockProtocol.class);
        WorldPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.UPDATE_SUB_CHUNK_BLOCKS), isNull(), handler.capture());
        return handler.getValue();
    }

    @Test
    void rejectsTruncatedExtraLayerOrTrailingDataBeforeApplyingEitherLayer() throws Exception {
        final var handler = handler();
        final var user = mock(UserConnection.class);
        when(user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class, RETURNS_DEEP_STUBS));
        final var tracker = mock(ChunkTracker.class);
        when(user.get(ChunkTracker.class)).thenReturn(tracker);
        final var pos = new BlockPosition(-3, 64, 12);
        final var input = Unpooled.buffer();
        try (var mappings = new MappingOverrides()) {
            mappings.set("javaBlockStates", HashBiMap.create());
            BedrockTypes.BLOCK_POSITION.write(input, pos);
            BedrockTypes.BLOCK_CHANGE_ENTRY_ARRAY.write(input, new BlockChangeEntry[]{new BlockChangeEntry(pos, 5, 3, 42, 1)});
            BedrockTypes.BLOCK_CHANGE_ENTRY_ARRAY.write(input, new BlockChangeEntry[]{new BlockChangeEntry(pos, 7, 3, 42, 2)});
            final int size = input.readableBytes();
            input.writeByte(1);
            for (int length : new int[]{size + 1, size - 1}) {
                handler.handle(new PacketWrapperImpl(ClientboundBedrockPackets.UPDATE_SUB_CHUNK_BLOCKS, input.slice(0, length), user));
                verifyNoInteractions(tracker);
            }

            handler.handle(new PacketWrapperImpl(ClientboundBedrockPackets.UPDATE_SUB_CHUNK_BLOCKS, input.slice(0, size), user));
            final var order = inOrder(tracker);
            order.verify(tracker).handleBlockChange(pos, 1, 7);
            order.verify(tracker).handleBlockChange(pos, 0, 5);
        } finally {
            input.release();
        }
    }

    @Test
    void upperDoorSentFirstUsesTheLowerHalfFromTheSameBatch() throws Exception {
        final var user = mock(UserConnection.class);
        final var tracker = mock(ChunkTracker.class);
        final var input = mock(PacketWrapper.class);
        final var output = mock(PacketWrapper.class);
        when(input.user()).thenReturn(user);
        when(input.read(Types.REMAINING_BYTES)).thenReturn(new byte[0]);
        when(user.get(ChunkTracker.class)).thenReturn(tracker);
        when(tracker.user()).thenReturn(user);
        when(input.create(ClientboundPackets26_4.SECTION_BLOCKS_UPDATE)).thenReturn(output);

        final var top = new BlockPosition(2, 65, 3);
        final var bottom = new BlockPosition(2, 64, 3);
        final var upper = BlockState.fromString("minecraft:oak_door[facing=north,half=upper,hinge=left,open=false,powered=false]");
        final var lower = upper.withProperty("half", "lower").withProperty("open", "true");
        final var section = new BedrockChunkSectionImpl();
        final var palette = new BedrockDataPalette();
        palette.addId(7);
        section.addPalette(PaletteType.BLOCKS, palette);
        when(tracker.getChunkSection(top)).thenReturn(section);
        when(tracker.getChunkSection(bottom)).thenReturn(section);
        when(tracker.getJavaBlockState(section, 2, 1, 3)).thenReturn(10);
        when(tracker.getJavaBlockState(section, 2, 0, 3)).thenReturn(11);
        when(tracker.getJavaBlockState(top)).thenCallRealMethod();
        when(tracker.isConnectedBlock(top)).thenCallRealMethod();
        when(tracker.handleBlockChange(top, 0, 7)).thenReturn(new IntObjectImmutablePair<>(10, null));
        when(tracker.handleBlockChange(bottom, 0, 8)).thenReturn(new IntObjectImmutablePair<>(11, null));
        final BlockChangeEntry[] primary = {new BlockChangeEntry(top, 7, 3, -1, 0), new BlockChangeEntry(bottom, 8, 3, -1, 0)};
        when(input.read(BedrockTypes.BLOCK_CHANGE_ENTRY_ARRAY)).thenReturn(primary, new BlockChangeEntry[0]);
        try (var mappings = new MappingOverrides()) {
            mappings.set("javaBlockStates", HashBiMap.create(Map.of(upper, 10, lower, 11, upper.withProperty("open", "true"), 12)));
            handler().handle(input);
        }
        final var records = ArgumentCaptor.forClass(BlockChangeRecord[].class);
        verify(output).write(eq(Types.VAR_LONG_BLOCK_CHANGE_ARRAY), records.capture());
        assertEquals(2, records.getValue().length);
        for (final BlockChangeRecord change : records.getValue()) {
            assertEquals(change.getSectionY() == 1 ? 12 : 11, change.getBlockId());
        }
    }

    @Test
    void publishesActorChangesInOrderBeforeTheFinalSectionEvenWhenTheActorHasNotSpawned() throws Exception {
        final var user = mock(UserConnection.class);
        final var tracker = mock(ChunkTracker.class);
        final var channels = mock(ChannelStorage.class);
        final var input = mock(PacketWrapper.class);
        final var section = mock(PacketWrapper.class);
        final var create = mock(PacketWrapper.class);
        final var destroy = mock(PacketWrapper.class);
        when(input.user()).thenReturn(user);
        when(input.read(Types.REMAINING_BYTES)).thenReturn(new byte[0]);
        when(user.get(ChunkTracker.class)).thenReturn(tracker);
        when(user.get(ChannelStorage.class)).thenReturn(channels);
        when(channels.hasChannel("viabedrock:block_actor_sync")).thenReturn(true);
        when(input.create(ClientboundPackets26_4.SECTION_BLOCKS_UPDATE)).thenReturn(section);
        when(input.create(ClientboundPackets26_4.CUSTOM_PAYLOAD)).thenReturn(create, destroy);
        final var pos = new BlockPosition(-17, -31, 32);
        final long actor = -4294967286L;
        final BlockChangeEntry[] primary = {
            new BlockChangeEntry(pos, 5, 3, actor, 1),
            new BlockChangeEntry(pos, 6, 3, actor, 2),
            new BlockChangeEntry(pos, 7, 3, -1, 1),
            new BlockChangeEntry(pos, 8, 7, actor, 1),
            new BlockChangeEntry(pos, 9, 3, actor, 3)
        };
        when(input.read(BedrockTypes.BLOCK_CHANGE_ENTRY_ARRAY)).thenReturn(primary, new BlockChangeEntry[]{new BlockChangeEntry(pos, 7, 3, actor, 1)});
        for (final BlockChangeEntry entry : primary) {
            when(tracker.handleBlockChange(pos, 0, entry.blockState())).thenReturn(new IntObjectImmutablePair<>(12, null));
        }
        when(tracker.handleBlockChange(pos, 1, 7)).thenReturn(new IntObjectImmutablePair<>(13, null));
        try (var mappings = new MappingOverrides()) {
            mappings.set("javaBlockStates", HashBiMap.create());
            handler().handle(input);
        }
        final var order = inOrder(create, destroy, section);
        order.verify(create).write(Types.STRING, "viabedrock:block_actor_sync");
        order.verify(create).write(Types.BLOCK_POSITION1_14, pos);
        order.verify(create).write(Types.LONG, actor);
        order.verify(create).write(Types.BYTE, (byte) 1);
        order.verify(create).send(BedrockProtocol.class);
        order.verify(destroy).write(Types.LONG, actor);
        order.verify(destroy).write(Types.BYTE, (byte) 2);
        order.verify(destroy).send(BedrockProtocol.class);
        order.verify(section).send(BedrockProtocol.class);
        verify(destroy).send(BedrockProtocol.class);
    }

    @Test
    void publishesOneFinalSectionChangeAfterTemporaryBlockEntity() throws Exception {
        final var user = mock(UserConnection.class);
        final var tracker = mock(ChunkTracker.class);
        final var input = mock(PacketWrapper.class);
        final var output = mock(PacketWrapper.class);
        when(input.user()).thenReturn(user);
        when(input.read(Types.REMAINING_BYTES)).thenReturn(new byte[0]);
        when(user.get(ChunkTracker.class)).thenReturn(tracker);
        when(input.create(ClientboundPackets26_4.SECTION_BLOCKS_UPDATE)).thenReturn(output);
        final BlockPosition pos = new BlockPosition(-17, -31, 32);
        final BlockChangeEntry[] primary = {new BlockChangeEntry(pos, 5, 3, -1, 0), new BlockChangeEntry(pos, 6, 3, -1, 0)};
        final BlockChangeEntry[] extra = {new BlockChangeEntry(pos, 7, 3, -1, 0)};
        when(input.read(BedrockTypes.BLOCK_CHANGE_ENTRY_ARRAY)).thenReturn(primary, extra);
        when(tracker.handleBlockChange(pos, 1, 7)).thenReturn(new IntObjectImmutablePair<>(12, null));
        when(tracker.handleBlockChange(pos, 0, 5)).thenReturn(new IntObjectImmutablePair<>(13, mock(BlockEntity.class)));
        when(tracker.handleBlockChange(pos, 0, 6)).thenReturn(new IntObjectImmutablePair<>(14, null));

        try (var mappings = new MappingOverrides();
             var packets = mockStatic(PacketFactory.class)) {
            mappings.set("javaBlockStates", HashBiMap.create());
            handler().handle(input);
            packets.verifyNoInteractions();
        }
        final var order = inOrder(tracker);
        order.verify(tracker).handleBlockChange(pos, 1, 7);
        order.verify(tracker).handleBlockChange(pos, 0, 5);
        order.verify(tracker).handleBlockChange(pos, 0, 6);
        final var records = ArgumentCaptor.forClass(BlockChangeRecord[].class);
        verify(output).write(eq(Types.VAR_LONG_BLOCK_CHANGE_ARRAY), records.capture());
        verify(output).send(BedrockProtocol.class);
        assertEquals(1, records.getValue().length);
        final BlockChangeRecord change = records.getValue()[0];
        assertEquals(14, change.getBlockId());
        assertEquals(15, change.getSectionX());
        assertEquals(1, change.getSectionY());
        assertEquals(0, change.getSectionZ());
    }

}
