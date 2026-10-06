/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package net.raphimc.viabedrock.protocol.storage;

import net.raphimc.viabedrock.api.model.CustomBlockOffset;
import com.viaversion.viaversion.api.minecraft.chunks.PaletteType;
import com.viaversion.viaversion.libs.fastutil.longs.LongLinkedOpenHashSet;
import net.raphimc.viabedrock.api.chunk.datapalette.BedrockDataPalette;
import net.raphimc.viabedrock.api.chunk.section.BedrockChunkSectionImpl;
import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.api.model.CustomBlockVisual;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChunkTrackerTest {

    @Test
    void retainsReplacementLightingWhileAnOlderJobIsStillPending() {
        final var dirty = new LongLinkedOpenHashSet(new long[]{77L, -1L, 42L});
        final var pending = new LongLinkedOpenHashSet(new long[]{-1L});
        final var loaded = new LongLinkedOpenHashSet(new long[]{-1L, 42L});
        assertEquals(42L, ChunkTracker.takeLightUpdate(dirty, pending, loaded::contains).orElseThrow());
        assertFalse(dirty.contains(77L)); // An unloaded column has no light to refresh.
        assertTrue(dirty.contains(-1L)); // A replacement awaits the older column's worker.
        assertTrue(ChunkTracker.takeLightUpdate(dirty, pending, loaded::contains).isEmpty());
        assertTrue(dirty.contains(-1L));
        pending.remove(-1L); // Completion discards the old snapshot after column replacement.
        assertEquals(-1L, ChunkTracker.takeLightUpdate(dirty, pending, loaded::contains).orElseThrow());
        assertTrue(dirty.isEmpty());
    }

    @Test
    void ignoresRepeatedSubChunkAfterApplyingPendingUpdates() {
        final BedrockChunkSectionImpl section = new BedrockChunkSectionImpl();
        section.addPendingBlockUpdate(0, 0, 0, 0, 3);

        assertTrue(ChunkTracker.mergeSectionIfPending(section, sectionWithBlock(1), 0));
        assertEquals(3, section.palette(PaletteType.BLOCKS).idAt(0));

        assertFalse(ChunkTracker.mergeSectionIfPending(section, sectionWithBlock(2), 0));
        assertEquals(3, section.palette(PaletteType.BLOCKS).idAt(0));
    }

    @Test
    void secondaryWaterSnapshotPreservesLayerCoordinatesAndEarlierSnapshots() {
        final BedrockDataPalette palette = new BedrockDataPalette();
        palette.addId(0);
        palette.setIdAt(3, 7, 11, 1);
        palette.setIdAt(12, 2, 4, 2);
        final var before = ChunkTracker.secondaryWater(palette, id -> id == 1);
        assertEquals(1, before.cardinality());
        assertTrue(before.get((7 << 8) | (11 << 4) | 3));
        assertFalse(before.get((2 << 8) | (4 << 4) | 12));
        palette.setIdAt(3, 7, 11, 0);
        palette.setIdAt(12, 2, 4, 1);
        final var after = ChunkTracker.secondaryWater(palette, id -> id == 1);
        assertTrue(before.get((7 << 8) | (11 << 4) | 3));
        assertTrue(after.get((2 << 8) | (4 << 4) | 12));
        assertEquals(0, palette.idAt(3, 7, 11));
        assertEquals(1, palette.idAt(12, 2, 4));
    }

    @Test
    void onlyLightPropertiesRequireRecomputation() {
        final byte[] emission = {0, 0, 12, 0};
        final byte[] opacity = {0, 0, 0, 15};

        assertFalse(ChunkTracker.changesLight(0, 1, emission, opacity));
        assertTrue(ChunkTracker.changesLight(1, 2, emission, opacity));
        assertTrue(ChunkTracker.changesLight(1, 3, emission, opacity));
    }

    @Test
    void upperDoorCopiesOpenStateFromLowerHalf() {
        final BlockState upper = BlockState.fromString("minecraft:oak_door[facing=north,half=upper,hinge=right,open=false,powered=false]");
        final BlockState lower = BlockState.fromString("minecraft:oak_door[facing=north,half=lower,hinge=left,open=true,powered=false]");

        assertEquals(upper.withProperty("open", "true"), ChunkTracker.connectUpperDoor(upper, lower));
        assertEquals(upper, ChunkTracker.connectUpperDoor(upper, BlockState.fromString("minecraft:iron_door[half=lower,open=true]")));
    }

    @Test
    void customCarrierLightingIsIsolatedFromVanillaAndOtherSessions() {
        final byte[] vanillaEmission = {0, 0, 0, 0};
        final byte[] vanillaOpacity = {0, 15, 15, 15};
        final CustomBlockVisual lamp = new CustomBlockVisual("test:lamp", 1, "test_texture", "{}", "alpha_test", List.of(), List.of(), false, 12, 0, java.util.Map.of(), java.util.Map.of(), CustomBlockOffset.NONE);
        final CustomBlockVisual clipped = new CustomBlockVisual("test:invalid", 2, "test_texture", "{}", "opaque", List.of(), List.of(), true, 30, -1, java.util.Map.of(), java.util.Map.of(), CustomBlockOffset.NONE);
        final CustomBlockVisual outside = new CustomBlockVisual("test:outside", 99, "test_texture", "{}", "opaque", List.of(), List.of(), true, 15, 15, java.util.Map.of(), java.util.Map.of(), CustomBlockOffset.NONE);
        final List<CustomBlockVisual> visuals = List.of(lamp, clipped, outside);

        final byte[] emission = ChunkTracker.customLightValues(vanillaEmission, visuals, CustomBlockVisual::lightEmission);
        final byte[] opacity = ChunkTracker.customLightValues(vanillaOpacity, visuals, CustomBlockVisual::lightDampening);
        assertArrayEquals(new byte[]{0, 12, 15, 0}, emission);
        assertArrayEquals(new byte[]{0, 0, 0, 15}, opacity);
        assertArrayEquals(new byte[]{0, 0, 0, 0}, vanillaEmission);
        assertArrayEquals(new byte[]{0, 15, 15, 15}, vanillaOpacity);
        assertTrue(ChunkTracker.changesLight(0, 1, emission, opacity));
        assertFalse(ChunkTracker.changesLight(1, 2, vanillaEmission, vanillaOpacity));
    }

    private static BedrockChunkSectionImpl sectionWithBlock(final int blockId) {
        final BedrockChunkSectionImpl section = new BedrockChunkSectionImpl();
        final BedrockDataPalette palette = new BedrockDataPalette();
        palette.addId(blockId);
        section.addPalette(PaletteType.BLOCKS, palette);
        return section;
    }

}
