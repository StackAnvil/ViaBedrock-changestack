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
package com.viaversion.viafabricplus.bedrock.render;

import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorAnimation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorQueries;
import net.pistonmaster.stackanvil.molang.BedrockQueryLayer;
import java.util.HashMap;
import java.util.Map;
import net.raphimc.viabedrock.api.model.NativeActorMessage;

/** Immutable camera and authoritative actor inputs for one submitted frame. */
public record BedrockActorFrame(float seconds, float bodyYaw, double cameraOffsetX,
                               double cameraOffsetY, double cameraOffsetZ) {

    public BedrockActorAnimation.Frame input(final NativeActorMessage.Snapshot actor) {
        final Map<String, Object> queries = new HashMap<>();
        queries.put("body_y_rotation", this.bodyYaw);
        queries.put("life_time", this.seconds);
        // Target 1.26.60.5 query.distance_from_camera (0x142cbfd40) reads the render context's camera distance.
        final float distance = (float) Math.sqrt(this.cameraOffsetX * this.cameraOffsetX
            + this.cameraOffsetY * this.cameraOffsetY + this.cameraOffsetZ * this.cameraOffsetZ);
        queries.put("distance_from_camera", distance);
        queries.put("camera_distance_range_lerp", (BedrockActorAnimation.Query) args -> {
            if (args.size() != 2 || !(args.getFirst() instanceof Number a) || !(args.getLast() instanceof Number b)) {
                return 0F;
            }
            final float start = a.floatValue();
            final float end = b.floatValue();
            final float low = Math.min(start, end);
            final float high = Math.max(start, end);
            final float fraction = distance <= low ? 0F : distance >= high ? 1F : (distance - low) / (high - low);
            return start < end ? fraction : 1F - fraction;
        });
        queries.put("rotation_to_camera", (BedrockActorAnimation.Query) args ->
                args.size() == 1 && args.getFirst() instanceof Number axis ? this.rotationToCamera(axis.intValue()) : 0F);
        if (actor == null) {
            return new BedrockActorAnimation.Frame(queries, Map.of());
        }
        // Camera queries change every frame; the actor's native state only changes with a new snapshot.
        return new BedrockActorAnimation.Frame(BedrockQueryLayer.of(BedrockActorQueries.nativeState(actor), queries), Map.of());
    }

    /**
     * query.camera_rotation: axis 0 is the camera's x rotation (pitch) and axis 1 its y rotation (yaw). The 1.26.60.5
     * query help text says "0 for x, 1 for y", and vanilla animation.actor.billboard rotates its body bone by
     * [camera_rotation(0), camera_rotation(1), 0].
     */
    public static BedrockActorAnimation.Query cameraRotation(final float pitch, final float yaw) {
        return arguments -> {
            if (arguments.size() != 1 || !(arguments.getFirst() instanceof Number axis)) {
                return 0F;
            }
            return switch (axis.intValue()) {
                case 0 -> pitch;
                case 1 -> yaw;
                default -> 0F;
            };
        };
    }

    public float rotationToCamera(final int axis) {
        if (axis < 0 || axis > 1) {
            return 0F;
        }
        // Target 1.26.51.1 query callback 14065a850 normalizes camera minus actor.
        final double length = Math.sqrt(this.cameraOffsetX * this.cameraOffsetX
            + this.cameraOffsetY * this.cameraOffsetY + this.cameraOffsetZ * this.cameraOffsetZ);
        final double x = length < 0.0001D ? 0D : this.cameraOffsetX / length;
        final double y = length < 0.0001D ? 0D : this.cameraOffsetY / length;
        final double z = length < 0.0001D ? 0D : this.cameraOffsetZ / length;
        return axis == 1 ? (float) Math.toDegrees(Math.atan2(z, x)) - 90F
            : (float) -Math.toDegrees(Math.atan2(y, Math.sqrt(x * x + z * z)));
    }

}
