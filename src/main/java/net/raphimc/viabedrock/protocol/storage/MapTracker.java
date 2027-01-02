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
import net.pistonmaster.stackanvil.maps.MapPixels;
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
            // Bedrock restarts at zoom zero if the last member would exceed zoom four.
            final int base = scale != null && scale + creationMapIds.size() <= 5 ? scale : 0;
            for (int i = creationMapIds.size() - 1; i >= 0; i--) {
                final long member = creationMapIds.get(i);
                if (member != bedrockId) {
                    this.storeData(member, dimension, locked, origin, (byte) (base + i), null);
                }
            }
        }
        return this.storeData(bedrockId, dimension, locked, origin, scale, creationMapIds);
    }

    private MapData storeData(final long bedrockId, final byte dimension, final boolean locked,
                              final BlockPosition origin, final Byte scale, final List<Long> creationMapIds) {
        final MapData previous = this.maps.get(bedrockId);
        // A false lock bit on a later update does not unlock that map ID.
        final boolean keepLocked = locked || previous != null && previous.locked();
        final MapData data = new MapData(dimension, keepLocked, origin,
                scale != null ? scale : previous != null ? previous.scale() : null,
                creationMapIds != null ? creationMapIds : previous != null ? previous.creationMapIds() : List.of());
        if (previous != null && (previous.dimension() != dimension || !previous.origin().equals(origin)
                || previous.javaScale() != data.javaScale())) {
            this.clientPixels.remove(bedrockId);
            this.pendingUploads.remove(bedrockId);
        } else if (data.locked() && !this.pendingUploads.contains(bedrockId)) {
            // Locking stops new painting but preserves an upload queued before this tick.
            this.clientPixels.remove(bedrockId);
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

    // Return the original rectangle unless client terrain also changes the displayed map.
    public int[] applyPixels(final long bedrockId, final MapData map, final int startX, final int startY, final int width, final int[] pixels) {
        if (!this.clientSideGeneration || map.locked() || width <= 0 || pixels.length == 0) {
            return pixels;
        }
        final ClientPixels client = this.clientPixels.computeIfAbsent(bedrockId, id -> new ClientPixels());
        if (client.complete) {
            return pixels;
        }

        final int[] texture = client.applyRectangle(startX, startY, width, pixels);
        boolean changed = false;
        if (containsBlank(pixels, true)) {
            // Bedrock paints a separate full-sized layer. A fresh client pixel wins once,
            // even over an opaque server color. Later server updates to that cell win.
            final int[] colors = client.colors != null ? client.colors : new int[texture.length];
            final BitSet fresh = MapTerrain.paint(this.user(), map, colors, client.merged);
            for (int i = fresh.nextSetBit(0); i >= 0; i = fresh.nextSetBit(i + 1)) {
                if (colors[i] == 0 || colors[i] == 0xFF000000) {
                    continue;
                }
                changed |= texture[i] != colors[i];
                texture[i] = colors[i];
                client.merged.set(i);
                client.unsent.set(i);
                client.colors = colors;
            }
            // A repeat may clear the pending flag without discarding unsent pixels.
            if (changed) {
                this.pendingUploads.add(bedrockId);
            } else {
                this.pendingUploads.remove(bedrockId);
            }
        }
        // Opaque black triggers painting but only zero keeps the texture incomplete.
        client.complete = !containsBlank(texture, false);
        if (client.complete) {
            client.texture = null;
        }
        return changed ? texture : pixels;
    }

    private static boolean containsBlank(final int[] pixels, final boolean includeBlack) {
        for (int color : pixels) {
            if (color == 0 || includeBlack && color == 0xFF000000) {
                return true;
            }
        }
        return false;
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
            if (this.maps.get(id).locked()) {
                this.clientPixels.remove(id);
            }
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
        private int[] texture;

        private int[] applyRectangle(final int startX, final int startY, final int width, final int[] pixels) {
            if (pixels.length == MapPixels.SIDE * MapPixels.SIDE) {
                this.texture = pixels;
            } else {
                if (this.texture == null) {
                    this.texture = new int[MapPixels.SIDE * MapPixels.SIDE];
                }
                for (int i = 0, row = startY; i < pixels.length; i += width, row++) {
                    System.arraycopy(pixels, i, this.texture, row * MapPixels.SIDE + startX, width);
                }
            }
            return this.texture;
        }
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
