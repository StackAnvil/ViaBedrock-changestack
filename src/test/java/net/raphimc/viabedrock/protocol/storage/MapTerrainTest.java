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

import com.google.common.collect.ImmutableBiMap;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.chunks.PaletteType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.api.chunk.BedrockBlockEntity;
import net.raphimc.viabedrock.api.chunk.BedrockChunk;
import net.raphimc.viabedrock.api.chunk.datapalette.BedrockDataPalette;
import net.raphimc.viabedrock.api.chunk.section.BedrockChunkSection;
import net.raphimc.viabedrock.api.chunk.section.BedrockChunkSectionImpl;
import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import java.util.BitSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.*;

final class MapTerrainTest {

    @Test
    void vinesTintTheMapOnlyWithinTwoBlocksOfTheFloor() throws Exception {
        final var chunks = mock(ChunkTracker.class);
        final var user = playerAtOrigin(chunks);
        final var session = mock(GameSessionStorage.class);
        when(user.get(GameSessionStorage.class)).thenReturn(session);
        final CompoundTag definitions = new CompoundTag();
        final CompoundTag taiga = new CompoundTag();
        taiga.putDouble("temperature", 0.25);
        taiga.putDouble("downfall", 0.8);
        definitions.put("minecraft:taiga", taiga);
        when(session.getBedrockBiomeDefinitions()).thenReturn(definitions);
        final var states = user.get(BlockStateRewriter.class);
        when(states.blockState(3)).thenReturn(new BlockState("vine", Map.of()));
        when(states.blockState(4)).thenReturn(new BlockState("gold_block", Map.of()));
        final var section = new BedrockChunkSectionImpl(true);
        final var blocks = new BedrockDataPalette();
        final var biomes = new BedrockDataPalette();
        blocks.addId(0);
        biomes.addId(5);
        for (int z = 6; z <= 10; z++) {
            blocks.setIdAt(8, 4, z, 4);
        }
        blocks.setIdAt(8, 6, 7, 3);
        blocks.setIdAt(8, 6, 8, 3);
        blocks.setIdAt(8, 7, 9, 3);
        section.addPalette(PaletteType.BLOCKS, blocks);
        section.addPalette(PaletteType.BIOMES, biomes);
        when(chunks.getChunk(0, 0)).thenReturn(new BedrockChunk(0, 0, new BedrockChunkSection[]{section}));

        final var map = new MapTracker.MapData((byte) 0, false, new BlockPosition(0, 0, 0), (byte) 0, List.of());
        final int[] pixels = new int[16384];
        try (MappingOverrides mappings = new MappingOverrides()) {
            mappings.set("bedrockBiomes", ImmutableBiMap.of("taiga", 5));
            MapTerrain.paint(user, map, pixels, new BitSet());
            assertEquals(0xFF426D45, pixels[71 * 128 + 72]);
            assertEquals(0xFF385E3B, pixels[72 * 128 + 72]);
            assertEquals(0xFF36A8B0, pixels[73 * 128 + 72]);
            assertEquals(0xFF42CDD7, pixels[74 * 128 + 72]);
        }
    }

    @Test
    void blendsGrassAndLeavesUsingDifferentBiomeFootprints() throws Exception {
        final var chunks = mock(ChunkTracker.class);
        final var user = playerAtOrigin(chunks);
        final var session = mock(GameSessionStorage.class);
        when(user.get(GameSessionStorage.class)).thenReturn(session);
        final CompoundTag definitions = new CompoundTag();
        final CompoundTag forest = new CompoundTag();
        forest.putDouble("temperature", 0.7);
        forest.putDouble("downfall", 0.8);
        definitions.put("minecraft:roofed_forest", forest);
        final CompoundTag river = new CompoundTag();
        river.putDouble("temperature", 0.5);
        river.putDouble("downfall", 0.5);
        definitions.put("minecraft:river", river);
        when(session.getBedrockBiomeDefinitions()).thenReturn(definitions);
        final var states = user.get(BlockStateRewriter.class);
        when(states.blockState(3)).thenReturn(new BlockState("grass_block", Map.of()));
        when(states.blockState(4)).thenReturn(new BlockState("oak_leaves", Map.of()));
        when(states.blockState(5)).thenReturn(new BlockState("fern", Map.of()));
        when(states.blockState(6)).thenReturn(new BlockState("acacia_leaves", Map.of()));
        when(states.blockState(7)).thenReturn(new BlockState("horn_coral_wall_fan", Map.of()));
        when(states.blockState(8)).thenReturn(new BlockState("brain_coral_fan", Map.of()));
        when(states.blockState(9)).thenReturn(new BlockState("brain_coral", Map.of()));
        final var section = new BedrockChunkSectionImpl(true);
        final var blocks = new BedrockDataPalette();
        final var biomes = new BedrockDataPalette();
        blocks.addId(0);
        biomes.addId(29);
        blocks.setIdAt(8, 2, 7, 1);
        blocks.setIdAt(8, 6, 8, 3);
        blocks.setIdAt(8, 10, 9, 4);
        blocks.setIdAt(9, 2, 7, 1);
        blocks.setIdAt(10, 2, 7, 1);
        blocks.setIdAt(9, 6, 8, 5);
        blocks.setIdAt(10, 6, 8, 7);
        blocks.setIdAt(11, 2, 7, 1);
        blocks.setIdAt(11, 6, 8, 8);
        blocks.setIdAt(12, 2, 7, 1);
        blocks.setIdAt(12, 6, 8, 9);
        blocks.setIdAt(9, 10, 9, 6);
        biomes.setIdAt(8, 6, 8, 7);
        biomes.setIdAt(9, 6, 8, 7);
        biomes.setIdAt(10, 6, 8, 7);
        biomes.setIdAt(11, 6, 8, 7);
        biomes.setIdAt(12, 6, 8, 7);
        biomes.setIdAt(8, 10, 9, 7);
        biomes.setIdAt(12, 10, 9, 7);
        biomes.setIdAt(13, 10, 9, 7);
        section.addPalette(PaletteType.BLOCKS, blocks);
        section.addPalette(PaletteType.BIOMES, biomes);
        when(chunks.getChunk(0, 0)).thenReturn(new BedrockChunk(0, 0, new BedrockChunkSection[]{section}));
        final var neighbor = new BedrockChunkSectionImpl(true);
        final var forestOnly = new BedrockDataPalette();
        forestOnly.addId(29);
        neighbor.addPalette(PaletteType.BIOMES, forestOnly);
        for (int x = 0; x <= 1; x++) {
            when(chunks.getChunk(x, 1)).thenReturn(new BedrockChunk(x, 1, new BedrockChunkSection[]{neighbor}));
        }
        when(chunks.getChunk(1, 0)).thenReturn(new BedrockChunk(1, 0, new BedrockChunkSection[]{neighbor}));

        final var map = new MapTracker.MapData((byte) 0, false, new BlockPosition(0, 0, 0), (byte) 0, List.of());
        final int[] pixels = new int[16384];
        try (MappingOverrides mappings = new MappingOverrides()) {
            mappings.set("bedrockBiomes", ImmutableBiMap.of("roofed_forest", 29, "river", 7));
            MapTerrain.paint(user, map, pixels, new BitSet());
            assertEquals(0xFF5EBD7D, pixels[72 * 128 + 72]);
            assertEquals(0xFF5EBD7D, pixels[72 * 128 + 73]);
            assertEquals(0xFF5EBD7D, pixels[72 * 128 + 74]);
            assertEquals(0xFF5EBD7D, pixels[72 * 128 + 75]);
            assertEquals(0xFF5EBD7D, pixels[72 * 128 + 76]);
            assertEquals(0xFF1B5D31, pixels[73 * 128 + 72]);
            assertEquals(0xFF1B5D31, pixels[73 * 128 + 73]);
        }
    }

    @Test
    void paintsWaterAcrossSectionAndChunkBoundariesOnlyWithCompleteBiomes() throws Exception {
        final var chunks = mock(ChunkTracker.class);
        final var user = playerAtOrigin(chunks);
        final var session = mock(GameSessionStorage.class);
        when(user.get(GameSessionStorage.class)).thenReturn(session);
        final CompoundTag definitions = new CompoundTag();
        definitions.put("minecraft:roofed_forest", waterBiome(59, 108, 209));
        definitions.put("minecraft:lush_caves", waterBiome(96, 183, 255));
        when(session.getBedrockBiomeDefinitions()).thenReturn(definitions);
        when(user.get(BlockStateRewriter.class).blockState(3)).thenReturn(new BlockState("water", Map.of()));
        final var bottom = new BedrockChunkSectionImpl(true);
        final var top = new BedrockChunkSectionImpl(true);
        final var lower = new BedrockDataPalette();
        final var upper = new BedrockDataPalette();
        final var biomes = new BedrockDataPalette();
        lower.addId(0);
        upper.addId(0);
        biomes.addId(5);
        for (int y = 8; y <= 15; y++) {
            lower.setIdAt(15, y, 4, 3);
        }
        upper.setIdAt(15, 0, 4, 3);
        upper.setIdAt(15, 1, 4, 3);
        upper.setIdAt(14, 1, 4, 3);
        bottom.addPalette(PaletteType.BLOCKS, lower);
        top.addPalette(PaletteType.BLOCKS, upper);
        top.addPalette(PaletteType.BIOMES, biomes);
        when(chunks.getChunk(0, 0)).thenReturn(new BedrockChunk(0, 0, new BedrockChunkSection[]{bottom, top}));

        final var map = new MapTracker.MapData((byte) 0, false, new BlockPosition(0, 0, 0), (byte) 0, List.of());
        final int[] pixels = new int[16384];
        try (MappingOverrides mappings = new MappingOverrides()) {
            mappings.set("bedrockBiomes", ImmutableBiMap.of("roofed_forest", 5, "lush_caves", 6));
            MapTerrain.paint(user, map, pixels, new BitSet());
            assertEquals(0xFFD1371A, pixels[68 * 128 + 78]);
            assertEquals(0, pixels[68 * 128 + 79]);
            final var east = new BedrockChunkSectionImpl(true);
            final var eastBiomes = new BedrockDataPalette();
            eastBiomes.addId(5);
            eastBiomes.setIdAt(0, 1, 3, 6);
            eastBiomes.setIdAt(0, 1, 4, 6);
            east.addPalette(PaletteType.BIOMES, eastBiomes);
            when(chunks.getChunk(1, 0)).thenReturn(new BedrockChunk(1, 0, new BedrockChunkSection[]{bottom, east}));
            MapTerrain.paint(user, map, pixels, new BitSet());
            assertEquals(0xFF9A2D15, pixels[68 * 128 + 79]);
        }
    }

    private static CompoundTag waterBiome(final int red, final int green, final int blue) {
        final CompoundTag color = new CompoundTag();
        color.putInt("red", red);
        color.putInt("green", green);
        color.putInt("blue", blue);
        final CompoundTag biome = new CompoundTag();
        biome.put("mapWaterColor", color);
        return biome;
    }

    @Test
    void floatingCoverBeyondTheMapScanLeavesTheCanopyAndItsSlopeVisible() {
        final var chunks = mock(ChunkTracker.class);
        final var user = playerAtOrigin(chunks);
        final var states = user.get(BlockStateRewriter.class);
        when(states.blockState(3)).thenReturn(new BlockState("birch_sapling", Map.of()));
        when(states.blockState(4)).thenReturn(new BlockState("black_carpet", Map.of()));
        when(states.blockState(5)).thenReturn(new BlockState("azalea", Map.of()));
        when(states.blockState(6)).thenReturn(new BlockState("spruce_leaves", Map.of()));
        when(states.blockState(7)).thenReturn(new BlockState("cactus_flower", Map.of()));
        final var bottom = new BedrockChunkSectionImpl(true);
        final var top = new BedrockChunkSectionImpl(true);
        final var lower = new BedrockDataPalette();
        final var upper = new BedrockDataPalette();
        lower.addId(0);
        upper.addId(0);
        lower.setIdAt(0, 12, 0, 6);
        lower.setIdAt(0, 10, 1, 6);
        lower.setIdAt(0, 10, 2, 6);
        lower.setIdAt(0, 14, 3, 6);
        upper.setIdAt(0, 7, 1, 3);
        upper.setIdAt(0, 0, 2, 4);
        upper.setIdAt(0, 0, 3, 5);
        lower.setIdAt(0, 14, 4, 6);
        lower.setIdAt(0, 15, 4, 4);
        upper.setIdAt(0, 0, 4, 5);
        upper.setIdAt(0, 1, 4, 4);
        lower.setIdAt(1, 14, 0, 6);
        lower.setIdAt(1, 14, 1, 6);
        lower.setIdAt(1, 14, 2, 6);
        upper.setIdAt(1, 0, 1, 7);
        upper.setIdAt(1, 1, 2, 7);
        bottom.addPalette(PaletteType.BLOCKS, lower);
        top.addPalette(PaletteType.BLOCKS, upper);
        when(chunks.getChunk(0, 0)).thenReturn(new BedrockChunk(0, 0, new BedrockChunkSection[]{bottom, top}));

        final var map = new MapTracker.MapData((byte) 0, false, new BlockPosition(0, 0, 0), (byte) 0, List.of());
        final int[] pixels = new int[16384];
        MapTerrain.paint(user, map, pixels, new BitSet());
        assertEquals(0xFF253A25, pixels[65 * 128 + 64]);
        assertEquals(0xFF2D472D, pixels[66 * 128 + 64]);
        assertEquals(0xFF007C00, pixels[67 * 128 + 64]);
        assertEquals(0xFF006A00, pixels[68 * 128 + 64]);
        assertEquals(0xFFA57FF2, pixels[65 * 128 + 65]);
        assertEquals(0xFF253A25, pixels[66 * 128 + 65]);
    }

    @Test
    void fallenSpruceShowsBarkWhileStandingSpruceShowsTheCutEnd() {
        final var chunks = mock(ChunkTracker.class);
        final var user = playerAtOrigin(chunks);
        final var states = user.get(BlockStateRewriter.class);
        when(states.blockState(3)).thenReturn(new BlockState("spruce_log", Map.of("pillar_axis", "z")));
        when(states.blockState(4)).thenReturn(new BlockState("spruce_log", Map.of("pillar_axis", "y")));
        when(states.blockState(5)).thenReturn(new BlockState("birch_log", Map.of("pillar_axis", "x")));
        final var section = new BedrockChunkSectionImpl(true);
        final var blocks = new BedrockDataPalette();
        blocks.addId(0);
        // Bedrock 1.26.70.3 hill fixture at (-39, -7) drops two blocks onto a fallen log.
        blocks.setIdAt(0, 5, 0, 1);
        blocks.setIdAt(0, 3, 1, 3);
        blocks.setIdAt(0, 5, 2, 4);
        blocks.setIdAt(0, 7, 3, 5);
        section.addPalette(PaletteType.BLOCKS, blocks);
        when(chunks.getChunk(0, 0)).thenReturn(new BedrockChunk(0, 0, new BedrockChunkSection[]{section}));

        final var map = new MapTracker.MapData((byte) 0, false, new BlockPosition(0, 0, 0), (byte) 0, List.of());
        final int[] pixels = new int[16384];
        MapTerrain.paint(user, map, pixels, new BitSet());
        assertEquals(0xFF243548, pixels[65 * 128 + 64]);
        assertEquals(0xFF315681, pixels[66 * 128 + 64]);
        assertEquals(0xFFF5FCFF, pixels[67 * 128 + 64]);
    }

    @Test
    void blankElementPixelsStillDarkenTheGoldFloorToTheirSouth() {
        final var chunks = mock(ChunkTracker.class);
        final var user = playerAtOrigin(chunks);
        final var states = user.get(BlockStateRewriter.class);
        when(states.blockState(3)).thenReturn(new BlockState("gold_block", Map.of()));
        when(states.blockState(4)).thenReturn(new BlockState("element_0", Map.of()));
        final var section = new BedrockChunkSectionImpl(true);
        final var blocks = new BedrockDataPalette();
        blocks.addId(0);
        for (int z = 0; z < 4; z++) {
            blocks.setIdAt(1, 9, z, 3);
        }
        blocks.setIdAt(1, 10, 1, 4);
        blocks.setIdAt(1, 10, 2, 4);
        section.addPalette(PaletteType.BLOCKS, blocks);
        when(chunks.getChunk(0, 0)).thenReturn(new BedrockChunk(0, 0, new BedrockChunkSection[]{section}));

        final var map = new MapTracker.MapData((byte) 0, false, new BlockPosition(0, 0, 0), (byte) 0, List.of());
        final int[] pixels = new int[16384];
        final BitSet changed = MapTerrain.paint(user, map, pixels, new BitSet());
        final int first = 65 * 128 + 65;
        assertFalse(changed.get(first));
        assertFalse(changed.get(first + 128));
        assertEquals(0xFF36A8B0, pixels[first + 256]);
    }

    @Test
    void unpaintedGrassStillSetsTheSlopeOfTheFollowingCanopy() {
        final var chunks = mock(ChunkTracker.class);
        final var user = playerAtOrigin(chunks);
        final var states = user.get(BlockStateRewriter.class);
        when(states.blockState(3)).thenReturn(new BlockState("grass_block", Map.of()));
        when(states.blockState(4)).thenReturn(new BlockState("spruce_leaves", Map.of()));
        final var section = new BedrockChunkSectionImpl(true);
        final var blocks = new BedrockDataPalette();
        blocks.addId(0);
        blocks.setIdAt(0, 4, 0, 3);
        blocks.setIdAt(0, 10, 1, 4);
        section.addPalette(PaletteType.BLOCKS, blocks);
        when(chunks.getChunk(0, 0)).thenReturn(new BedrockChunk(0, 0, new BedrockChunkSection[]{section}));

        final var map = new MapTracker.MapData((byte) 0, false, new BlockPosition(0, 0, 0), (byte) 0, List.of());
        final int[] pixels = new int[16384];
        MapTerrain.paint(user, map, pixels, new BitSet());
        assertEquals(0, pixels[8256]);
        assertEquals(0xFF345234, pixels[8384]);
    }

    @Test
    void bedsUseTheDyeAtEachPositionAndWhiteAtTheHead() {
        final var chunks = mock(ChunkTracker.class);
        final var user = playerAtOrigin(chunks);
        final var states = user.get(BlockStateRewriter.class);
        when(states.blockState(3)).thenReturn(new BlockState("bed", Map.of("head_piece_bit", "0")));
        when(states.blockState(4)).thenReturn(new BlockState("bed", Map.of("head_piece_bit", "1")));
        final var section = new BedrockChunkSectionImpl(true);
        final var blocks = new BedrockDataPalette();
        blocks.addId(0);
        when(chunks.getMinY()).thenReturn(-64);
        for (int x = 0; x < 5; x++) {
            blocks.setIdAt(x, 4, 0, 1);
            blocks.setIdAt(x, 5, 0, x == 2 ? 4 : 3);
            if (x != 3) {
                final BlockPosition position = new BlockPosition(x, -59, 0);
                final var tag = new CompoundTag();
                tag.putString("id", "Bed");
                tag.putByte("color", (byte) (x == 0 ? 14 : x == 4 ? 16 : 11));
                when(chunks.getBlockEntity(position)).thenReturn(new BedrockBlockEntity(position, tag));
            }
        }
        section.addPalette(PaletteType.BLOCKS, blocks);
        when(chunks.getChunk(0, 0)).thenReturn(new BedrockChunk(0, 0, new BedrockChunkSection[]{section}));
        final var map = new MapTracker.MapData((byte) 0, false, new BlockPosition(0, 0, 0), (byte) 0, List.of());
        final int[] pixels = new int[128 * 128];
        MapTerrain.paint(user, map, pixels, new BitSet());
        assertEquals(0xFF2C2C84, pixels[8256]);
        assertEquals(0xFF99412C, pixels[8257]);
        assertEquals(0xFFDBDCD6, pixels[8258]);
        assertEquals(0xFF606060, pixels[8259]);
        assertEquals(0xFF606060, pixels[8260]);
    }

    @Test
    void glassRevealsTheFurnaceBelowWithoutRaisingTheMapSurface() {
        final var chunks = mock(ChunkTracker.class);
        final var user = playerAtOrigin(chunks);
        final var states = user.get(BlockStateRewriter.class);
        when(states.blockState(3)).thenReturn(new BlockState("glass", Map.of()));
        when(states.blockState(4)).thenReturn(new BlockState("furnace", Map.of()));
        final var section = new BedrockChunkSectionImpl(true);
        final var blocks = new BedrockDataPalette();
        blocks.addId(0);
        blocks.setIdAt(0, 4, 0, 1);
        blocks.setIdAt(0, 4, 1, 4);
        blocks.setIdAt(0, 9, 1, 3);
        section.addPalette(PaletteType.BLOCKS, blocks);
        when(chunks.getChunk(0, 0)).thenReturn(new BedrockChunk(0, 0, new BedrockChunkSection[]{section}));

        final var map = new MapTracker.MapData((byte) 0, false, new BlockPosition(0, 0, 0), (byte) 0, List.of());
        final int[] pixels = new int[16384];
        MapTerrain.paint(user, map, pixels, new BitSet());
        assertEquals(0xFF606060, pixels[8384]);
    }

    @Test
    void mixedMapMergesFreshTerrainInPixelOrderAndAcceptsLaterServerColors() {
        final var chunks = mock(ChunkTracker.class);
        final var user = playerAtOrigin(chunks);
        final var section = new BedrockChunkSectionImpl(true);
        final var blocks = new BedrockDataPalette();
        blocks.addId(0);
        blocks.setIdAt(0, 4, 0, 1);
        blocks.setIdAt(0, 6, 1, 2);
        blocks.setIdAt(1, 4, 0, 1);
        blocks.setIdAt(2, 4, 0, 3);
        section.addPalette(PaletteType.BLOCKS, blocks);
        when(chunks.getChunk(0, 0)).thenReturn(new BedrockChunk(0, 0, new BedrockChunkSection[]{section}));

        final MapTracker maps = new MapTracker(user);
        final var origin = new BlockPosition(0, 0, 0);
        final var map = maps.updateData(9L, (byte) 0, false, origin, (byte) 0, null);
        final var request = mock(PacketWrapper.class);
        final int[] pixels = new int[16384];
        pixels[8257] = 0xFF112233;
        try (var packets = mockStatic(PacketWrapper.class)) {
            packets.when(() -> PacketWrapper.create(ServerboundBedrockPackets.MAP_INFO_REQUEST, user)).thenReturn(request);
            maps.applyPixels(9L, map, 0, 0, 128, pixels);
            maps.sendPendingPixels();
            verifyNoInteractions(request);
            assertEquals(0, pixels[8256]);
            assertEquals(0xFF112233, pixels[8257]);

            maps.setClientSideGeneration(true);
            maps.applyPixels(9L, map, 0, 0, 128, pixels.clone());
            maps.setClientSideGeneration(false);
            maps.sendPendingPixels();
            verifyNoInteractions(request);

            maps.setClientSideGeneration(true);
            maps.applyPixels(9L, map, 0, 0, 128, pixels);
            verifyNoInteractions(request);
            assertEquals(0xFF606060, pixels[8256]);
            assertEquals(0xFF606060, pixels[8257]);
            assertEquals(0, pixels[8258]);
            assertEquals(0xFF4D6D97, pixels[8384]);
            maps.sendPendingPixels();
            final var order = inOrder(request);
            order.verify(request).write(BedrockTypes.VAR_LONG, 9L);
            order.verify(request).write(BedrockTypes.UNSIGNED_INT_LE, 3L);
            order.verify(request).write(BedrockTypes.INT_LE, 0xFF606060);
            order.verify(request).write(BedrockTypes.UNSIGNED_SHORT_LE, 8256);
            order.verify(request).write(BedrockTypes.INT_LE, 0xFF606060);
            order.verify(request).write(BedrockTypes.UNSIGNED_SHORT_LE, 8257);
            order.verify(request).write(BedrockTypes.INT_LE, 0xFF4D6D97);
            order.verify(request).write(BedrockTypes.UNSIGNED_SHORT_LE, 8384);
            order.verify(request).sendToServer(BedrockProtocol.class);
            pixels[8256] = 0;
            pixels[8257] = 0xFF112233;
            maps.applyPixels(9L, map, 0, 0, 128, pixels);
            assertEquals(0, pixels[8256]);
            assertEquals(0xFF112233, pixels[8257]);
            final var locked = maps.updateData(9L, (byte) 0, true, origin, null, null);
            maps.applyPixels(9L, locked, 0, 0, 128, new int[16384]);
            maps.sendPendingPixels();
            verifyNoMoreInteractions(request);
        }
    }

    @Test
    void partialBlankMergesTerrainOutsideTheRectangleAndRetainsOtherServerRows() {
        final var chunks = mock(ChunkTracker.class);
        final var user = playerAtOrigin(chunks);
        final var section = new BedrockChunkSectionImpl(true);
        final var blocks = new BedrockDataPalette();
        blocks.addId(0);
        blocks.setIdAt(0, 4, 0, 1);
        section.addPalette(PaletteType.BLOCKS, blocks);
        when(chunks.getChunk(0, 0)).thenReturn(new BedrockChunk(0, 0, new BedrockChunkSection[]{section}));

        final MapTracker maps = new MapTracker(user);
        maps.setClientSideGeneration(true);
        final var map = maps.updateData(9L, (byte) 0, false, new BlockPosition(0, 0, 0), (byte) 0, null);
        final int[] rows = {0xFF112233, 0xFF445566, 0xFF778899, 0xFFAABBCC};
        assertEquals(4, maps.applyPixels(9L, map, 7, 9, 2, rows).length);

        final int[] merged = maps.applyPixels(9L, map, 8, 9, 1, new int[]{0});
        assertEquals(16384, merged.length);
        assertEquals(0xFF112233, merged[9 * 128 + 7]);
        assertEquals(0, merged[9 * 128 + 8]);
        assertEquals(0xFFAABBCC, merged[10 * 128 + 8]);
        assertEquals(0xFF606060, merged[64 * 128 + 64]);
        assertEquals(1, maps.applyPixels(9L, map, 64, 64, 1, new int[]{0xFF112233}).length);
    }

    @Test
    void lockingBeforeTheTickSendsOnlyPreviouslyPaintedTerrain() {
        final var chunks = mock(ChunkTracker.class);
        final var user = playerAtOrigin(chunks);
        final var section = new BedrockChunkSectionImpl(true);
        final var blocks = new BedrockDataPalette();
        blocks.addId(0);
        blocks.setIdAt(1, 4, 0, 1);
        section.addPalette(PaletteType.BLOCKS, blocks);
        when(chunks.getChunk(0, 0)).thenReturn(new BedrockChunk(0, 0, new BedrockChunkSection[]{section}));

        final MapTracker maps = new MapTracker(user);
        maps.setClientSideGeneration(true);
        final var origin = new BlockPosition(0, 0, 0);
        final var map = maps.updateData(9L, (byte) 0, false, origin, (byte) 0, null);
        final var request = mock(PacketWrapper.class);
        try (var packets = mockStatic(PacketWrapper.class)) {
            packets.when(() -> PacketWrapper.create(ServerboundBedrockPackets.MAP_INFO_REQUEST, user)).thenReturn(request);
            final int[] painted = maps.applyPixels(9L, map, 0, 0, 128, new int[16384]);
            final var locked = maps.updateData(9L, (byte) 0, true, origin, (byte) 0, null);
            blocks.setIdAt(0, 4, 0, 1);
            final int[] display = maps.applyPixels(9L, locked, 65, 64, 1, new int[]{0xFF112233});
            assertEquals(0xFF112233, display[0]);
            maps.sendPendingPixels();
            maps.applyPixels(9L, locked, 0, 0, 128, new int[16384]);
            maps.sendPendingPixels();

            final var order = inOrder(request);
            order.verify(request).write(BedrockTypes.UNSIGNED_INT_LE, 1L);
            order.verify(request).write(BedrockTypes.INT_LE, painted[8257]);
            order.verify(request).write(BedrockTypes.UNSIGNED_SHORT_LE, 8257);
            verify(request).sendToServer(BedrockProtocol.class);
        }
    }

    @Test
    void repeatedBlankBeforeTheTickDefersUnsentPixelsUntilMoreTerrainArrives() {
        final var chunks = mock(ChunkTracker.class);
        final var user = playerAtOrigin(chunks);
        final var section = new BedrockChunkSectionImpl(true);
        final var blocks = new BedrockDataPalette();
        blocks.addId(0);
        blocks.setIdAt(1, 4, 0, 1);
        section.addPalette(PaletteType.BLOCKS, blocks);
        when(chunks.getChunk(0, 0)).thenReturn(new BedrockChunk(0, 0, new BedrockChunkSection[]{section}));

        final MapTracker maps = new MapTracker(user);
        maps.setClientSideGeneration(true);
        final var origin = new BlockPosition(0, 0, 0);
        final var map = maps.updateData(9L, (byte) 0, false, origin, (byte) 0, null);
        final var request = mock(PacketWrapper.class);
        try (var packets = mockStatic(PacketWrapper.class)) {
            packets.when(() -> PacketWrapper.create(ServerboundBedrockPackets.MAP_INFO_REQUEST, user)).thenReturn(request);
            maps.applyPixels(9L, map, 0, 0, 128, new int[16384]);
            maps.applyPixels(9L, map, 0, 0, 128, new int[16384]);
            maps.sendPendingPixels();
            verifyNoInteractions(request);

            blocks.setIdAt(0, 4, 0, 1);
            maps.applyPixels(9L, map, 0, 0, 128, new int[16384]);
            maps.sendPendingPixels();
            maps.sendPendingPixels();
            final var order = inOrder(request);
            order.verify(request).write(BedrockTypes.UNSIGNED_INT_LE, 2L);
            order.verify(request).write(BedrockTypes.UNSIGNED_SHORT_LE, 8256);
            order.verify(request).write(BedrockTypes.UNSIGNED_SHORT_LE, 8257);
            verify(request).sendToServer(BedrockProtocol.class);
        }
    }

    @Test
    void firstRowUsesTerrainJustNorthOfTheMapWithoutUploadingIt() {
        final var chunks = mock(ChunkTracker.class);
        final var user = playerAtOrigin(chunks);
        final var section = new BedrockChunkSectionImpl(true);
        final var blocks = new BedrockDataPalette();
        blocks.addId(0);
        blocks.setIdAt(0, 6, 0, 1);
        section.addPalette(PaletteType.BLOCKS, blocks);
        when(chunks.getChunk(0, 0)).thenReturn(new BedrockChunk(0, 0, new BedrockChunkSection[]{section}));
        final var north = new BedrockChunkSectionImpl(true);
        final var previous = new BedrockDataPalette();
        previous.addId(0);
        previous.setIdAt(0, 4, 15, 2);
        north.addPalette(PaletteType.BLOCKS, previous);
        when(chunks.getChunk(0, -1)).thenReturn(new BedrockChunk(0, -1, new BedrockChunkSection[]{north}));

        final var map = new MapTracker.MapData((byte) 0, false, new BlockPosition(0, 0, 64), (byte) 0, List.of());
        final int[] pixels = new int[16384];
        final var changed = MapTerrain.paint(user, map, pixels, new BitSet());
        assertEquals(1, changed.cardinality());
        assertEquals(0xFF707070, pixels[64]);
    }

    @Test
    void zoomedMapTruncatesEachWorldHeightBeforeAddingTheColumnSamples() {
        final var chunks = mock(ChunkTracker.class);
        final var user = playerAtOrigin(chunks);
        when(chunks.getMinY()).thenReturn(-64);
        final var section = new BedrockChunkSectionImpl(true);
        final var blocks = new BedrockDataPalette();
        blocks.addId(0);
        for (int x = 0; x < 2; x++) {
            for (int z = 0; z < 8; z++) {
                blocks.setIdAt(x, 6 + z / 2, z, 1);
            }
        }
        section.addPalette(PaletteType.BLOCKS, blocks);
        when(chunks.getChunk(0, 0)).thenReturn(new BedrockChunk(0, 0, new BedrockChunkSection[]{section}));

        final var map = new MapTracker.MapData((byte) 0, false, new BlockPosition(0, 0, 0), (byte) 1, List.of());
        final int[] pixels = new int[16384];
        MapTerrain.paint(user, map, pixels, new BitSet());
        assertEquals(0xFF606060, pixels[8384]);
        assertEquals(0xFF606060, pixels[8512]);
        assertEquals(0xFF707070, pixels[8640]);
    }

    private static UserConnection playerAtOrigin(final ChunkTracker chunks) {
        final var user = mock(UserConnection.class);
        final var states = mock(BlockStateRewriter.class);
        final var entities = mock(EntityTracker.class);
        final var player = mock(ClientPlayerEntity.class);
        when(user.get(ChunkTracker.class)).thenReturn(chunks);
        when(user.get(BlockStateRewriter.class)).thenReturn(states);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(entities.getClientPlayer()).thenReturn(player);
        when(player.position()).thenReturn(Position3f.ZERO);
        when(chunks.getDimension()).thenReturn(Dimension.OVERWORLD);
        when(states.blockState(1)).thenReturn(new BlockState("stone", Map.of()));
        when(states.blockState(2)).thenReturn(new BlockState("dirt", Map.of()));
        return user;
    }

}
