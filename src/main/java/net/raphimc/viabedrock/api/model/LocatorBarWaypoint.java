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

import net.raphimc.viabedrock.protocol.model.Position3f;

public record LocatorBarWaypoint(boolean visible, WorldPosition position, String texture, IconSize size, int color,
                                 boolean clientPositionAuthority, Long actorUniqueId) {

    public static final LocatorBarWaypoint EMPTY = new LocatorBarWaypoint(false, null, "", IconSize.ZERO, -1, false, null);

    public record WorldPosition(Position3f position, int dimension) {
    }

    public record IconSize(float width, float height) {
        public static final IconSize ZERO = new IconSize(0F, 0F);
    }

}
