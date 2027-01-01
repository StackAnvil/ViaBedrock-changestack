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
package com.viaversion.viafabricplus.bedrock.json;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.google.gson.internal.LazilyParsedNumber;

/**
 * Copies JSON trees between Minecraft's Gson and the copy that ViaVersion shades for ViaBedrock.
 * The add-on hands ViaBedrock data to Minecraft APIs and the reverse, and printing a tree to reparse it costs far more.
 */
public final class GsonTrees {

    /** Gson's reader rejects deeper documents by default, so the copies accept the same trees as a text round trip. */
    static final int MAX_DEPTH = 255;

    private GsonTrees() {
    }

    public static JsonElement toMinecraft(final com.viaversion.viaversion.libs.gson.JsonElement value) {
        return value == null ? null : toMinecraft(value, 0);
    }

    public static com.viaversion.viaversion.libs.gson.JsonElement toViaVersion(final JsonElement value) {
        return toViaVersion(value, 0);
    }

    private static JsonElement toMinecraft(final com.viaversion.viaversion.libs.gson.JsonElement value, final int depth) {
        if (value.isJsonObject()) {
            checkDepth(depth);
            final JsonObject object = new JsonObject();
            for (final var entry : value.getAsJsonObject().entrySet()) {
                object.add(entry.getKey(), toMinecraft(entry.getValue(), depth + 1));
            }
            return object;
        }
        if (value.isJsonArray()) {
            checkDepth(depth);
            final JsonArray array = new JsonArray();
            for (final var element : value.getAsJsonArray()) {
                array.add(toMinecraft(element, depth + 1));
            }
            return array;
        }
        if (value.isJsonNull()) {
            return JsonNull.INSTANCE;
        }
        final var primitive = value.getAsJsonPrimitive();
        if (primitive.isBoolean()) {
            return new JsonPrimitive(primitive.getAsBoolean());
        }
        if (primitive.isString()) {
            return new JsonPrimitive(primitive.getAsString());
        }
        // Text keeps the exact decimal digits, as parsing the serialized number did.
        return new JsonPrimitive(new LazilyParsedNumber(primitive.getAsString()));
    }

    private static com.viaversion.viaversion.libs.gson.JsonElement toViaVersion(final JsonElement value, final int depth) {
        if (value.isJsonObject()) {
            checkDepth(depth);
            final var object = new com.viaversion.viaversion.libs.gson.JsonObject();
            for (final var entry : value.getAsJsonObject().entrySet()) {
                object.add(entry.getKey(), toViaVersion(entry.getValue(), depth + 1));
            }
            return object;
        }
        if (value.isJsonArray()) {
            checkDepth(depth);
            final var array = new com.viaversion.viaversion.libs.gson.JsonArray();
            for (final JsonElement element : value.getAsJsonArray()) {
                array.add(toViaVersion(element, depth + 1));
            }
            return array;
        }
        if (value.isJsonNull()) {
            return com.viaversion.viaversion.libs.gson.JsonNull.INSTANCE;
        }
        final JsonPrimitive primitive = value.getAsJsonPrimitive();
        if (primitive.isBoolean()) {
            return new com.viaversion.viaversion.libs.gson.JsonPrimitive(primitive.getAsBoolean());
        }
        if (primitive.isString()) {
            return new com.viaversion.viaversion.libs.gson.JsonPrimitive(primitive.getAsString());
        }
        return new com.viaversion.viaversion.libs.gson.JsonPrimitive(
            new com.viaversion.viaversion.libs.gson.internal.LazilyParsedNumber(primitive.getAsString()));
    }

    private static void checkDepth(final int depth) {
        if (depth >= MAX_DEPTH) {
            throw new IllegalArgumentException("JSON nesting exceeds " + MAX_DEPTH + " levels");
        }
    }

}
