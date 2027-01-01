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
package net.raphimc.viabedrock.api.model;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.LocatorBarWaypoint.IconSize;
import net.raphimc.viabedrock.api.model.LocatorBarWaypoint.WorldPosition;
import net.raphimc.viabedrock.protocol.model.Position3f;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class LocatorBarSnapshotTest {

    @Test
    void transportsOrderedGroupStateWithoutSharingMutableStorage() throws Exception {
        final UUID first = UUID.randomUUID();
        final UUID second = UUID.randomUUID();
        final Map<UUID, LocatorBarWaypoint> groups = new LinkedHashMap<>();
        groups.put(first, new LocatorBarWaypoint(true, new WorldPosition(new Position3f(-90F, 121.62F, 74F), 2),
            "textures/ui/locator_bar_dot_0", new IconSize(2F, 0.5F), 0xFF00FF00, true, Long.MIN_VALUE));
        groups.put(second, LocatorBarWaypoint.EMPTY);
        final LocatorBarSnapshot snapshot = new LocatorBarSnapshot(groups);
        groups.clear();
        assertEquals(2, snapshot.waypoints().size());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.waypoints().clear());
        final ByteBuf buffer = Unpooled.buffer();
        try {
            LocatorBarSnapshot.TYPE.write(buffer, snapshot);
            final LocatorBarSnapshot decoded = LocatorBarSnapshot.TYPE.read(buffer);
            assertEquals(snapshot, decoded);
            assertEquals(List.of(first, second), List.copyOf(decoded.waypoints().keySet()));
            assertEquals(0, buffer.readableBytes());
            LocatorBarSnapshot.TYPE.write(buffer, new LocatorBarSnapshot(Map.of()));
            assertTrue(LocatorBarSnapshot.TYPE.read(buffer).waypoints().isEmpty());
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

}
