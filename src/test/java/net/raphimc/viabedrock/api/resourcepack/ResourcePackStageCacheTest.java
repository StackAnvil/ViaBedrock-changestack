/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack;

import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ResourcePackStageCacheTest {

    @Test
    void secondConversionReusesStoredArchiveWithoutSharingMutableBytes() {
        final ResourcePackStageCache cache = new ResourcePackStageCache(new ResourcePackStageCache.Store(1024 * 1024, 8));
        final AtomicInteger encoded = new AtomicInteger();

        final Content first = cache.get("native", () -> archive(encoded, 1));
        first.get("archive.bin")[0] = 9;
        final Content second = cache.get("native", () -> archive(encoded, 2));

        assertEquals(1, encoded.get());
        assertArrayEquals(new byte[]{1, 2, 3}, second.get("archive.bin"));
        assertTrue(second.isStored("archive.bin"));
        assertFalse(second.isStored("plain.json"));
        second.get("archive.bin")[0] = 8;
        assertArrayEquals(new byte[]{1, 2, 3}, cache.get("native", () -> archive(encoded, 3)).get("archive.bin"));
    }

    @Test
    void separateResourceStacksNeverShareOutputsAndClosedStacksRetainNothing() {
        final ResourcePackStageCache.Store store = new ResourcePackStageCache.Store(1024 * 1024, 8);
        final ResourcePackStageCache initial = new ResourcePackStageCache(store);
        final ResourcePackStageCache transferred = new ResourcePackStageCache(store);
        final AtomicInteger encoded = new AtomicInteger();

        initial.get("native", () -> archive(encoded, 1));
        assertArrayEquals(new byte[]{2, 2, 3}, transferred.get("native", () -> archive(encoded, 2)).get("archive.bin"));
        initial.close();
        initial.get("native", () -> archive(encoded, 3));
        transferred.close();

        assertEquals(3, encoded.get());
        assertEquals(0, store.retainedBytes());
    }

    @Test
    void sharedBudgetEvictsTheLeastRecentlyUsedOutputAndSkipsOversizedOutputs() {
        final ResourcePackStageCache.Store store = new ResourcePackStageCache.Store(1500, 8);
        final ResourcePackStageCache first = new ResourcePackStageCache(store);
        final ResourcePackStageCache second = new ResourcePackStageCache(store);
        final AtomicInteger encoded = new AtomicInteger();

        first.get("native", () -> sized(encoded, 300));
        second.get("native", () -> sized(encoded, 300));
        first.get("native", () -> sized(encoded, 300));
        first.get("ui", () -> sized(encoded, 300));
        first.get("native", () -> sized(encoded, 300));
        second.get("native", () -> sized(encoded, 300));
        first.get("large", () -> sized(encoded, 2000));
        first.get("large", () -> sized(encoded, 2000));

        assertEquals(6, encoded.get());
        assertTrue(store.retainedBytes() <= 1500);
    }

    private static Content archive(final AtomicInteger encoded, final int first) {
        encoded.incrementAndGet();
        final Content content = new InMemoryContent();
        content.putStored("archive.bin", new byte[]{(byte) first, 2, 3});
        content.put("plain.json", new byte[]{'{', '}'});
        return content;
    }

    private static Content sized(final AtomicInteger encoded, final int size) {
        encoded.incrementAndGet();
        final Content content = new InMemoryContent();
        content.putStored("a", new byte[size]);
        return content;
    }

}
