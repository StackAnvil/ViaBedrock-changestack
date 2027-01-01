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

import com.viaversion.nbt.tag.ByteTag;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.IntTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.viaversion.api.connection.StoredObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.GlobalBlockPosition;
import com.viaversion.viaversion.api.minecraft.item.data.LodestoneTracker;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PositionTrackingDBClientRequestPacketPayload_Action;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PositionTrackingDBServerBroadcastPacketPayload_Action;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntConsumer;

/**
 * The client copy of the server's PositionTrackingDB. Lodestone compasses name a record by the
 * {@code trackingHandle} item tag, and the client resolves each unknown handle with one query.
 */
public final class PositionTrackingStorage extends StoredObject {

    public static final String TRACKING_HANDLE_TAG = "trackingHandle";
    private static final int RECORD_VERSION = 1;
    private static final int STATUS_VALID = 0;

    private final Map<Integer, Record> records = new HashMap<>();
    private final IntConsumer requests;

    public PositionTrackingStorage(final UserConnection user) {
        this(user, id -> sendQuery(user, id));
    }

    PositionTrackingStorage(final UserConnection user, final IntConsumer requests) {
        super(user);
        this.requests = requests;
    }

    public static Integer trackingHandle(final CompoundTag itemTag) {
        return itemTag != null && itemTag.get(TRACKING_HANDLE_TAG) instanceof IntTag handle ? handle.asInt() : null;
    }

    /**
     * Returns the Java tracker for a handle. An unresolved, destroyed or unknown record has no
     * target, so the Java needle spins like the native one without a valid record.
     */
    public LodestoneTracker tracker(final int handle) {
        if (handle == 0) {
            return new LodestoneTracker(null, true);
        }
        Record record = this.records.get(handle);
        if (record == null) {
            record = Record.PENDING;
            this.records.put(handle, record);
            this.requests.accept(handle);
        }
        return new LodestoneTracker(record.target(), true);
    }

    /**
     * Applies a broadcast to a record this client requested. Returns whether a requested record
     * changed, so the caller can refresh compasses that already show its handle.
     */
    public boolean handleBroadcast(final int action, final int handle, final CompoundTag data) {
        final Record previous = this.records.get(handle);
        if (previous == null) {
            return false;
        }
        final PositionTrackingDBServerBroadcastPacketPayload_Action type = PositionTrackingDBServerBroadcastPacketPayload_Action.getByValue(action);
        final Record next;
        if (type == PositionTrackingDBServerBroadcastPacketPayload_Action.Update) {
            next = Record.fromTag(data, previous);
        } else if (type == PositionTrackingDBServerBroadcastPacketPayload_Action.Destroy
                || type == PositionTrackingDBServerBroadcastPacketPayload_Action.NotFound) {
            next = new Record(previous.x(), previous.y(), previous.z(), null);
        } else {
            return false;
        }
        this.records.put(handle, next);
        return !next.equals(previous) && (next.dimension() != null || previous.dimension() != null);
    }

    private static void sendQuery(final UserConnection user, final int handle) {
        final PacketWrapper request = PacketWrapper.create(ServerboundBedrockPackets.POSITION_TRACKING_DB_CLIENT_REQUEST, user);
        request.write(Types.BYTE, (byte) PositionTrackingDBClientRequestPacketPayload_Action.Query.getValue()); // action
        request.write(BedrockTypes.VAR_INT, handle); // tracking id
        request.scheduleSendToServer(BedrockProtocol.class);
    }

    private record Record(int x, int y, int z, Dimension dimension) {

        private static final Record PENDING = new Record(0, 0, 0, null);

        GlobalBlockPosition target() {
            return this.dimension == null ? null : new GlobalBlockPosition(this.dimension.getKey(), this.x, this.y, this.z);
        }

        static Record fromTag(final CompoundTag data, final Record previous) {
            if (data == null || !(data.get("version") instanceof ByteTag version) || version.asByte() != RECORD_VERSION) {
                return previous;
            }
            final int dimensionId = data.get("dim") instanceof IntTag dim ? dim.asInt() : 0;
            final int status = data.get("status") instanceof ByteTag value ? value.asByte() : 0;
            final Dimension dimension = status == STATUS_VALID ? Dimension.getByValue(dimensionId) : null;
            // Only a list replaces the coordinates. Invalidation clears the target but retains its position.
            if (!(data.get("pos") instanceof ListTag<?> list)) {
                return new Record(previous.x(), previous.y(), previous.z(), dimension);
            }
            return new Record(coordinate(list, 0), coordinate(list, 1), coordinate(list, 2), dimension);
        }

        private static int coordinate(final ListTag<?> list, final int index) {
            return list.size() > index && list.get(index) instanceof IntTag value ? value.asInt() : 0;
        }
    }

}
