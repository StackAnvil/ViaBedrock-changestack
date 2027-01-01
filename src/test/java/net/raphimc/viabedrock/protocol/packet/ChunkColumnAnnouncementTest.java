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

import com.vdurmont.semver4j.Semver;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.ViaManager;
import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.chunks.PaletteType;
import com.viaversion.viaversion.api.protocol.ProtocolManager;
import com.viaversion.viaversion.api.protocol.ProtocolPipeline;
import com.viaversion.viaversion.api.protocol.packet.PacketType;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.buffer.UnpooledByteBufAllocator;
import io.netty.channel.Channel;
import net.raphimc.viabedrock.ViaManagerOverride;
import net.raphimc.viabedrock.api.chunk.BedrockChunk;
import net.raphimc.viabedrock.api.chunk.datapalette.BedrockDataPalette;
import net.raphimc.viabedrock.api.chunk.section.BedrockChunkSection;
import net.raphimc.viabedrock.api.chunk.section.BedrockChunkSectionImpl;
import net.raphimc.viabedrock.api.model.ChunkColumnState;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import net.raphimc.viabedrock.protocol.storage.BlobCache;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class ChunkColumnAnnouncementTest {

    private static final int CHUNK_X = 937;
    private static final int CHUNK_Z = -938;

    @Test
    void extendsEachSurfaceBiomeAboveTheLastExplicitSection() throws Exception {
        final var fixture = new Fixture(true);
        final var surface = new BedrockDataPalette();
        surface.addId(29);
        surface.setIdAt(4, 15, 8, 7);
        surface.setIdAt(5, 7, 8, 7);
        fixture.levelChunk(9, surface);
        final var sections = fixture.tracker.getChunk(CHUNK_X, CHUNK_Z).getSections();
        assertEquals(29, sections[8].palette(PaletteType.BIOMES).idAt(4, 7, 8));
        assertEquals(7, sections[9].palette(PaletteType.BIOMES).idAt(4, 0, 8));
        assertEquals(7, sections[11].palette(PaletteType.BIOMES).idAt(4, 7, 8));
        assertEquals(29, sections[11].palette(PaletteType.BIOMES).idAt(5, 7, 8));
    }

    @Test
    void delayedBiomeBlobPrecedesBorderColumnsAndTheInlineBlockEntity() throws Exception {
        final var fixture = new Fixture(true);
        final var cache = mock(BlobCache.class);
        fixture.storage.put(BlobCache.class, cache);
        final var biome = new CompletableFuture<byte[]>();
        final Long[] hashes = {42L};
        when(cache.getBlob(hashes)).thenReturn(biome);

        final var chest = new CompoundTag();
        chest.putString("id", "Chest");
        chest.putInt("x", CHUNK_X * 16 + 2);
        chest.putInt("y", 71);
        chest.putInt("z", CHUNK_Z * 16 + 4);
        final ByteBuf tail = Unpooled.buffer();
        try {
            tail.writeByte(128);
            for (int i = 0; i < 128; i++) {
                tail.writeByte(i);
            }
            BedrockTypes.NETWORK_TAG.write(tail, chest);
            fixture.levelChunk(9, hashes, tail, true);
        } finally {
            tail.release();
        }

        verify(fixture.tracker, never()).sendChunkInNextTick(CHUNK_X, CHUNK_Z);
        final ByteBuf data = Unpooled.buffer();
        try {
            data.writeByte(1);
            BedrockTypes.VAR_INT.writePrimitive(data, 29);
            for (int i = 1; i < 24; i++) {
                data.writeByte(255);
            }
            final byte[] bytes = new byte[data.readableBytes()];
            data.readBytes(bytes);
            biome.complete(bytes);
        } finally {
            data.release();
        }
        verify(fixture.tracker).sendChunkInNextTick(CHUNK_X, CHUNK_Z);
        final var chunk = fixture.tracker.getChunk(CHUNK_X, CHUNK_Z);
        assertEquals(29, chunk.getSections()[23].palette(PaletteType.BIOMES).idAt(2, 15, 4));
        assertEquals(1, chunk.blockEntities().size());
        assertEquals(chest, chunk.blockEntities().getFirst().tag());
    }

    @Test
    void announcesRequestModeColumnBeforeItsSubchunksArrive() throws Exception {
        final var fixture = new Fixture(true);
        // BDS 1.26.66.1 after /tp 15000 300 -15000: a column without inline sections and a request limit of 9.
        fixture.levelChunk(9);
        verify(fixture.tracker).requestSubChunks(CHUNK_X, CHUNK_Z, -4, 5);
        assertEquals(List.of(new ChunkColumnState(CHUNK_X, CHUNK_Z, true)), fixture.announcements());
    }

    @Test
    void sendsNoAnnouncementToClientWithoutTheChannel() throws Exception {
        final var fixture = new Fixture(false);
        fixture.levelChunk(9);
        assertTrue(fixture.sent.isEmpty());
    }

    @Test
    void rejectsAnotherRevision() {
        final ByteBuf buffer = Unpooled.buffer();
        try {
            ChunkColumnState.TYPE.write(buffer, new ChunkColumnState(CHUNK_X, CHUNK_Z, false));
            buffer.setByte(0, 2);
            assertThrows(IllegalArgumentException.class, () -> ChunkColumnState.TYPE.read(buffer));
        } finally {
            buffer.release();
        }
    }

    private static final class Fixture {
        private final Map<Class<?>, Object> storage = new HashMap<>();
        private final List<byte[]> sent = new ArrayList<>();
        private final ChunkTracker tracker = mock(ChunkTracker.class);
        private final UserConnection user;

        private Fixture(final boolean registered) {
            final ProtocolPipeline pipeline = (ProtocolPipeline) Proxy.newProxyInstance(ProtocolPipeline.class.getClassLoader(),
                    new Class<?>[]{ProtocolPipeline.class}, (proxy, method, args) -> List.of());
            final ProtocolInfo info = (ProtocolInfo) Proxy.newProxyInstance(ProtocolInfo.class.getClassLoader(),
                    new Class<?>[]{ProtocolInfo.class}, (proxy, method, args) -> switch (method.getName()) {
                        case "getPipeline" -> pipeline;
                        case "getServerState", "getClientState", "getState" -> State.PLAY;
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
            final Channel channel = (Channel) Proxy.newProxyInstance(Channel.class.getClassLoader(),
                    new Class<?>[]{Channel.class}, (proxy, method, args) -> UnpooledByteBufAllocator.DEFAULT);
            this.user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                    new Class<?>[]{UserConnection.class}, (proxy, method, args) -> switch (method.getName()) {
                        case "get" -> this.storage.get(args[0]);
                        case "getProtocolInfo" -> info;
                        case "getChannel" -> channel;
                        case "sendRawPacket" -> {
                            final ByteBuf buffer = (ByteBuf) args[0];
                            try {
                                final byte[] bytes = new byte[buffer.readableBytes()];
                                buffer.readBytes(bytes);
                                this.sent.add(bytes);
                            } finally {
                                buffer.release();
                            }
                            yield null;
                        }
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
            final var channels = new ChannelStorage();
            if (registered) {
                channels.addChannels(List.of(ChunkColumnState.CHANNEL));
            }
            this.storage.put(ChannelStorage.class, channels);
            final var session = mock(GameSessionStorage.class);
            when(session.getBedrockVanillaVersion()).thenReturn(new Semver("1.26.60"));
            this.storage.put(GameSessionStorage.class, session);
            this.storage.put(ChunkTracker.class, this.tracker);
            when(this.tracker.getDimension()).thenReturn(Dimension.OVERWORLD);
            when(this.tracker.isInLoadDistance(CHUNK_X, CHUNK_Z)).thenReturn(true);
            when(this.tracker.getMinY()).thenReturn(-64);
            when(this.tracker.getMaxY()).thenReturn(320);
            final var sections = new BedrockChunkSection[24];
            for (int i = 0; i < sections.length; i++) {
                sections[i] = new BedrockChunkSectionImpl(true);
            }
            final var chunk = new BedrockChunk(CHUNK_X, CHUNK_Z, sections);
            when(this.tracker.createChunk(CHUNK_X, CHUNK_Z, 9)).thenReturn(chunk);
            when(this.tracker.getChunk(CHUNK_X, CHUNK_Z)).thenReturn(null, chunk);
        }

        private void levelChunk(final int requestLimit) throws Exception {
            this.levelChunk(requestLimit, null);
        }

        private void levelChunk(final int requestLimit, final BedrockDataPalette surface) throws Exception {
            final ByteBuf data = Unpooled.buffer();
            try {
                for (int i = 0; i < 24; i++) {
                    if (i == 8 && surface != null) {
                        BedrockTypes.RUNTIME_DATA_PALETTE.write(data, surface);
                        continue;
                    }
                    data.writeByte(i == 0 ? 1 : 255);
                    if (i == 0) {
                        BedrockTypes.VAR_INT.writePrimitive(data, 1);
                    }
                }
                data.writeByte(0); // border block columns
                this.levelChunk(requestLimit, new Long[0], data, false);
            } finally {
                data.release();
            }
        }

        private void levelChunk(final int requestLimit, final Long[] hashes, final ByteBuf data, final boolean biomeUpdate) throws Exception {
            final var protocol = mock(BedrockProtocol.class);
            WorldPackets.register(protocol);
            final var handler = ArgumentCaptor.forClass(PacketHandler.class);
            verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.LEVEL_CHUNK), isNull(), handler.capture());
            final ByteBuf packet = Unpooled.buffer();
            try {
                BedrockTypes.VAR_INT.writePrimitive(packet, CHUNK_X);
                BedrockTypes.VAR_INT.writePrimitive(packet, CHUNK_Z);
                BedrockTypes.VAR_INT.writePrimitive(packet, Dimension.OVERWORLD.ordinal());
                BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(packet, 0); // inline sections
                Types.BOOLEAN.write(packet, true); // client request limit
                BedrockTypes.VAR_INT.writePrimitive(packet, requestLimit);
                Types.BOOLEAN.write(packet, hashes.length != 0);
                BedrockTypes.LONG_ARRAY.write(packet, hashes);
                final byte[] bytes = new byte[data.readableBytes()];
                data.readBytes(bytes);
                BedrockTypes.BYTE_ARRAY.write(packet, bytes);
                Types.BOOLEAN.write(packet, biomeUpdate);
                final ProtocolManager protocolManager = (ProtocolManager) Proxy.newProxyInstance(ProtocolManager.class.getClassLoader(),
                        new Class<?>[]{ProtocolManager.class}, (proxy, method, args) ->
                                new PacketWrapperImpl((PacketType) args[0], (ByteBuf) args[1], (UserConnection) args[2]));
                final ViaManager manager = (ViaManager) Proxy.newProxyInstance(ViaManager.class.getClassLoader(),
                        new Class<?>[]{ViaManager.class}, (proxy, method, args) -> protocolManager);
                try (var ignored = new ViaManagerOverride(manager)) {
                    handler.getValue().handle(new PacketWrapperImpl(ClientboundBedrockPackets.LEVEL_CHUNK, packet, this.user));
                }
                assertFalse(packet.isReadable());
            } finally {
                packet.release();
            }
        }

        private List<ChunkColumnState> announcements() {
            final List<ChunkColumnState> states = new ArrayList<>();
            for (final byte[] bytes : this.sent) {
                final ByteBuf payload = Unpooled.wrappedBuffer(bytes);
                assertEquals(ClientboundPackets26_4.CUSTOM_PAYLOAD.getId(), Types.VAR_INT.readPrimitive(payload));
                assertEquals(ChunkColumnState.CHANNEL, Types.STRING.read(payload));
                states.add(ChunkColumnState.TYPE.read(payload));
            }
            return states;
        }
    }

}
