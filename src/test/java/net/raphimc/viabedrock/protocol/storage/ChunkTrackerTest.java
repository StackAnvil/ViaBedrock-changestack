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

import com.google.common.collect.HashBiMap;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.chunks.PaletteType;
import com.viaversion.viaversion.libs.fastutil.longs.LongLinkedOpenHashSet;
import net.raphimc.viabedrock.api.chunk.BedrockBlockEntity;
import net.raphimc.viabedrock.api.chunk.datapalette.BedrockDataPalette;
import net.raphimc.viabedrock.api.chunk.light.ChunkLight;
import net.raphimc.viabedrock.api.chunk.section.BedrockChunkSectionImpl;
import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.api.model.CustomBlockOffset;
import net.raphimc.viabedrock.api.model.CustomBlockVisual;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ChunkTrackerTest {

    @Test
    void slowResultDeliveryBoundsRetainedLightJobsAcrossRepeatedSubmissionBursts() {
        final Semaphore slots = new Semaphore(2);
        final ManualExecutor workers = new ManualExecutor();
        final ManualExecutor completion = new ManualExecutor();
        final AtomicInteger applied = new AtomicInteger();
        for (int burst = 0; burst < 32; burst++) {
            for (int submission = 0; submission < 1000; submission++) {
                final var task = ChunkTracker.LightUpdateTask.reserve(slots);
                if (task != null) {
                    task.execute(workers, completion, () -> new ChunkLight(24, true), (_, error) -> {
                        assertNull(error);
                        applied.incrementAndGet();
                    });
                }
                workers.drain();
                assertEquals(0, workers.tasks.size());
                assertTrue(completion.tasks.size() <= 2);
            }
            assertEquals(0, slots.availablePermits());
            assertEquals(2, completion.tasks.size());
            completion.drain();
            assertEquals(2, slots.availablePermits());
            assertEquals((burst + 1) * 2, applied.get());
        }
    }

    @Test
    void abandonedTrackerResultsReleaseCapacityAfterDeliveryWithoutApplyingOldLight() {
        final Semaphore slots = new Semaphore(1);
        final ManualExecutor workers = new ManualExecutor();
        final ManualExecutor completion = new ManualExecutor();
        final AtomicBoolean currentTracker = new AtomicBoolean(true);
        final AtomicInteger applied = new AtomicInteger();
        final var task = ChunkTracker.LightUpdateTask.reserve(slots);
        task.execute(workers, completion, () -> new ChunkLight(24, true), (_, _) -> {
            if (currentTracker.get()) {
                applied.incrementAndGet();
            }
        });
        workers.drain();
        currentTracker.set(false); // Disconnect or a replaced dimension tracker discards this result.
        assertNull(ChunkTracker.LightUpdateTask.reserve(slots));
        completion.drain();
        assertEquals(0, applied.get());
        assertEquals(1, slots.availablePermits());
        task.close(); // Cleanup after a failed submit cannot release the same capacity twice.
        assertEquals(1, slots.availablePermits());
        final var replacement = ChunkTracker.LightUpdateTask.reserve(slots);
        replacement.execute(workers, completion, () -> new ChunkLight(24, false), (_, _) -> applied.incrementAndGet());
        workers.drain();
        completion.drain();
        assertEquals(1, applied.get());
        assertEquals(1, slots.availablePermits());
    }

    @Test
    void calculationFailureAndRejectedExecutorsReturnExactlyOnePermit() {
        final Semaphore slots = new Semaphore(1);
        final ManualExecutor workers = new ManualExecutor();
        final ManualExecutor completion = new ManualExecutor();
        final RuntimeException failure = new IllegalStateException();
        final var failed = ChunkTracker.LightUpdateTask.reserve(slots);
        failed.execute(workers, completion, () -> {
            throw failure;
        }, (light, error) -> {
            assertNull(light);
            assertSame(failure, error);
        });
        workers.drain();
        assertEquals(0, slots.availablePermits());
        completion.drain();
        assertEquals(1, slots.availablePermits());

        final Executor rejected = _ -> {
            throw new RejectedExecutionException();
        };
        final var rejectedWorker = ChunkTracker.LightUpdateTask.reserve(slots);
        assertThrows(RejectedExecutionException.class,
                () -> rejectedWorker.execute(rejected, completion, () -> new ChunkLight(24, false), (_, _) -> { }));
        assertEquals(1, slots.availablePermits());
        final var rejectedCompletion = ChunkTracker.LightUpdateTask.reserve(slots);
        rejectedCompletion.execute(workers, rejected, () -> new ChunkLight(24, false), (_, _) -> { });
        assertThrows(RejectedExecutionException.class, workers::drain);
        assertEquals(1, slots.availablePermits());
        final var failedApplication = ChunkTracker.LightUpdateTask.reserve(slots);
        assertThrows(IllegalStateException.class, () -> failedApplication.execute(Runnable::run, Runnable::run,
                () -> new ChunkLight(24, false), (_, _) -> {
                    throw failure;
                }));
        assertEquals(1, slots.availablePermits());
    }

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

    @Test
    void predictionCorrectionsRetainShulkerBoxTileFacing() throws Exception {
        final var mappings = BedrockProtocol.MAPPINGS.getClass().getDeclaredField("javaBlockStates");
        mappings.setAccessible(true);
        final Object previous = mappings.get(BedrockProtocol.MAPPINGS);
        final var down = BlockState.fromString("minecraft:red_shulker_box[facing=down]");
        final var west = down.withProperty("facing", "west");
        try {
            mappings.set(BedrockProtocol.MAPPINGS, HashBiMap.create(java.util.Map.of(down, 10, west, 11)));
            final var chunks = mock(ChunkTracker.class);
            final var position = new BlockPosition(2, 64, 3);
            final var section = new BedrockChunkSectionImpl();
            final var palette = new BedrockDataPalette();
            palette.addId(7);
            section.addPalette(PaletteType.BLOCKS, palette);
            when(chunks.getChunkSection(position)).thenReturn(section);
            when(chunks.getJavaBlockState(section, 2, 0, 3)).thenReturn(10);
            doCallRealMethod().when(chunks).getJavaBlockState(position);
            assertEquals(10, chunks.getJavaBlockState(position));
            when(chunks.getBlockEntity(position)).thenReturn(new BedrockBlockEntity(position, null));
            assertEquals(10, chunks.getJavaBlockState(position));
            final var tag = new CompoundTag();
            tag.putByte("facing", (byte) 4);
            when(chunks.getBlockEntity(position)).thenReturn(new BedrockBlockEntity(position, tag));
            assertEquals(11, chunks.getJavaBlockState(position));
            tag.putByte("facing", (byte) 0);
            assertEquals(10, chunks.getJavaBlockState(position));
        } finally {
            mappings.set(BedrockProtocol.MAPPINGS, previous);
        }
    }

    private static final class ManualExecutor implements Executor {

        private final Queue<Runnable> tasks = new ArrayDeque<>();

        @Override
        public void execute(final Runnable task) {
            this.tasks.add(task);
        }

        private void drain() {
            while (!this.tasks.isEmpty()) {
                this.tasks.remove().run();
            }
        }

    }

}
