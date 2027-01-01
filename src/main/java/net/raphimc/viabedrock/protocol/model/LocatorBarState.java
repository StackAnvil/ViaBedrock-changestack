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
package net.raphimc.viabedrock.protocol.model;

import net.pistonmaster.stackanvil.hud.Waypoints;

import java.util.Arrays;

import net.raphimc.viabedrock.api.model.LocatorBarSnapshot;
import net.raphimc.viabedrock.api.model.LocatorBarWaypoint;
import net.raphimc.viabedrock.api.model.LocatorBarWaypoint.IconSize;
import net.raphimc.viabedrock.api.model.LocatorBarWaypoint.WorldPosition;

import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

public final class LocatorBarState {

    private final Waypoints<LocatorBarWaypoint> state = new Waypoints<>();

    public Map<UUID, LocatorBarWaypoint> waypoints() {
        return this.state.waypoints();
    }

    public boolean apply(final LocatorBarUpdate[] updates, final Consumer<LocatorBarSnapshot> observer) {
        return this.state.apply(Arrays.stream(updates).map(LocatorBarState::change).toList(), values -> observer.accept(new LocatorBarSnapshot(values)));
    }

    public boolean apply(final LocatorBarUpdate update) {
        return this.state.apply(change(update));
    }

    public void clear() {
        this.state.clear();
    }

    private static Waypoints.Change<LocatorBarWaypoint> change(final LocatorBarUpdate update) {
        final Waypoints.Action action = switch (update.action()) {
            case LocatorBarUpdate.ADD -> Waypoints.Action.ADD;
            case LocatorBarUpdate.REMOVE -> Waypoints.Action.REMOVE;
            case LocatorBarUpdate.UPDATE -> Waypoints.Action.UPDATE;
            default -> Waypoints.Action.UNKNOWN;
        };
        return new Waypoints.Change<>(update.group(), action, update.flags() == LocatorBarUpdate.ALL_FIELDS,
                previous -> previous == null ? merge(LocatorBarWaypoint.EMPTY, update, update.actorUniqueId()) : merge(previous, update, previous.actorUniqueId()));
    }

    private static LocatorBarWaypoint merge(final LocatorBarWaypoint previous, final LocatorBarUpdate update, final Long actorId) {
        final int flags = update.flags();
        WorldPosition position = previous.position();
        int color = previous.color();
        boolean visible = previous.visible();
        String texture = previous.texture();
        IconSize size = previous.size();
        boolean authority = previous.clientPositionAuthority();
        // Native applies dirty fields in this order and stops at the first missing position, visibility or size value.
        // Absent dirty texture and color values reset those fields; an absent authority value is skipped.
        fields:
        {
            if ((flags & LocatorBarUpdate.POSITION) != 0) {
                if (update.position() == null) {
                    break fields;
                }
                position = update.position();
            }
            if ((flags & LocatorBarUpdate.COLOR) != 0) {
                color = update.color() == null ? -1 : update.color();
            }
            if ((flags & LocatorBarUpdate.VISIBILITY) != 0) {
                if (update.visible() == null) {
                    break fields;
                }
                visible = update.visible();
            }
            if ((flags & LocatorBarUpdate.TEXTURE) != 0) {
                texture = update.texture() == null ? "" : update.texture();
            }
            if ((flags & LocatorBarUpdate.ICON_SIZE) != 0) {
                if (update.size() == null) {
                    break fields;
                }
                size = update.size();
            }
            if ((flags & LocatorBarUpdate.CLIENT_POSITION_AUTHORITY) != 0 && update.clientPositionAuthority() != null) {
                authority = update.clientPositionAuthority();
            }
        }
        return new LocatorBarWaypoint(visible, position, texture, size, color, authority, actorId);
    }

}
