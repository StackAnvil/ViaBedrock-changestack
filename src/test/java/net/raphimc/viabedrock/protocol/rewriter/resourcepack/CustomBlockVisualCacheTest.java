/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.rewriter.resourcepack;

import com.viaversion.nbt.tag.CompoundTag;
import net.raphimc.viabedrock.api.model.CustomBlockOffset;
import net.raphimc.viabedrock.api.model.CustomBlockVisual;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.model.BlockProperties;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class CustomBlockVisualCacheTest {

    @TempDir
    Path directory;

    @Test
    void memoryAndReopenedDiskReuseCompleteImmutableVisuals() {
        final var original = snapshot("probe:block");
        final String key = "a".repeat(64);
        final var store = new CustomBlockVisualCache.Store(1 << 20, 1 << 20, 2);
        assertEquals(original, store.get(key, this.directory, () -> original));
        final var memory = store.get(key, this.directory, () -> {
            throw new AssertionError("Recompiled a memory hit");
        });
        assertThrows(UnsupportedOperationException.class, () -> memory.visuals().clear());
        assertThrows(UnsupportedOperationException.class, () -> memory.mappings().put("another:block", 3));
        assertThrows(UnsupportedOperationException.class, () -> memory.visuals().get(3).textures().clear());
        final var reopened = new CustomBlockVisualCache.Store(1 << 20, 1 << 20, 2).get(key, this.directory, () -> {
            throw new AssertionError("Recompiled a disk hit");
        });
        assertEquals(original, reopened);
    }

    @Test
    void evictedCorruptAndUnavailableEntriesCompileFromCurrentInputs() throws Exception {
        final String first = "a".repeat(64);
        final String second = "b".repeat(64);
        final var store = new CustomBlockVisualCache.Store(0, 1 << 20, 1);
        store.get(first, this.directory, () -> snapshot("probe:first"));
        store.get(second, this.directory, () -> snapshot("probe:second"));
        assertFalse(Files.exists(this.directory.resolve(first + ".bin")));
        Files.write(this.directory.resolve(second + ".bin"), new byte[]{1, 2, 3});
        final var builds = new AtomicInteger();
        assertEquals(snapshot("probe:current"), store.get(second, this.directory, () -> {
            builds.incrementAndGet();
            return snapshot("probe:current");
        }));
        assertEquals(1, builds.get());
        final Path unavailable = this.directory.resolve("file");
        Files.write(unavailable, new byte[]{1});
        assertEquals(snapshot("probe:available"), store.get(first, unavailable, () -> snapshot("probe:available")));
    }

    @Test
    void changedDefinitionsResourcesAndCarrierRegistrationsCannotReuseOldVisuals() throws Exception {
        final ResourcePackStorage storage = storage(1);
        final var properties = new CompoundTag();
        properties.putInt("typed", 1);
        final var changedType = new CompoundTag();
        changedType.putByte("typed", (byte) 1);
        final var first = new BlockProperties[]{new BlockProperties("probe:block", properties)};
        final var second = new BlockProperties[]{new BlockProperties("probe:block", changedType)};
        final var store = new CustomBlockVisualCache.Store(1 << 20, 0, 8);
        final String originalKey = CustomBlockVisualCache.fingerprint(storage, first, List.of(3));
        store.get(originalKey, null, () -> snapshot("probe:original"));
        for (final String key : List.of(CustomBlockVisualCache.fingerprint(storage, second, List.of(3)),
                CustomBlockVisualCache.fingerprint(storage(2), first, List.of(3)),
                CustomBlockVisualCache.fingerprint(storage, first, List.of(4)))) {
            assertEquals(snapshot("probe:changed"), store.get(key, null, () -> snapshot("probe:changed")));
        }
        assertEquals(snapshot("probe:original"), store.get(originalKey, null, () -> {
            throw new AssertionError("Recompiled unchanged inputs");
        }));
    }

    @Test
    void snapshotDoesNotRetainMutableInputMaps() {
        final var source = snapshot("probe:block");
        final var visuals = new HashMap<>(source.visuals());
        final var mappings = new HashMap<>(source.mappings());
        final var retained = new CustomBlockVisualCache.Snapshot(visuals, mappings);
        visuals.clear();
        mappings.clear();
        assertEquals(source, retained);
    }

    private static CustomBlockVisualCache.Snapshot snapshot(final String name) {
        final var visual = new CustomBlockVisual(name, 3, "tile", "{\"elements\":[]}", "alpha_test",
                List.of(new CustomBlockVisual.Box(0, 0, 0, 1, .5, 1)), List.of(), false, 2, 3,
                Map.of("all", "tile"), Map.of("all", "alpha_test"), CustomBlockOffset.NONE);
        return new CustomBlockVisualCache.Snapshot(Map.of(3, visual), Map.of(name, 3));
    }

    private static ResourcePackStorage storage(final int pixel) {
        final var content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"name\":\"cache\",\"uuid\":\"20bf2796-63a5-405d-9c62-ef01507c580a\",\"version\":[1,0,0]}}");
        content.put("textures/blocks/probe.png", new byte[]{(byte) pixel});
        return new ResourcePackStorage(List.of(new ResourcePack(content)));
    }

}
