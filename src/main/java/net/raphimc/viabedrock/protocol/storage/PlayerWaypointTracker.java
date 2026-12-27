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

import com.viaversion.viaversion.api.connection.StoredObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.api.model.LocatorBarSnapshot;
import net.raphimc.viabedrock.api.model.LocatorBarWaypoint;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.model.LocatorBarState;
import net.raphimc.viabedrock.protocol.model.LocatorBarUpdate;
import net.raphimc.viabedrock.protocol.model.Position3f;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class PlayerWaypointTracker extends StoredObject {

    private static final int TRACK = 0;
    private static final int UNTRACK = 1;
    private static final int UPDATE = 2;
    private static final int EMPTY = 0;
    private static final int VEC3I = 1;

    private final Output output;
    private final Map<Long, Location> locations = new HashMap<>();
    private final Map<Long, Map<UUID, LocatorBarWaypoint>> attached = new HashMap<>();
    private final Map<UUID, Marker> shown = new HashMap<>();
    private final LocatorBarState locator = new LocatorBarState();
    private boolean joined;
    private boolean locatorReceived;

    public PlayerWaypointTracker(final UserConnection user) {
        this(user, new PacketOutput(user));
    }

    PlayerWaypointTracker(final UserConnection user, final Output output) {
        super(user);
        this.output = output;
    }

    public void applyLocatorUpdates(final LocatorBarUpdate[] updates) {
        // Native drops locator packets until the local player exists.
        if (!this.joined) {
            return;
        }
        final boolean first = !this.locatorReceived;
        this.locatorReceived = true;
        if (!this.locator.apply(updates, this::sendSnapshot) && first) {
            this.sendSnapshot();
        }
    }

    public LocatorBarSnapshot snapshot() {
        return new LocatorBarSnapshot(this.locator.waypoints());
    }

    public void markJoined() {
        this.joined = true;
        this.sendSnapshot();
    }

    public void sendSnapshot() {
        this.sendSnapshot(this.snapshot());
    }

    private void sendSnapshot(final LocatorBarSnapshot snapshot) {
        if (this.joined && this.locatorReceived) {
            this.output.snapshot(snapshot);
            this.shown.keySet().removeIf(group -> {
                if (snapshot.waypoints().containsKey(group)) {
                    return false;
                }
                this.output.waypoint(UNTRACK, group, null);
                return true;
            });
            this.attached.clear();
            snapshot.waypoints().forEach((group, waypoint) -> {
                if (waypoint.actorUniqueId() != null) {
                    this.attached.computeIfAbsent(waypoint.actorUniqueId(), ignored -> new HashMap<>()).put(group, waypoint);
                }
                this.refresh(group, waypoint);
            });
            this.locations.entrySet().removeIf(entry -> entry.getValue() == Location.DEPARTED && !this.attached.containsKey(entry.getKey()));
        }
    }

    public void update(final UUID uuid, final long uniqueId, final Position3f position) {
        // A HiddenLocation suppresses the fallback coordinates until the sender makes this player visible again.
        this.locations.put(uniqueId, new Location(uuid, position));
        this.attached.getOrDefault(uniqueId, Map.of()).forEach(this::refresh);
    }

    public void remove(final UUID uuid) {
        // Do not resurrect a departed player's last server coordinates while its group still exists.
        final var iterator = this.locations.entrySet().iterator();
        while (iterator.hasNext()) {
            final var entry = iterator.next();
            if (uuid.equals(entry.getValue().uuid())) {
                final var groups = this.attached.get(entry.getKey());
                if (groups != null) {
                    entry.setValue(Location.DEPARTED);
                    groups.forEach(this::refresh);
                } else {
                    iterator.remove();
                }
            }
        }
    }

    public void clear() {
        this.locations.clear();
        this.attached.clear();
        this.shown.keySet().forEach(group -> this.output.waypoint(UNTRACK, group, null));
        this.shown.clear();
    }

    public void tick() {
        for (final var groups : this.attached.values()) {
            groups.forEach((group, waypoint) -> {
                if (waypoint.clientPositionAuthority() && waypoint.visible()) {
                    this.refresh(group, waypoint);
                }
            });
        }
    }

    private void refresh(final UUID group, final LocatorBarWaypoint waypoint) {
        final Position3f position = this.position(waypoint);
        if (position == null || !Float.isFinite(position.x()) || !Float.isFinite(position.y()) || !Float.isFinite(position.z())) {
            if (this.shown.remove(group) != null) {
                this.output.waypoint(UNTRACK, group, null);
            }
            return;
        }
        final int x = (int) Math.floor(position.x());
        final int y = (int) Math.floor(position.y());
        final int z = (int) Math.floor(position.z());
        final int rgb = waypoint.color() & 0xFFFFFF;
        final Marker previous = this.shown.get(group);
        final boolean replace = previous != null && previous.rgb() != rgb;
        if (replace) {
            // Java 26.4.1 updates the position but keeps the icon from the original Track packet.
            this.output.waypoint(UNTRACK, group, null);
        } else if (previous != null && previous.position().x() == x && previous.position().y() == y && previous.position().z() == z) {
            return;
        }
        final Marker marker = new Marker(new BlockPosition(x, y, z), rgb);
        this.shown.put(group, marker);
        this.output.waypoint(previous == null || replace ? TRACK : UPDATE, group, marker);
    }

    private Position3f position(final LocatorBarWaypoint waypoint) {
        // Each UTF-16 code unit needs at most three bytes in the native 1024-byte texture path buffer.
        if (!waypoint.visible() || waypoint.color() >>> 24 == 0 || waypoint.texture().isEmpty()
                || (waypoint.texture().length() > 1024 / 3 && waypoint.texture().getBytes(StandardCharsets.UTF_8).length >= 1024)
                || !Float.isFinite(waypoint.size().width()) || !Float.isFinite(waypoint.size().height())) {
            return null;
        }
        if (waypoint.actorUniqueId() != null) {
            final Location location = this.locations.get(waypoint.actorUniqueId());
            if (location != null && location.position() == null) {
                return null;
            }
            if (waypoint.clientPositionAuthority()) {
                final Position3f actor = this.output.actorPosition(waypoint.actorUniqueId());
                if (actor != null) {
                    return actor;
                }
                if (location != null) {
                    return location.position();
                }
            }
        }
        return waypoint.position() != null ? waypoint.position().position() : null;
    }

    static void writeWaypoint(final PacketWrapper wrapper, final int operation, final UUID uuid, final Marker marker) {
        wrapper.write(Types.VAR_INT, operation);
        wrapper.write(Types.BOOLEAN, true); // UUID identifier, not a string
        wrapper.write(Types.UUID, uuid);
        wrapper.write(Types.STRING, "minecraft:default"); // icon style
        wrapper.write(Types.BOOLEAN, marker != null);
        if (marker != null) {
            wrapper.write(Types.BYTE, (byte) (marker.rgb() >>> 16));
            wrapper.write(Types.BYTE, (byte) (marker.rgb() >>> 8));
            wrapper.write(Types.BYTE, (byte) marker.rgb());
            wrapper.write(Types.VAR_INT, VEC3I);
            wrapper.write(Types.VAR_INT, marker.position().x());
            wrapper.write(Types.VAR_INT, marker.position().y());
            wrapper.write(Types.VAR_INT, marker.position().z());
        } else {
            wrapper.write(Types.VAR_INT, EMPTY);
        }
    }

    interface Output {

        Position3f actorPosition(long uniqueId);

        void waypoint(int operation, UUID uuid, Marker marker);

        void snapshot(LocatorBarSnapshot snapshot);

    }

    private record PacketOutput(UserConnection user) implements Output {

        @Override
        public Position3f actorPosition(final long uniqueId) {
            final var entity = this.user.get(EntityTracker.class).getEntityByUid(uniqueId);
            return entity != null ? entity.position() : null;
        }

        @Override
        public void waypoint(final int operation, final UUID uuid, final Marker marker) {
            final PacketWrapper waypoint = PacketWrapper.create(ClientboundPackets26_4.TRACKED_WAYPOINT, this.user);
            writeWaypoint(waypoint, operation, uuid, marker);
            waypoint.send(BedrockProtocol.class);
        }

        @Override
        public void snapshot(final LocatorBarSnapshot snapshot) {
            if (this.user.getProtocolInfo().getServerState() != State.PLAY
                    || !this.user.get(ChannelStorage.class).hasChannel(LocatorBarSnapshot.CHANNEL)) {
                return;
            }
            final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, this.user);
            packet.write(Types.STRING, LocatorBarSnapshot.CHANNEL);
            packet.write(LocatorBarSnapshot.TYPE, snapshot);
            packet.send(BedrockProtocol.class);
        }

    }

    record Marker(BlockPosition position, int rgb) {
    }

    private record Location(UUID uuid, Position3f position) {
        private static final Location DEPARTED = new Location(null, null);
    }

}
