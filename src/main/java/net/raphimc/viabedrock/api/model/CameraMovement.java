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

import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.Control_Scheme;
import net.raphimc.viabedrock.protocol.model.Position2f;

/** Transforms a normalized keyboard vector without changing the physical direction flags. */
public final class CameraMovement {

    public static final String STRAFE_CHANNEL = "viabedrock:strafe_pointer";

    private CameraMovement() {
    }

    public static Position2f movement(final Integer scheme, final Position2f keys, final float playerYaw, final float viewYaw) {
        if (scheme == null || keys.x() == 0F && keys.y() == 0F) {
            return keys;
        }
        return switch (Control_Scheme.getByValue(scheme, Control_Scheme.locked_player_relative_strafe)) {
            case camera_relative -> new Position2f(0F, (float) Math.hypot(keys.x(), keys.y()));
            case camera_relative_strafe -> {
                final double angle = Math.toRadians(viewYaw - playerYaw);
                final float sin = (float) Math.sin(angle);
                final float cos = (float) Math.cos(angle);
                yield new Position2f(keys.x() * cos - keys.y() * sin, keys.x() * sin + keys.y() * cos);
            }
            case player_relative -> keys.y() == 0F ? new Position2f(0F, 0F) : keys;
            default -> keys;
        };
    }

    public static float yaw(final Integer scheme, final Position2f keys, final float playerYaw, final float viewYaw) {
        if (scheme == null || keys.x() == 0F && keys.y() == 0F) {
            return playerYaw;
        }
        return switch (Control_Scheme.getByValue(scheme, Control_Scheme.locked_player_relative_strafe)) {
            case camera_relative -> wrap(viewYaw - (float) Math.toDegrees(Math.atan2(keys.x(), keys.y())));
            case player_relative -> {
                // A lateral key turns in place. A diagonal keeps its movement and turns more slowly.
                final float step = keys.y() == 0F ? 10F : 6.464466F;
                yield wrap(playerYaw - Math.signum(keys.x()) * step);
            }
            default -> playerYaw;
        };
    }

    private static float wrap(final float degrees) {
        return degrees - 360F * (float) Math.floor((degrees + 180F) / 360F);
    }

    /** The body follows a keyboard turn one input frame after the head. */
    public static final class Heading {
        private float previous = Float.NaN;

        public void reset() {
            this.previous = Float.NaN;
        }

        public float advance(final int scheme, final Position2f keys, final float yaw, final float projectedYaw) {
            final float last = this.previous;
            this.previous = yaw;
            return switch (Control_Scheme.getByValue(scheme, Control_Scheme.locked_player_relative_strafe)) {
                case camera_relative -> Float.isFinite(last) && (keys.x() != 0F || keys.y() != 0F) ? last : yaw;
                case player_relative -> Float.isFinite(last) && keys.x() != 0F ? last : yaw;
                case camera_relative_strafe, player_relative_strafe -> wrap(projectedYaw) == yaw ? projectedYaw + 360F : yaw;
                default -> yaw;
            };
        }
    }

}
