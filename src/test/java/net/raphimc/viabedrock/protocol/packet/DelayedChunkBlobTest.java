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

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.chunk.BedrockChunk;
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
import org.mockito.ArgumentCaptor;

import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertFalse;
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
        try {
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
