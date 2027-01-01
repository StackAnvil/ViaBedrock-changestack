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
package com.viaversion.viafabricplus.bedrock.screen.ui;

import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;

import com.google.gson.JsonObject;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Actor portrait transform, distinct from the native live player renderer. */
public record NativeUiActorCamera(float scale, Vector3f translation, Matrix4f modelTransform) {

    public static NativeUiActorCamera resolve(final NativeUiLayout.Rect control, final NativeUiLayout.Rect viewport,
            final float layer, final float width, final float height, final float depth, final int guiScale,
            final JsonObject properties, final JsonObject offsets, final boolean picker, final float automaticRotation) {
        if (guiScale < 1 || !(width > 0) || !(height > 0) || !(depth > 0)
                || !Float.isFinite(width + height + depth + layer + automaticRotation)) {
            throw new IllegalArgumentException("Invalid native portrait dimensions");
        }
        // Bedrock 1.26.70.3 fits the actor and its control separately.
        final float fit = Math.min(1, 2F / Math.max(width, Math.max(height, depth)));
        final float base = Math.min(control.width() / 20F, control.height() / 39F) * 10F;
        final float scale = base * fit;
        if (!(scale > 0) || !Float.isFinite(scale)) {
            throw new IllegalArgumentException("Invalid native portrait control size");
        }
        final Vector3f scaling = vector(properties, offsets, "scale", new Vector3f(1));
        final Vector3f rotation = vector(properties, offsets, "rotate", new Vector3f());
        // The NPC screen adds its turn after binding the actor's offsets. Picker thumbnails omit it.
        final float yaw = rotation.y + (picker ? 0F : 30F) + automaticRotation;
        final Vector3f offset = vector(properties, offsets, "translate", new Vector3f());
        final Vector3f translation = new Vector3f(
            (control.x() + control.width() / 2F + offset.x - viewport.x() - viewport.width() / 2F) / scale,
            (viewport.y() + viewport.height() / 2F - control.y() - control.height() * .8F + base / (10F * guiScale) - offset.y) / scale,
            500F - layer - offset.z);
        // Java's converted geometry has a downward Y axis and a 24-pixel root.
        // PIP supplies (scale, -scale, 1). Reverse native camera depth for Java's
        // orthographic projection. The converted model faces negative Z, so positive
        // portrait yaw must turn its front toward the right edge of the control.
        final Matrix4f model = new Matrix4f().scaling(scaling.x, -scaling.y, scale * scaling.z)
            .rotateZ((float) Math.toRadians(rotation.z + 180F))
            .rotateY((float) Math.toRadians(180F - yaw))
            .rotateX((float) Math.toRadians(rotation.x))
            .scale(1, -1, 1).translate(0, -1.5F, 0);
        return new NativeUiActorCamera(scale, translation, model);
    }

    private static Vector3f vector(final JsonObject properties, final JsonObject offsets, final String name,
                                   final Vector3f fallback) {
        final Vector3f result = new Vector3f(fallback);
        if (offsets != null && offsets.has(name)) {
            final var values = offsets.getAsJsonArray(name);
            if (values.size() != 3) {
                throw new IllegalArgumentException("Invalid native portrait transform");
            }
            result.set(values.get(0).getAsFloat(), values.get(1).getAsFloat(), values.get(2).getAsFloat());
        }
        final String[] axes = {"x", "y", "z"};
        for (int axis = 0; axis < axes.length; axis++) {
            final String key = name + "_" + axes[axis];
            if (properties.has(key)) {
                result.setComponent(axis, properties.get(key).getAsFloat());
            }
        }
        if (!Float.isFinite(result.x + result.y + result.z)) {
            throw new IllegalArgumentException("Invalid native portrait transform");
        }
        return result;
    }

}
