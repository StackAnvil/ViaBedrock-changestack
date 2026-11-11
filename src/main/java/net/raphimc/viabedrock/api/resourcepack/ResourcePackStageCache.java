/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack;

import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Reuses pure conversion output between conversions of one accepted resource stack.
 * Each owner sees only its own outputs. All owners share one byte budget, so idle joins cannot accumulate archives.
 */
public final class ResourcePackStageCache implements AutoCloseable {

    private static final Store SHARED = new Store(128L * 1024 * 1024, 64);
    private final Store store;
    private boolean closed;

    public ResourcePackStageCache() {
        this(SHARED);
    }

    ResourcePackStageCache(final Store store) {
        this.store = store;
    }

    /**
     * Returns an independent copy of the stage output. The producer must depend only on the owner's accepted resources
     * and must not change converter metadata, because a cache hit skips it.
     */
    public Content get(final String stage, final Supplier<Content> producer) {
        final Key key = new Key(this, stage);
        final Snapshot cached;
        synchronized (this.store) {
            cached = this.closed ? null : this.store.outputs.get(key);
        }
        if (cached != null) {
            return copy(cached.content());
        }
        final Content result = producer.get();
        final long bytes = retainedBytes(result);
        if (bytes > this.store.maxBytes) {
            return result;
        }
        final Snapshot snapshot = new Snapshot(copy(result), bytes);
        synchronized (this.store) {
            if (this.closed) {
                return result;
            }
            final Snapshot previous = this.store.outputs.put(key, snapshot);
            this.store.bytes += bytes - (previous == null ? 0 : previous.bytes());
            final var eldest = this.store.outputs.values().iterator();
            while (this.store.bytes > this.store.maxBytes || this.store.outputs.size() > this.store.maxOutputs) {
                this.store.bytes -= eldest.next().bytes();
                eldest.remove();
            }
        }
        return result;
    }

    /** Releases this owner's outputs. Later results are returned but not retained. */
    @Override
    public void close() {
        synchronized (this.store) {
            this.closed = true;
            final var entries = this.store.outputs.entrySet().iterator();
            while (entries.hasNext()) {
                final var entry = entries.next();
                if (entry.getKey().owner() == this) {
                    this.store.bytes -= entry.getValue().bytes();
                    entries.remove();
                }
            }
        }
    }

    private static long retainedBytes(final Content content) {
        long bytes = 256;
        for (final String path : content.getFilesDeep("", "")) {
            bytes += 128L + 2L * path.length() + content.get(path).length;
        }
        return bytes;
    }

    private static Content copy(final Content content) {
        final Content copy = new InMemoryContent();
        for (final String path : content.getFilesDeep("", "")) {
            final byte[] bytes = content.get(path).clone();
            if (content.isStored(path)) {
                copy.putStored(path, bytes);
            } else {
                copy.put(path, bytes);
            }
        }
        return copy;
    }

    static final class Store {

        private final long maxBytes;
        private final int maxOutputs;
        private final Map<Key, Snapshot> outputs = new LinkedHashMap<>(16, 0.75F, true);
        private long bytes;

        Store(final long maxBytes, final int maxOutputs) {
            this.maxBytes = maxBytes;
            this.maxOutputs = maxOutputs;
        }

        synchronized long retainedBytes() {
            return this.bytes;
        }

    }

    private record Key(ResourcePackStageCache owner, String stage) {
    }

    private record Snapshot(Content content, long bytes) {
    }

}
