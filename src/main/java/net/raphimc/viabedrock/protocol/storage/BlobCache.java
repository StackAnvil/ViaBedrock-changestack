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

import net.pistonmaster.stackanvil.blobcache.BlobRequests;

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.StoredObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import net.jpountz.xxhash.XXHash64;
import net.jpountz.xxhash.XXHashFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.provider.BlobCacheProvider;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

public class BlobCache extends StoredObject {

    private static final XXHash64 XXHASH64 = XXHashFactory.fastestInstance().hash64();

    private final BlobRequests requests = new BlobRequests(this::hasBlob,
            hash -> Via.getManager().getProviders().get(BlobCacheProvider.class).getBlob(hash));

    public BlobCache(final UserConnection user) {
        super(user);
    }

    public void tick() {
        this.requests.flush((missingSubSet, ackedSubSet) -> {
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
        });
    }

    public void addBlob(final long hash, final byte[] blob) {
        this.addBlobs(Map.of(hash, blob));
    }

    public void addBlobs(final Map<Long, byte[]> blobs) {
        final BlobCacheProvider provider = Via.getManager().getProviders().get(BlobCacheProvider.class);
        this.requests.accept(blobs, blob -> XXHASH64.hash(blob, 0, blob.length, 0), provider::addBlob);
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
        return this.requests.getBlob(acknowledge, hashes);
    }

}
