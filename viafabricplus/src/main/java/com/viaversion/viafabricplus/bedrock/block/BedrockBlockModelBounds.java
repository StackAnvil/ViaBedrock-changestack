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
package com.viaversion.viafabricplus.bedrock.block;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.client.resources.model.cuboid.CuboidRotation;
import net.minecraft.util.GsonHelper;
import net.raphimc.viabedrock.protocol.rewriter.resourcepack.CustomBlockModel;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Reads explicitly annotated native vertices and element transforms without changing ordinary Java model validation. */
public final class BedrockBlockModelBounds {

    private BedrockBlockModelBounds() {
    }

    @Nullable
    public static Vector3f position(final JsonObject element, final String key) {
        if (!GsonHelper.getAsBoolean(element, CustomBlockModel.EXTENDED_BOUNDS, false)) {
            return null;
        }
        final var coordinates = GsonHelper.getAsJsonArray(element, key);
        if (coordinates.size() != 3) {
            throw new JsonParseException("Expected three custom block coordinates");
        }
        final float[] values = new float[3];
        for (int axis = 0; axis < values.length; axis++) {
            values[axis] = GsonHelper.convertToFloat(coordinates.get(axis), key);
            if (!Float.isFinite(values[axis]) || Math.abs(values[axis]) > CustomBlockModel.MAX_COORDINATE) {
                throw new JsonParseException("Custom block geometry exceeds supported bounds");
            }
        }
        return new Vector3f(values);
    }

    /**
     * Replaces a parsed rotation with the exact linear map of a cube that a nonuniform block scale shears. Java's
     * face baker moves every vertex through the rotation's matrix about its origin, so the sheared box bakes as native
     * draws it; the Euler angles stay only as the plain Java approximation.
     */
    @Nullable
    public static CuboidRotation rotation(final JsonObject element, final @Nullable CuboidRotation parsed) {
        if (parsed == null || !(GsonHelper.getAsJsonObject(element, "rotation").get(CustomBlockModel.LINEAR_TRANSFORM) instanceof JsonArray values)) {
            return parsed;
        }
        if (values.size() != 9) {
            throw new JsonParseException("Expected a 3x3 custom block element transform");
        }
        final float[] rows = new float[9];
        for (int i = 0; i < rows.length; i++) {
            rows[i] = GsonHelper.convertToFloat(values.get(i), CustomBlockModel.LINEAR_TRANSFORM);
            if (!Float.isFinite(rows[i])) {
                throw new JsonParseException("Custom block element transform is not finite");
            }
        }
        // JOML takes columns; the model stores rows.
        final Matrix3f linear = new Matrix3f(rows[0], rows[3], rows[6], rows[1], rows[4], rows[7], rows[2], rows[5], rows[8]);
        return new CuboidRotation(parsed.origin(), parsed.value(), false, new Matrix4f(linear));
    }

}
