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

import com.viaversion.viaversion.api.connection.StoredObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.libs.fastutil.longs.LongOpenHashSet;
import com.viaversion.viaversion.libs.fastutil.longs.LongSet;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.util.BitSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MapTracker extends StoredObject {

    private final Map<Long, Integer> javaIds = new HashMap<>();
    private final Map<Long, MapData> maps = new HashMap<>();
    private final LongSet createdMaps = new LongOpenHashSet();
    private final LongSet requestedMaps = new LongOpenHashSet();
    private final Map<Long, ClientPixels> clientPixels = new HashMap<>();
    private final Set<Long> pendingUploads = new LinkedHashSet<>();
    private boolean clientSideGeneration;
    private int nextJavaId;

    public MapTracker(final UserConnection user) {
        super(user);
    }

    public MapData updateData(final long bedrockId, final byte dimension, final boolean locked,
                              final BlockPosition origin, final Byte scale, final List<Long> creationMapIds) {
        if (creationMapIds != null) {
            this.createdMaps.addAll(creationMapIds);
        }
        final MapData previous = this.maps.get(bedrockId);
        // A false lock bit on a later update does not unlock that map ID.
        final boolean keepLocked = locked || previous != null && previous.locked();
        final MapData data = new MapData(dimension, keepLocked, origin,
                scale != null ? scale : previous != null ? previous.scale() : null,
                creationMapIds != null ? creationMapIds : previous != null ? previous.creationMapIds() : List.of());
        if (previous != null && (previous.dimension() != dimension || !previous.origin().equals(origin)
                || previous.javaScale() != data.javaScale() || data.locked())) {
            this.clientPixels.remove(bedrockId);
            this.pendingUploads.remove(bedrockId);
        }
        this.maps.put(bedrockId, data);
        return data;
    }

    public void setClientSideGeneration(final boolean clientSideGeneration) {
        this.clientSideGeneration = clientSideGeneration;
        if (!clientSideGeneration) {
            this.pendingUploads.clear();
            this.clientPixels.clear();
        }
    }

    public void paintMissingPixels(final long bedrockId, final MapData map, final int[] pixels) {
        if (!this.clientSideGeneration || map.locked()) {
            return;
        }
        final ClientPixels client = this.clientPixels.computeIfAbsent(bedrockId, id -> new ClientPixels());
        if (client.complete) {
            return;
        }

        final BitSet changed = MapTerrain.paint(this.user(), map, pixels, client.merged);
        client.complete = true;
        for (final int color : pixels) {
            if (color == 0) {
                client.complete = false;
                break;
            }
        }
        // Each merge replaces the pending flag. A repeat before the next tick can suppress
        // the upload, but its unsent pixels still belong to the next successful merge.
        if (changed.isEmpty()) {
            if (!client.complete) {
                this.pendingUploads.remove(bedrockId);
            }
            return;
        }
        client.merged.or(changed);
        if (client.colors == null) {
            client.colors = new int[pixels.length];
        }
        for (int i = changed.nextSetBit(0); i >= 0; i = changed.nextSetBit(i + 1)) {
            client.colors[i] = pixels[i];
        }
        client.unsent.or(changed);
        this.pendingUploads.add(bedrockId);
    }

    public void sendPendingPixels() {
        for (final long id : this.pendingUploads) {
            final ClientPixels client = this.clientPixels.get(id);
            final PacketWrapper request = PacketWrapper.create(ServerboundBedrockPackets.MAP_INFO_REQUEST, this.user());
            request.write(BedrockTypes.VAR_LONG, id);
            request.write(BedrockTypes.UNSIGNED_INT_LE, (long) client.unsent.cardinality());
            for (int i = client.unsent.nextSetBit(0); i >= 0; i = client.unsent.nextSetBit(i + 1)) {
                request.write(BedrockTypes.INT_LE, client.colors[i]);
                request.write(BedrockTypes.UNSIGNED_SHORT_LE, i);
            }
            request.sendToServer(BedrockProtocol.class);
            client.unsent.clear();
            client.colors = null;
        }
        this.pendingUploads.clear();
    }

    public MapData mapData(final long bedrockId) {
        return this.maps.get(bedrockId);
    }

    public List<Long> creationMapIds(final long bedrockId) {
        final MapData current = this.maps.get(bedrockId);
        if (current != null && current.creationMapIds().contains(bedrockId)) {
            return current.creationMapIds();
        }
        for (final MapData data : this.maps.values()) {
            if (data.creationMapIds().contains(bedrockId)) {
                return data.creationMapIds();
            }
        }
        return List.of();
    }

    public int javaId(final long bedrockId) {
        final Integer existingId = this.javaIds.get(bedrockId);
        if (existingId != null) {
            return existingId;
        }

        final int javaId = this.nextJavaId++;
        this.javaIds.put(bedrockId, javaId);
        return javaId;
    }

    public boolean isCreated(final long bedrockId) {
        return this.createdMaps.contains(bedrockId);
    }

    public int itemJavaId(final long bedrockId) {
        this.requestMap(bedrockId);
        return this.javaId(bedrockId);
    }

    public void requestMap(final long bedrockId) {
        if (!this.requestedMaps.contains(bedrockId)) {
            final PacketWrapper request = PacketWrapper.create(ServerboundBedrockPackets.MAP_INFO_REQUEST, this.user());
            request.write(BedrockTypes.VAR_LONG, bedrockId);
            request.write(BedrockTypes.UNSIGNED_INT_LE, 0L); // client pixel count
            request.sendToServer(BedrockProtocol.class);
            this.requestedMaps.add(bedrockId);
        }
    }

    private static final class ClientPixels {
        private final BitSet merged = new BitSet();
        private final BitSet unsent = new BitSet();
        private int[] colors;
        private boolean complete;
    }

    public record MapData(byte dimension, boolean locked, BlockPosition origin, Byte scale, List<Long> creationMapIds) {

        public MapData {
            creationMapIds = List.copyOf(creationMapIds);
        }

        public byte javaScale() {
            return this.scale != null ? this.scale : 0;
        }

    }

}
