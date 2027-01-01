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

import net.pistonmaster.stackanvil.packs.DownloadBudget;

import com.viaversion.viaversion.api.connection.StorableObject;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.ZipContent;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PackType;

import java.util.HashMap;
import java.util.Map;

public class ResourcePackDownloadTracker implements StorableObject {

    // Far above the largest recorded server pack archive, about 65 MB.
    private static final long MAX_DOWNLOADED_BYTES = 1L << 30;

    private final Map<String, Download> downloads = new HashMap<>();
    private final DownloadBudget budget;
    private volatile Progress progress;

    public ResourcePackDownloadTracker() {
        this(MAX_DOWNLOADED_BYTES);
    }

    ResourcePackDownloadTracker(final long maxDownloadedBytes) {
        this.budget = new DownloadBudget(maxDownloadedBytes);
    }

    /** Allocates a server-declared pack only while every pack of the connection stays within the download budget. */
    public Download add(final String key, final long size, final long chunkSize, final byte[] hash, final boolean premium, final PackType type) {
        if (chunkSize <= 0) {
            throw new IllegalStateException("Invalid resource pack chunk size");
        }
        if (size <= 0 || size > Integer.MAX_VALUE) {
            throw new IllegalStateException("Invalid resource pack size");
        }
        final Download replaced = this.downloads.get(key);
        final long delta = size - (replaced != null ? replaced.data().length : 0);
        if (delta > 0) {
            this.reserve(delta);
        }
        final int chunks = Math.toIntExact(Math.ceilDiv(size, chunkSize));
        final Download download = new Download(hash, premium, type, chunkSize, new boolean[chunks], new byte[Math.toIntExact(size)]);
        if (delta < 0) {
            this.release(-delta);
        }
        this.downloads.put(key, download);
        download.tracker = this;
        final Progress previous = this.progress;
        if (previous == null) {
            this.progress = new Progress(0, 1, 0, size);
        } else if (replaced == null) {
            this.progress = new Progress(previous.completed, previous.total + 1, previous.receivedBytes, previous.totalBytes + size);
        } else {
            replaced.tracker = null;
            this.progress = new Progress(previous.completed - (replaced.isComplete() ? 1 : 0), previous.total,
                    previous.receivedBytes - replaced.receivedBytes, previous.totalBytes + delta);
        }
        return download;
    }

    /** Counts pack bytes that this connection keeps, including packs downloaded over HTTP. */
    public void reserve(final long bytes) {
        this.budget.reserve(bytes);
    }

    public void release(final long bytes) {
        this.budget.release(bytes);
    }

    public Download get(final String key) {
        return this.downloads.get(key);
    }

    /** The event loop publishes only immutable counts to the connecting screen. */
    public Progress progress() {
        return this.progress;
    }

    public void remove(final String key) {
        final Download removed = this.downloads.remove(key);
        if (removed == null) {
            return;
        }
        removed.tracker = null;
        if (this.downloads.isEmpty()) {
            this.progress = null;
        } else if (!removed.isComplete()) {
            final Progress previous = this.progress;
            this.progress = new Progress(previous.completed, previous.total - 1, previous.receivedBytes - removed.receivedBytes,
                    previous.totalBytes - removed.data().length);
        }
    }

    public record Progress(int completed, int total, long receivedBytes, long totalBytes) {
    }

    /** Chunk assembly is owned by the event loop; a completed buffer is read only by its decoder. */
    public static final class Download extends PackDownload<PackType> {

        private ResourcePackDownloadTracker tracker;
        private long receivedBytes;
        private boolean repeatedChunk;
        private boolean truncated;

        public Download(final byte[] hash, final boolean premium, final PackType type, final long chunkSize, final boolean[] receivedChunks, final byte[] data) {
            super(hash, premium, type, chunkSize, receivedChunks, data);
        }

        /** The wire queue counts retransmissions, but a repeated index prevents ordered completion. */
        public boolean acceptNetworkChunk(final long chunk, final byte[] data) {
            if (chunk < 0 || chunk >= this.receivedChunks().length) {
                throw new IndexOutOfBoundsException("Invalid resource pack chunk index");
            }
            final int index = (int) chunk;
            if (this.repeatedChunk || this.receivedChunks()[index]) {
                this.repeatedChunk = true;
                this.recordProgress(data.length, false);
                return false;
            }

            // Bedrock reports truncation after draining the queue. Do not copy or decode a short range.
            final long expected = Math.min(this.chunkSize(), this.data().length - chunk * this.chunkSize());
            if (data.length < expected) {
                this.truncated = true;
                return this.finishReceipt(data.length, this.recordReceipt(index));
            }
            return this.acceptDataChunk(chunk, data);
        }

        @Override
        public boolean isComplete() {
            return !this.truncated && !this.repeatedChunk && super.isComplete();
        }

        @Override
        public boolean acceptDataChunk(final long chunk, final byte[] data) {
            return this.finishReceipt(data.length, super.acceptDataChunk(chunk, data));
        }

        private boolean finishReceipt(final int bytes, final boolean last) {
            if (last && this.truncated) {
                throw new IndexOutOfBoundsException("Incomplete resource pack chunk");
            }
            final boolean complete = last && !this.repeatedChunk;
            this.recordProgress(bytes, complete);
            return complete;
        }

        private void recordProgress(final int bytes, final boolean complete) {
            this.receivedBytes += bytes;
            if (this.tracker != null) {
                final Progress previous = this.tracker.progress;
                this.tracker.progress = new Progress(previous.completed + (complete ? 1 : 0), previous.total,
                        previous.receivedBytes + bytes, previous.totalBytes);
            }
        }

        /** Retained for integrations using synchronous decoding. */
        public ResourcePack processDataChunk(final long chunk, final byte[] data) {
            return this.acceptDataChunk(chunk, data) ? this.verifyAndParse() : null;
        }

        public ResourcePack verifyAndParse() {
            this.verify();
            try {
                return new ResourcePack(new ZipContent(this.data()));
            } catch (final Throwable e) {
                throw new RuntimeException("Failed to parse resource pack data", e);
            }
        }

    }

    /** Return a failed HTTP attempt's budget before the game protocol retries the pack. */
    public final class HttpReservation implements AutoCloseable {
        private long bytes;

        public void reserve(final int count) {
            ResourcePackDownloadTracker.this.reserve(count);
            this.bytes += count;
        }

        public void commit() {
            this.bytes = 0;
        }

        @Override
        public void close() {
            ResourcePackDownloadTracker.this.release(this.bytes);
            this.bytes = 0;
        }
    }

}
