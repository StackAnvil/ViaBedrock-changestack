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

import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.LocatorBarSnapshot;
import net.raphimc.viabedrock.api.model.LocatorBarWaypoint.IconSize;
import net.raphimc.viabedrock.api.model.LocatorBarWaypoint.WorldPosition;
import net.raphimc.viabedrock.protocol.model.LocatorBarUpdate;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.storage.PlayerWaypointTracker.Marker;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerWaypointTrackerTest {

    private static final UUID GROUP = UUID.randomUUID();
    private static final UUID PLAYER = UUID.randomUUID();
    private static final long ACTOR = -287762808818L;

    @Test
    void dropsLocatorPacketsBeforeTheLocalPlayerExists() {
        final Recorder output = new Recorder();
        final PlayerWaypointTracker tracker = new PlayerWaypointTracker(null, output);
        tracker.applyLocatorUpdates(new LocatorBarUpdate[]{group(LocatorBarUpdate.ADD, true)});
        tracker.markJoined();

        assertTrue(tracker.snapshot().waypoints().isEmpty());
        assertTrue(output.snapshots.isEmpty());
        tracker.applyLocatorUpdates(new LocatorBarUpdate[]{group(LocatorBarUpdate.ADD, true)});
        assertEquals(1, output.snapshots.size());
        assertTrue(output.snapshots.getFirst().waypoints().containsKey(GROUP));
    }

    @Test
    void showsPlayerLocationOnlyWhileItsActorHasVisibleGroup() {
        final Recorder output = new Recorder();
        final PlayerWaypointTracker tracker = new PlayerWaypointTracker(null, output);
        tracker.markJoined();
        tracker.update(PLAYER, ACTOR, new Position3f(-8.5F, 64F, 200.25F));
        assertTrue(output.waypoints.isEmpty());

        tracker.applyLocatorUpdates(new LocatorBarUpdate[]{group(LocatorBarUpdate.ADD, true)});
        tracker.update(PLAYER, ACTOR, new Position3f(1F, 65F, 2F));
        tracker.applyLocatorUpdates(new LocatorBarUpdate[]{group(LocatorBarUpdate.UPDATE, false)});
        tracker.applyLocatorUpdates(new LocatorBarUpdate[]{group(LocatorBarUpdate.UPDATE, true)});
        tracker.update(PLAYER, ACTOR, null);
        tracker.tick();
        tracker.sendSnapshot();
        tracker.update(PLAYER, ACTOR, new Position3f(3F, 65F, 4F));
        tracker.remove(PLAYER);
        tracker.tick();
        tracker.sendSnapshot();
        assertEquals(List.of(
            new Waypoint(0, GROUP, new Marker(new BlockPosition(-9, 64, 200), 0xFFFFFF)),
            new Waypoint(2, GROUP, new Marker(new BlockPosition(1, 65, 2), 0xFFFFFF)),
            new Waypoint(1, GROUP, null),
            new Waypoint(0, GROUP, new Marker(new BlockPosition(1, 65, 2), 0xFFFFFF)),
            new Waypoint(1, GROUP, null),
            new Waypoint(0, GROUP, new Marker(new BlockPosition(3, 65, 4), 0xFFFFFF)),
            new Waypoint(1, GROUP, null)
        ), output.waypoints);
    }

    @Test
    void tracksIndependentGroupsAndReplacesTheirIconsWithoutNeedingPlayerLocations() {
        final Recorder output = new Recorder();
        final PlayerWaypointTracker tracker = new PlayerWaypointTracker(null, output);
        tracker.markJoined();
        final UUID other = UUID.randomUUID();
        final var position = new WorldPosition(new Position3f(-8.1F, 64F, 200F), 0);
        final var size = new IconSize(1F, 1F);
        final var red = new LocatorBarUpdate(GROUP, LocatorBarUpdate.ALL_FIELDS, true, position, "dot", size, 0xFFFF0000, false, null, LocatorBarUpdate.ADD);
        final var green = new LocatorBarUpdate(other, LocatorBarUpdate.ALL_FIELDS, true, position, "dot", size, 0xFF00FF00, false, null, LocatorBarUpdate.ADD);
        final var remove = new LocatorBarUpdate(GROUP, 0, null, null, null, null, null, null, null, LocatorBarUpdate.REMOVE);
        final var blue = new LocatorBarUpdate(GROUP, LocatorBarUpdate.COLOR, null, null, null, null, 0xFF0077FF, null, null, LocatorBarUpdate.UPDATE);
        tracker.applyLocatorUpdates(new LocatorBarUpdate[]{red, green});
        tracker.applyLocatorUpdates(new LocatorBarUpdate[]{blue});
        tracker.applyLocatorUpdates(new LocatorBarUpdate[]{remove, red});
        tracker.applyLocatorUpdates(new LocatorBarUpdate[]{remove});
        tracker.clear();
        tracker.sendSnapshot();
        final BlockPosition block = new BlockPosition(-9, 64, 200);
        assertEquals(List.of(
                new Waypoint(0, GROUP, new Marker(block, 0xFF0000)),
                new Waypoint(0, other, new Marker(block, 0x00FF00)),
                new Waypoint(1, GROUP, null),
                new Waypoint(0, GROUP, new Marker(block, 0x0077FF)),
                new Waypoint(1, GROUP, null),
                new Waypoint(0, GROUP, new Marker(block, 0xFF0000)),
                new Waypoint(1, GROUP, null),
                new Waypoint(1, other, null),
                new Waypoint(0, other, new Marker(block, 0x00FF00))
        ), output.waypoints);
    }

    @Test
    void followsLiveActorsOnlyWithClientAuthorityAndSkipsSubBlockMovement() {
        final Recorder output = new Recorder();
        final PlayerWaypointTracker tracker = new PlayerWaypointTracker(null, output);
        tracker.markJoined();
        tracker.applyLocatorUpdates(new LocatorBarUpdate[]{group(LocatorBarUpdate.ADD, true)});
        output.actor = new Position3f(2F, 65F, 3F);
        tracker.tick();
        output.actor = new Position3f(2.8F, 65F, 3.75F);
        tracker.tick();
        tracker.applyLocatorUpdates(new LocatorBarUpdate[]{new LocatorBarUpdate(GROUP, LocatorBarUpdate.CLIENT_POSITION_AUTHORITY,
                null, null, null, null, null, false, null, LocatorBarUpdate.UPDATE)});
        output.actor = new Position3f(3F, 65F, 4F);
        tracker.tick();
        tracker.update(PLAYER, ACTOR, output.actor);
        assertEquals(List.of(
                new Waypoint(0, GROUP, new Marker(new BlockPosition(0, 64, 0), 0xFFFFFF)),
                new Waypoint(2, GROUP, new Marker(new BlockPosition(2, 65, 3), 0xFFFFFF)),
                new Waypoint(2, GROUP, new Marker(new BlockPosition(0, 64, 0), 0xFFFFFF))
        ), output.waypoints);
    }

    @Test
    void removesUnrenderableGroupsInsteadOfPointingToTheOrigin() {
        final Recorder output = new Recorder();
        final PlayerWaypointTracker tracker = new PlayerWaypointTracker(null, output);
        tracker.markJoined();
        tracker.applyLocatorUpdates(new LocatorBarUpdate[]{group(LocatorBarUpdate.ADD, true)});
        tracker.applyLocatorUpdates(new LocatorBarUpdate[]{new LocatorBarUpdate(GROUP, LocatorBarUpdate.POSITION, null,
                new WorldPosition(new Position3f(Float.NaN, 65F, 2F), 0), null, null, null, null, null, LocatorBarUpdate.UPDATE)});
        tracker.applyLocatorUpdates(new LocatorBarUpdate[]{new LocatorBarUpdate(GROUP, LocatorBarUpdate.POSITION | LocatorBarUpdate.COLOR,
                null, new WorldPosition(Position3f.ZERO, 0), null, null, 0x00FF0011, null, null, LocatorBarUpdate.UPDATE)});
        tracker.tick();
        assertEquals(List.of(new Waypoint(0, GROUP, new Marker(new BlockPosition(0, 64, 0), 0xFFFFFF)),
                new Waypoint(1, GROUP, null)), output.waypoints);
    }

    @Test
    void encodesPositionAndRgbAsJavaWaypointsAndClearsBothOnRemoval() throws Exception {
        final UUID uuid = UUID.randomUUID();
        final BlockPosition position = new BlockPosition(-8, 64, 200);

        assertWaypoint(uuid, position, 0, 1);
        assertWaypoint(uuid, position, 2, 1);
        assertWaypoint(uuid, null, 1, 0);
    }

    private static void assertWaypoint(final UUID uuid, final BlockPosition position, final int operation, final int type) throws Exception {
        final PacketWrapper wrapper = new PacketWrapperImpl(ClientboundPackets26_4.TRACKED_WAYPOINT, null, null);
        PlayerWaypointTracker.writeWaypoint(wrapper, operation, uuid, position != null ? new Marker(position, 0x01ABFE) : null);

        final ByteBuf buffer = Unpooled.buffer();
        try {
            wrapper.writeToBuffer(buffer);
            assertEquals(ClientboundPackets26_4.TRACKED_WAYPOINT.getId(), Types.VAR_INT.read(buffer));
            assertEquals(operation, Types.VAR_INT.read(buffer));
            assertTrue(Types.BOOLEAN.read(buffer));
            assertEquals(uuid, Types.UUID.read(buffer));
            assertEquals("minecraft:default", Types.STRING.read(buffer));
            assertEquals(position != null, Types.BOOLEAN.read(buffer));
            if (position != null) {
                assertEquals(0x01ABFE, buffer.readUnsignedMedium());
            }
            assertEquals(type, Types.VAR_INT.read(buffer));
            if (position != null) {
                assertEquals(position.x(), Types.VAR_INT.read(buffer));
                assertEquals(position.y(), Types.VAR_INT.read(buffer));
                assertEquals(position.z(), Types.VAR_INT.read(buffer));
            }
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    private static LocatorBarUpdate group(final int action, final boolean visible) {
        return new LocatorBarUpdate(GROUP, LocatorBarUpdate.ALL_FIELDS, visible, new WorldPosition(new Position3f(0F, 64F, 0F), 0),
            "textures/ui/locator_bar_dot_0", new IconSize(1F, 1F), -1, true, ACTOR, action);
    }

    private record Waypoint(int operation, UUID group, Marker marker) {
    }

    private static final class Recorder implements PlayerWaypointTracker.Output {

        private final List<Waypoint> waypoints = new ArrayList<>();
        private final List<LocatorBarSnapshot> snapshots = new ArrayList<>();

        private Position3f actor;

        @Override
        public Position3f actorPosition(final long uniqueId) {
            assertEquals(ACTOR, uniqueId);
            return this.actor;
        }

        @Override
        public void waypoint(final int operation, final UUID uuid, final Marker marker) {
            this.waypoints.add(new Waypoint(operation, uuid, marker));
        }

        @Override
        public void snapshot(final LocatorBarSnapshot snapshot) {
            this.snapshots.add(snapshot);
        }

    }

}
