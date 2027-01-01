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
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.chunk.BedrockChunk;
import net.raphimc.viabedrock.api.chunk.section.BedrockChunkSection;
import net.raphimc.viabedrock.api.chunk.section.BedrockChunkSectionImpl;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.platform.ViaBedrockPlatform;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.SubChunkPacketPayload_SubChunkRequestResult;
import net.raphimc.viabedrock.protocol.storage.BlobCache;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class DelayedChunkBlobTest {

    private final UserConnection user = mock(UserConnection.class);
    private final ChunkTracker tracker = mock(ChunkTracker.class);
    private final BlobCache cache = mock(BlobCache.class);
    private final CompletableFuture<byte[]> blob = new CompletableFuture<>();

    DelayedChunkBlobTest() {
        when(this.user.get(ChunkTracker.class)).thenReturn(this.tracker);
        when(this.user.get(BlobCache.class)).thenReturn(this.cache);
        when(this.tracker.getDimension()).thenReturn(Dimension.OVERWORLD);
    }

    private enum Change {
        NONE, COLUMN, DIMENSION
    }

    @ParameterizedTest
    @EnumSource(Change.class)
    void onlyTheOriginalColumnReceivesTheDelayedSection(final Change change) throws Exception {
        when(this.tracker.getChunk(3, -2)).thenReturn(mock(BedrockChunk.class));
        when(this.cache.getBlob(42L)).thenReturn(this.blob);
        final ByteBuf packet = Unpooled.buffer();
        packet.writeBoolean(true);
        BedrockTypes.VAR_INT.writePrimitive(packet, Dimension.OVERWORLD.ordinal());
        packet.writeIntLE(2).writeIntLE(4).writeIntLE(-2);
        BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(packet, 1);
        BedrockTypes.SUB_CHUNK_OFFSET.write(packet, new BlockPosition(1, 0, 0));
        packet.writeByte(SubChunkPacketPayload_SubChunkRequestResult.Success.getValue());
        packet.writeBoolean(false); // No inline data.
        packet.writeZero(4); // Neither height map is present.
        packet.writeBoolean(true).writeLongLE(42L);
        this.receive(ClientboundBedrockPackets.SUB_CHUNK, packet);
        verify(this.cache).getBlob(42L);

        if (change == Change.COLUMN) {
            when(this.tracker.getChunk(3, -2)).thenReturn(mock(BedrockChunk.class));
        } else if (change == Change.DIMENSION) {
            when(this.user.get(ChunkTracker.class)).thenReturn(mock(ChunkTracker.class));
        }
        this.blob.complete(new byte[]{9, 0, 4});
        verify(this.tracker, times(change == Change.NONE ? 1 : 0)).mergeSubChunk(eq(3), eq(4), eq(-2), any(), anyList());
    }

    @Test
    void copiedAndExplicitRenderHeightsPreserveFollowingSectionOffsets() throws Exception {
        final ByteBuf packet = subChunks(2);
        airSection(packet, 1);
        heightMap(packet, 16);
        packet.writeByte(4).writeBoolean(false); // AllCopied
        packet.writeBoolean(false); // No blob
        airSection(packet, 2);
        heightMap(packet, 16);
        heightMap(packet, 16);
        packet.writeBoolean(false);

        this.receive(ClientboundBedrockPackets.SUB_CHUNK, packet);
        verify(this.tracker).mergeSubChunk(eq(3), eq(4), eq(-2), any(), anyList());
        verify(this.tracker).mergeSubChunk(eq(4), eq(4), eq(-2), any(), anyList());
    }

    @Test
    void malformedRenderRowRetriesOnlyItsSectionAndPreservesTheFollowingEntry() throws Exception {
        final ByteBuf packet = subChunks(2);
        airSection(packet, 1);
        heightMap(packet, 16);
        heightMap(packet, 15);
        packet.writeBoolean(false);
        airSection(packet, 2);
        packet.writeZero(5);

        this.receive(ClientboundBedrockPackets.SUB_CHUNK, packet);
        verify(this.tracker).retrySubChunk(3, 4, -2);
        verify(this.tracker, never()).mergeSubChunk(eq(3), anyInt(), anyInt(), any(), anyList());
        verify(this.tracker).mergeSubChunk(eq(4), eq(4), eq(-2), any(), anyList());
    }

    @Test
    void truncatedRenderMapRetriesTheKnownSectionWithoutLosingAnEarlierReply() throws Exception {
        final var info = mock(ProtocolInfo.class, RETURNS_DEEP_STUBS);
        when(this.user.getProtocolInfo()).thenReturn(info);
        final ByteBuf packet = subChunks(2);
        airSection(packet, 1);
        packet.writeZero(5);
        airSection(packet, 2);
        heightMap(packet, 16);
        heightMap(packet, 16);
        packet.writerIndex(packet.writerIndex() - 1);

        this.receive(ClientboundBedrockPackets.SUB_CHUNK, packet);
        verify(this.tracker).mergeSubChunk(eq(3), eq(4), eq(-2), any(), anyList());
        verify(this.tracker).retrySubChunk(4, 4, -2);
        verify(this.tracker, never()).mergeSubChunk(eq(4), eq(4), eq(-2), any(), anyList());

        final ByteBuf replacement = subChunks(1);
        airSection(replacement, 2);
        replacement.writeZero(5);
        this.receive(ClientboundBedrockPackets.SUB_CHUNK, replacement);
        verify(this.tracker).mergeSubChunk(eq(4), eq(4), eq(-2), any(), anyList());
    }

    @Test
    void incompleteSectionRetriesWithoutPublishingAirOrLosingTheNextReply() throws Exception {
        final ByteBuf packet = subChunks(2);
        BedrockTypes.SUB_CHUNK_OFFSET.write(packet, new BlockPosition(1, 0, 0));
        packet.writeByte(SubChunkPacketPayload_SubChunkRequestResult.Success.getValue());
        packet.writeBoolean(true);
        BedrockTypes.BYTE_ARRAY.write(packet, new byte[]{9, 1, 4});
        packet.writeZero(5);
        airSection(packet, 2);
        packet.writeZero(5);

        this.receive(ClientboundBedrockPackets.SUB_CHUNK, packet);
        verify(this.tracker).retrySubChunk(3, 4, -2);
        verify(this.tracker, never()).mergeSubChunk(eq(3), eq(4), eq(-2), any(), anyList());
        verify(this.tracker).mergeSubChunk(eq(4), eq(4), eq(-2), any(), anyList());
    }

    @Test
    void primaryMapCannotCopyItself() throws Exception {
        final ByteBuf packet = subChunks(1);
        airSection(packet, 1);
        packet.writeByte(4).writeBoolean(false).writeZero(3);

        this.receive(ClientboundBedrockPackets.SUB_CHUNK, packet);
        verify(this.tracker).retrySubChunk(3, 4, -2);
        verify(this.tracker, never()).mergeSubChunk(anyInt(), anyInt(), anyInt(), any(), anyList());
    }

    private static ByteBuf subChunks(final int count) {
        final ByteBuf packet = Unpooled.buffer();
        packet.writeBoolean(false);
        BedrockTypes.VAR_INT.writePrimitive(packet, Dimension.OVERWORLD.ordinal());
        packet.writeIntLE(2).writeIntLE(4).writeIntLE(-2);
        BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(packet, count);
        return packet;
    }

    private static void airSection(final ByteBuf packet, final int x) {
        BedrockTypes.SUB_CHUNK_OFFSET.write(packet, new BlockPosition(x, 0, 0));
        packet.writeByte(SubChunkPacketPayload_SubChunkRequestResult.SuccessAllAir.getValue());
        packet.writeBoolean(false);
    }

    private static void heightMap(final ByteBuf packet, final int lastWidth) {
        packet.writeByte(1).writeBoolean(true);
        for (int z = 0; z < 16; z++) {
            final int width = z == 15 ? lastWidth : 16;
            packet.writeByte(width).writeByte(-1).writeZero(width - 2).writeByte(16);
        }
    }

    @Test
    void incompleteInlineSectionIsRequestedAgainWithoutRepeatingCompletedSections() throws Exception {
        final var sections = new BedrockChunkSection[]{new BedrockChunkSectionImpl(), new BedrockChunkSectionImpl(), new BedrockChunkSectionImpl()};
        final var chunk = new BedrockChunk(3, -2, sections);
        when(this.tracker.getMinY()).thenReturn(-64);
        when(this.tracker.getMaxY()).thenReturn(320);
        when(this.tracker.isInLoadDistance(3, -2)).thenReturn(true);
        when(this.tracker.createChunk(3, -2, 3)).thenReturn(chunk);
        when(this.tracker.handleBlockPalette(any())).thenAnswer(call -> call.getArgument(0));
        final ByteBuf packet = Unpooled.buffer();
        BedrockTypes.VAR_INT.writePrimitive(packet, 3);
        BedrockTypes.VAR_INT.writePrimitive(packet, -2);
        BedrockTypes.VAR_INT.writePrimitive(packet, Dimension.OVERWORLD.ordinal());
        BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(packet, 2);
        packet.writeBoolean(true);
        BedrockTypes.VAR_INT.writePrimitive(packet, 3);
        packet.writeBoolean(false);
        BedrockTypes.LONG_ARRAY.write(packet, new Long[0]);
        BedrockTypes.BYTE_ARRAY.write(packet, new byte[]{9, 0, -4, 9});
        packet.writeBoolean(false);

        this.receive(ClientboundBedrockPackets.LEVEL_CHUNK, packet);
        assertFalse(sections[0].hasPendingBlockUpdates());
        verify(this.tracker).requestSubChunks(3, -2, -3, -1);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void invalidCacheListLeavesTheCurrentColumnLoaded(final boolean caching) {
        when(this.tracker.isInLoadDistance(3, -2)).thenReturn(true);
        when(this.tracker.getChunk(3, -2)).thenReturn(mock(BedrockChunk.class));
        when(this.tracker.createChunk(3, -2, 0)).thenReturn(mock(BedrockChunk.class));
        final ByteBuf packet = Unpooled.buffer();
        BedrockTypes.VAR_INT.writePrimitive(packet, 3);
        BedrockTypes.VAR_INT.writePrimitive(packet, -2);
        BedrockTypes.VAR_INT.writePrimitive(packet, Dimension.OVERWORLD.ordinal());
        BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(packet, 0);
        packet.writeBoolean(false);
        packet.writeBoolean(caching);
        BedrockTypes.LONG_ARRAY.write(packet, caching ? new Long[0] : new Long[]{42L});
        BedrockTypes.BYTE_ARRAY.write(packet, new byte[0]);
        packet.writeBoolean(false);

        assertThrows(IllegalStateException.class, () -> this.receive(ClientboundBedrockPackets.LEVEL_CHUNK, packet));
        verify(this.tracker, never()).unloadChunk(any());
        verify(this.tracker, never()).createChunk(anyInt(), anyInt(), anyInt());
    }

    @Test
    void oldDimensionCannotRequestSectionsWhenItsColumnBlobArrives() throws Exception {
        final var chunk = mock(BedrockChunk.class);
        when(this.tracker.getMaxY()).thenReturn(256);
        when(this.tracker.isInLoadDistance(3, -2)).thenReturn(true);
        when(this.tracker.createChunk(3, -2, 1)).thenReturn(chunk);
        when(this.tracker.getChunk(3, -2)).thenReturn(null, chunk);
        final Long[] hashes = {42L};
        when(this.cache.getBlob(hashes)).thenReturn(this.blob);
        final ByteBuf packet = Unpooled.buffer();
        BedrockTypes.VAR_INT.writePrimitive(packet, 3);
        BedrockTypes.VAR_INT.writePrimitive(packet, -2);
        BedrockTypes.VAR_INT.writePrimitive(packet, Dimension.OVERWORLD.ordinal());
        BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(packet, 0);
        packet.writeBoolean(true);
        BedrockTypes.VAR_INT.writePrimitive(packet, 1);
        packet.writeBoolean(true);
        BedrockTypes.LONG_ARRAY.write(packet, hashes);
        BedrockTypes.BYTE_ARRAY.write(packet, new byte[0]);
        packet.writeBoolean(false);
        this.receive(ClientboundBedrockPackets.LEVEL_CHUNK, packet);
        verify(this.cache).getBlob(hashes);

        when(this.user.get(ChunkTracker.class)).thenReturn(mock(ChunkTracker.class));
        this.blob.complete(new byte[0]);
        verify(this.tracker, never()).requestSubChunks(anyInt(), anyInt(), anyInt(), anyInt());
        verify(this.tracker, never()).sendChunkInNextTick(anyInt(), anyInt());
    }

    private void receive(final ClientboundBedrockPackets type, final ByteBuf packet) throws Exception {
        try (var via = mockStatic(ViaBedrock.class)) {
            final var platform = mock(ViaBedrockPlatform.class);
            via.when(ViaBedrock::getPlatform).thenReturn(platform);
            when(platform.getLogger()).thenReturn(mock(Logger.class));
            final var protocol = mock(BedrockProtocol.class);
            WorldPackets.register(protocol);
            final var handler = ArgumentCaptor.forClass(PacketHandler.class);
            verify(protocol).registerClientbound(eq(type), isNull(), handler.capture());
            handler.getValue().handle(new PacketWrapperImpl(type, packet, this.user));
            assertFalse(packet.isReadable());
        } finally {
            packet.release();
        }
    }

}
