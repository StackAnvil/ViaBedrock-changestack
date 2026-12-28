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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.StoredObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.libs.fastutil.longs.Long2ObjectMap;
import com.viaversion.viaversion.libs.fastutil.longs.Long2ObjectOpenHashMap;
import com.viaversion.viaversion.libs.fastutil.longs.LongArrayList;
import com.viaversion.viaversion.libs.fastutil.longs.LongList;
import net.jpountz.xxhash.XXHash64;
import net.jpountz.xxhash.XXHashFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.provider.BlobCacheProvider;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public class BlobCache extends StoredObject {

    private static final XXHash64 XXHASH64 = XXHashFactory.fastestInstance().hash64();

    private final Long2ObjectMap<CompletableFuture<byte[]>> pending = new Long2ObjectOpenHashMap<>();
    private final LongList missing = new LongArrayList();
    private final LongList acked = new LongArrayList();

    public BlobCache(final UserConnection user) {
        super(user);
    }

    public void tick() {
        if (this.missing.isEmpty() && this.acked.isEmpty()) {
            return;
        }

        final LongList missingSubSet = this.missing.subList(0, Math.min(1024, this.missing.size()));
        final LongList ackedSubSet = this.acked.subList(0, Math.min(1024, this.acked.size()));

        final PacketWrapper clientCacheBlobStatus = PacketWrapper.create(ServerboundBedrockPackets.CLIENT_CACHE_BLOB_STATUS, this.user());
        clientCacheBlobStatus.write(BedrockTypes.UNSIGNED_VAR_INT, missingSubSet.size()); // missing blob count
        for (long hash : missingSubSet) {
            clientCacheBlobStatus.write(BedrockTypes.LONG_LE, hash); // missing blob hash
        }
        clientCacheBlobStatus.write(BedrockTypes.UNSIGNED_VAR_INT, ackedSubSet.size()); // acked blob count
        for (long hash : ackedSubSet) {
            clientCacheBlobStatus.write(BedrockTypes.LONG_LE, hash); // acked blob hash
        }
        clientCacheBlobStatus.sendToServer(BedrockProtocol.class);

        missingSubSet.clear();
        ackedSubSet.clear();
    }

    public void addBlob(final long hash, final byte[] blob) {
        this.addBlobs(Map.of(hash, blob));
    }

    public void addBlobs(final Map<Long, byte[]> blobs) {
        // Validate the entire packet before waking any chunk readers.
        blobs.forEach((hash, blob) -> {
            if (!this.pending.containsKey(hash.longValue())) {
                throw new IllegalStateException("Received unexpected blob: " + hash);
            }
            final long expectedHash = XXHASH64.hash(blob, 0, blob.length, 0);
            if (hash != expectedHash) {
                throw new IllegalStateException("Received blob with unexpected hash: " + hash + " != " + expectedHash);
            }
        });
        final BlobCacheProvider provider = Via.getManager().getProviders().get(BlobCacheProvider.class);
        blobs.forEach((hash, blob) -> {
            provider.addBlob(hash, blob);
            this.acked.add(hash.longValue());
            this.pending.remove(hash.longValue()).complete(blob);
        });
    }

    public boolean hasBlob(final long... hashes) {
        for (long hash : hashes) {
            if (!Via.getManager().getProviders().get(BlobCacheProvider.class).hasBlob(hash)) {
                return false;
            }
        }
        return true;
    }

    public CompletableFuture<byte[]> getBlob(final long... hashes) {
        return this.getBlob(true, hashes);
    }

    public CompletableFuture<byte[]> getBlob(final Long[] hashes) {
        final long[] longs = new long[hashes.length];
        for (int i = 0; i < hashes.length; i++) {
            longs[i] = hashes[i];
        }

        return this.getBlob(true, longs);
    }

    public CompletableFuture<byte[]> getBlob(final boolean acknowledge, final long... hashes) {
        final List<CompletableFuture<byte[]>> waiting = new ArrayList<>();
        for (long hash : hashes) {
            if (this.hasBlob(hash)) {
                if (acknowledge) {
                    this.acked.add(hash);
                }
                continue;
            }

            // Each section can have many readers. Share the request, not a chain of callbacks.
            CompletableFuture<byte[]> request = this.pending.get(hash);
            if (request == null) {
                request = new CompletableFuture<>();
                this.pending.put(hash, request);
                if (acknowledge) {
                    this.missing.add(hash);
                }
            }
            waiting.add(request);
        }
        if (waiting.isEmpty()) {
            return CompletableFuture.completedFuture(this.combine(hashes));
        }
        return CompletableFuture.allOf(waiting.toArray(CompletableFuture[]::new)).thenApply(ignored -> this.combine(hashes));
    }

    private byte[] combine(final long[] hashes) {
        final BlobCacheProvider provider = Via.getManager().getProviders().get(BlobCacheProvider.class);
        final ByteArrayOutputStream output = new ByteArrayOutputStream();
        for (long hash : hashes) {
            output.writeBytes(provider.getBlob(hash));
        }
        return output.toByteArray();
    }

}
