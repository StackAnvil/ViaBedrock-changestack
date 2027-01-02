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
package net.raphimc.viabedrock.api.model.entity;

import net.raphimc.viabedrock.api.util.MathUtil;
import net.raphimc.viabedrock.protocol.model.Position3f;

/** Server movement advances even with an empty seat. A turn-only packet restarts the same three-tick approach. */
final class NativeVehicleLerp {

    private Position3f position;
    private float yaw;
    private int steps;

    NativeVehicleLerp(final Position3f position, final float yaw) {
        this.position = position;
        this.yaw = yaw;
    }

    void restart() {
        this.steps = 3;
    }

    boolean tick(final Position3f target, final float targetYaw) {
        if (this.steps == 1) {
            return false;
        }
        final float fraction = 1F / this.steps--;
        this.position = new Position3f(this.position.x() + (target.x() - this.position.x()) * fraction,
                this.position.y() + (target.y() - this.position.y()) * fraction,
                this.position.z() + (target.z() - this.position.z()) * fraction);
        this.yaw += MathUtil.wrapDegrees(targetYaw - this.yaw) * fraction;
        return true;
    }

    Position3f position() {
        return this.position;
    }

    float yaw() {
        return this.yaw;
    }

}
