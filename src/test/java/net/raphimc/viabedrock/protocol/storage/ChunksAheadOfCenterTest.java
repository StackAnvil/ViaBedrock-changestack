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
package net.raphimc.viabedrock.protocol.storage;

import com.google.common.collect.HashBiMap;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.platform.ViaBedrockPlatform;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import net.raphimc.viabedrock.protocol.data.generated.java.RegistryKeys;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.packet.WorldPackets;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ChunksAheadOfCenterTest {

    @Test
    void malformedServerBuiltChunksCannotMoveThePublisher() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        WorldPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.NETWORK_CHUNK_PUBLISHER_UPDATE),
                eq(ClientboundPackets26_4.SET_CHUNK_CACHE_RADIUS), handler.capture());
        final var user = mock(UserConnection.class);
        final var tracker = mock(ChunkTracker.class);
        when(user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class, RETURNS_DEEP_STUBS));
        when(user.get(ChunkTracker.class)).thenReturn(tracker);
        final var input = Unpooled.buffer();
        try {
            for (int count : new int[]{-1, 2, 0}) {
                input.clear();
                BedrockTypes.BLOCK_POSITION.write(input, new BlockPosition(-144, 64, 48));
                BedrockTypes.UNSIGNED_VAR_INT.write(input, 48);
                input.writeIntLE(count);
                BedrockTypes.VAR_INT.write(input, -10);
                BedrockTypes.VAR_INT.write(input, 4);
                final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.NETWORK_CHUNK_PUBLISHER_UPDATE, input, user);
                handler.getValue().handle(packet);
                assertTrue(packet.isCancelled());
            }
            verifyNoInteractions(tracker);
        } finally {
            input.release();
        }
    }

    @Test
    void shrinkingAndMovingThePublisherKeepsChunksInsideBothViews() throws Exception {
        withTracker(tracker -> {
            final var destination = tracker.createChunk(-10, 4, 0);
            assertNotNull(destination);

            tracker.setPublisher(-9, 3, 3);

            assertSame(destination, tracker.getChunk(-10, 4));
        });
    }

    @Test
    void earlyTeleportChunksWaitUntilTheirOffsetsFitThePlayersRequest() throws Exception {
        withTracker(tracker -> {
            final var player = mock(ClientPlayerEntity.class);
            final var entities = mock(EntityTracker.class);
            when(tracker.user().get(EntityTracker.class)).thenReturn(entities);
            when(entities.getClientPlayer()).thenReturn(player);
            when(player.position()).thenReturn(Position3f.ZERO);
            tracker.setPublisher(-128, 128, 3);
            tracker.createChunk(-128, 128, 1);
            tracker.requestSubChunk(-128, 0, 128);
            assertEquals(1, tracker.statistics().queuedRequests());

            final var packet = mock(PacketWrapper.class);
            try (var packets = mockStatic(PacketWrapper.class)) {
                packets.when(() -> PacketWrapper.create(ServerboundBedrockPackets.SUB_CHUNK_REQUEST, tracker.user())).thenReturn(packet);
                tracker.tick();
                assertEquals(0, tracker.statistics().pendingRequests());
                assertEquals(1, tracker.statistics().queuedRequests());

                when(player.position()).thenReturn(new Position3f(-0.5F, 70, 16));
                tracker.tick();
                verify(packet).write(BedrockTypes.SUB_CHUNK_OFFSET, new BlockPosition(-127, 0, 127));
                verify(packet).sendToServer(BedrockProtocol.class);
                assertEquals(1, tracker.statistics().pendingRequests());
                assertEquals(0, tracker.statistics().queuedRequests());
            }
        });
    }

    private static void withTracker(final Consumer<ChunkTracker> test) throws Exception {
        final var mappings = BedrockProtocol.MAPPINGS.getClass().getDeclaredField("javaBlockStates");
        mappings.setAccessible(true);
        final Object previous = mappings.get(BedrockProtocol.MAPPINGS);
        try (var via = mockStatic(ViaBedrock.class)) {
            final var platform = mock(ViaBedrockPlatform.class);
            via.when(ViaBedrock::getPlatform).thenReturn(platform);
            when(platform.getLogger()).thenReturn(Logger.getAnonymousLogger());
            mappings.set(BedrockProtocol.MAPPINGS, HashBiMap.create(Map.of(BlockState.fromString("minecraft:air"), 0)));
            final var user = mock(UserConnection.class);
            final var session = mock(GameSessionStorage.class);
            final var packs = mock(ResourcePackStorage.class);
            final var settings = mock(ClientSettingsStorage.class);
            when(user.get(GameSessionStorage.class)).thenReturn(session);
            when(user.get(ResourcePackStorage.class)).thenReturn(packs);
            when(user.get(ClientSettingsStorage.class)).thenReturn(settings);
            when(settings.viewDistance()).thenReturn(12);
            final var registries = new CompoundTag();
            final var dimensions = new CompoundTag();
            final var overworld = new CompoundTag();
            overworld.putInt("min_y", 0);
            overworld.putInt("height", 256);
            dimensions.put(Dimension.OVERWORLD.getKey(), overworld);
            registries.put(RegistryKeys.DIMENSION_TYPE, dimensions);
            registries.put(RegistryKeys.WORLDGEN_BIOME, new CompoundTag());
            when(session.getJavaRegistries()).thenReturn(registries);
            test.accept(new ChunkTracker(user, Dimension.OVERWORLD));
        } finally {
            mappings.set(BedrockProtocol.MAPPINGS, previous);
        }
    }

    @Test
    void theTeleportDestinationChunkLoadsOnceTheCenterReachesIt() {
        // DonutSMP join: the chunk at the destination precedes the teleport and its publisher update.
        final ChunksAheadOfCenter chunks = new ChunksAheadOfCenter();
        chunks.keep(-3665, 13985, new byte[]{1});
        chunks.keep(0, 0, new byte[]{2});

        final List<byte[]> loadable = chunks.takeLoadable((x, z) -> Math.abs(x + 3665) <= 10 && Math.abs(z - 13985) <= 10);

        assertEquals(1, loadable.size());
        assertArrayEquals(new byte[]{1}, loadable.getFirst());
        assertTrue(chunks.takeLoadable((x, z) -> true).isEmpty(), "Chunks still out of range are not kept for later centers");
    }

    @Test
    void keepsOnlyTheNewestCopyAndBoundsTheChunkCount() {
        final ChunksAheadOfCenter chunks = new ChunksAheadOfCenter();
        chunks.keep(5, 5, new byte[]{1});
        chunks.keep(5, 5, new byte[]{2});
        for (int index = 0; index < ChunksAheadOfCenter.MAX_CHUNKS; index++) {
            chunks.keep(100 + index, 0, new byte[]{3});
        }
        assertEquals(ChunksAheadOfCenter.MAX_CHUNKS, chunks.takeLoadable((x, z) -> x >= 100).size());

        chunks.keep(5, 5, new byte[]{1});
        chunks.keep(5, 5, new byte[]{2});
        assertArrayEquals(new byte[]{2}, chunks.takeLoadable((x, z) -> true).getFirst());
    }

}
