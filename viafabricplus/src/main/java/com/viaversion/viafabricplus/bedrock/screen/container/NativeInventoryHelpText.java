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
package com.viaversion.viafabricplus.bedrock.screen.container;

import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.regex.Matcher;
import net.pistonmaster.cubeconverter.ui.UiExpressions;

/** Input instructions use this client's actual bindings; unsupported inline glyphs cannot leak as token names. */
final class NativeInventoryHelpText {

    private static final Pattern TOKEN = Pattern.compile(":([A-Za-z0-9_.]+):");

    private NativeInventoryHelpText() {
    }

    static void resolve(final JsonObject scene, final Function<String, String> input) {
        resolveNode(scene.getAsJsonObject("root"), true, input);
    }

    private static void resolveNode(final JsonObject node, final boolean parentVisible, final Function<String, String> input) {
        final boolean visible = parentVisible && (!node.has("visible") || UiExpressions.truth(node.get("visible")))
                && (!UiExpressions.truth(node.get("ignored")));
        if (visible && node.has("type") && node.get("type").getAsString().equals("label") && node.has("text")) {
            node.addProperty("text", expand(node.get("text").getAsString(), input));
            if (node.has("text_component")) {
                node.add("text_component", component(node.get("text_component"), input));
            }
        }
        if (node.has("children")) {
            for (final var child : node.getAsJsonArray("children")) {
                resolveNode(child.getAsJsonObject(), visible, input);
            }
        }
    }

    private static String expand(final String value, final Function<String, String> input) {
        final var matcher = TOKEN.matcher(value);
        final var text = new StringBuilder();
        while (matcher.find()) {
            final String replacement = input.apply(matcher.group(1));
            if (replacement == null) {
                throw new IllegalArgumentException("Unsupported native Help glyph " + matcher.group(1));
            }
            matcher.appendReplacement(text, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(text);
        return text.toString();
    }

    private static JsonElement component(final JsonElement source, final Function<String, String> input) {
        if (source.isJsonPrimitive() && source.getAsJsonPrimitive().isString()) {
            return new JsonPrimitive(expand(source.getAsString(), input));
        }
        if (source.isJsonArray()) {
            final var values = new JsonArray();
            for (final var value : source.getAsJsonArray()) {
                values.add(component(value, input));
            }
            return values;
        }
        final JsonElement result = source.deepCopy();
        if (result.isJsonObject()) {
            final var object = result.getAsJsonObject();
            if (object.has("text")) {
                object.addProperty("text", expand(object.get("text").getAsString(), input));
            }
            for (final String key : new String[]{"extra", "with"}) {
                if (object.has(key)) {
                    object.add(key, component(object.get(key), input));
                }
            }
        }
        return result;
    }

}
