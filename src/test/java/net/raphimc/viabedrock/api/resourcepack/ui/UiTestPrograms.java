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
package net.raphimc.viabedrock.api.resourcepack.ui;

import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Builds a program from compact {@code {"definitions": {"namespace.name": {"parent", "value"}}}} fixtures. */
public final class UiTestPrograms {

    private UiTestPrograms() {
    }

    /** A storage whose Java pack loaded and whose frontend confirmed the program under generation 1. */
    public static ResourcePackStorage confirmed(final ResourcePackStorage storage) {
        storage.setLoadedOnJavaClient();
        storage.setUiContextToken("1".repeat(64));
        storage.confirmUiContext(new NativeUiContext.Confirmation(1, "1".repeat(64)));
        return storage;
    }

    public static JsonUiProgram fromDefinitions(final String source) {
        final JsonObject definitions = JsonParser.parseString(source).getAsJsonObject().getAsJsonObject("definitions");
        final Map<String, JsonObject> documents = new LinkedHashMap<>();
        for (final Map.Entry<String, JsonElement> entry : definitions.entrySet()) {
            final int dot = entry.getKey().indexOf('.');
            final String namespace = entry.getKey().substring(0, dot);
            final JsonObject definition = entry.getValue().getAsJsonObject();
            final String parent = definition.has("parent") && !definition.get("parent").isJsonNull() ? definition.get("parent").getAsString() : "";
            final JsonObject document = documents.computeIfAbsent(namespace, name -> {
                final JsonObject created = new JsonObject();
                created.addProperty("namespace", name);
                return created;
            });
            document.add(entry.getKey().substring(dot + 1) + (parent.isEmpty() ? "" : "@" + parent), definition.get("value").deepCopy());
        }
        final Map<String, byte[]> files = new LinkedHashMap<>();
        documents.forEach((namespace, document) -> files.put("ui/" + namespace + ".json", document.toString().getBytes(StandardCharsets.UTF_8)));
        return new JsonUiProgram(List.of(files));
    }

}
