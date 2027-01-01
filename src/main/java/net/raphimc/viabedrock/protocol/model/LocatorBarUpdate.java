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

import net.raphimc.viabedrock.api.model.LocatorBarWaypoint.IconSize;
import net.raphimc.viabedrock.api.model.LocatorBarWaypoint.WorldPosition;

import java.util.UUID;

public record LocatorBarUpdate(UUID group, int flags, Boolean visible, WorldPosition position, String texture,
                               IconSize size, Integer color, Boolean clientPositionAuthority, Long actorUniqueId, int action) {

    public static final int POSITION = 1;
    public static final int VISIBILITY = 2;
    public static final int TEXTURE = 4;
    public static final int ICON_SIZE = 8;
    public static final int COLOR = 16;
    public static final int CLIENT_POSITION_AUTHORITY = 32;
    public static final int ALL_FIELDS = 63;
    public static final int NONE = 0;
    public static final int ADD = 1;
    public static final int REMOVE = 2;
    public static final int UPDATE = 3;

}
