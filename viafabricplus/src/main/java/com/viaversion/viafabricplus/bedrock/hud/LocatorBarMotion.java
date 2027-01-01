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
package com.viaversion.viafabricplus.bedrock.hud;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;

/** Visual interpolation never changes the authoritative waypoint target. */
final class LocatorBarMotion {

    private final Map<UUID, Vec3> positions = new HashMap<>();

    Vec3 advance(final UUID id, final Vec3 target, final Vec3 observer, final float elapsedSeconds) {
        if (target == null || !Double.isFinite(target.x) || !Double.isFinite(target.y) || !Double.isFinite(target.z)) {
            this.positions.remove(id);
            return null;
        }
        final Vec3 previous = this.positions.get(id);
        final Vec3 position;
        if (previous == null) {
            position = target;
        } else {
            final double distance = Math.clamp((target.distanceToSqr(observer) - 256) / 3840, 0, 1);
            final double rate = 20 - 18 * distance;
            final double fraction = 1 - Math.exp(-rate * Math.max(0, elapsedSeconds));
            position = previous.lerp(target, fraction);
        }
        this.positions.put(id, position);
        return position;
    }

    void retain(final Set<UUID> ids) {
        this.positions.keySet().retainAll(ids);
    }

    void clear() {
        this.positions.clear();
    }

}
