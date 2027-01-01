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

import com.viaversion.viaversion.libs.gson.JsonObject;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/** One lazy locator-only index for a resource generation, in accepted pack override order. */
final class BedrockModelLocatorIndex {

    private final Supplier<List<Document>> documents;
    private final BiConsumer<String, RuntimeException> diagnostics;
    private Map<String, Map<String, BedrockModelLocators.Locator>> locators;

    BedrockModelLocatorIndex(final Supplier<List<Document>> documents,
                            final BiConsumer<String, RuntimeException> diagnostics) {
        this.documents = documents;
        this.diagnostics = diagnostics;
    }

    BedrockModelLocators.Locator get(final String geometry, final String locator) {
        if (locator == null || locator.isBlank()) {
            return null;
        }
        if (this.locators == null) {
            this.locators = this.read();
        }
        return this.locators.getOrDefault(geometry, Map.of()).get(locator);
    }

    void clear() {
        this.locators = null;
    }

    private Map<String, Map<String, BedrockModelLocators.Locator>> read() {
        final Map<String, Map<String, BedrockModelLocators.Locator>> result = new LinkedHashMap<>();
        for (final Document resource : this.documents.get()) {
            try {
                final JsonObject document = resource.content.get();
                final boolean modern = document.has("minecraft:geometry");
                final Map<String, JsonObject> definitions = new LinkedHashMap<>();
                if (modern) {
                    // Validate every identity before publishing this file, just as the former per-model scan did.
                    for (final var entry : document.getAsJsonArray("minecraft:geometry")) {
                        final JsonObject model = entry.getAsJsonObject();
                        final String name = model.getAsJsonObject("description").get("identifier").getAsString();
                        // Keep the first matching definition inside one document.
                        definitions.putIfAbsent(name, model);
                    }
                    // A modern document takes precedence over any legacy keys in that same document.
                    for (final String key : document.keySet()) {
                        if (!definitions.containsKey(key)) {
                            result.put(key, Map.of());
                        }
                    }
                } else {
                    for (final var entry : document.entrySet()) {
                        if (entry.getValue().isJsonObject()) {
                            definitions.put(entry.getKey(), entry.getValue().getAsJsonObject());
                        }
                    }
                }
                for (final var entry : definitions.entrySet()) {
                    try {
                        // An empty winning definition clears lower-pack locators; malformed ones retain them.
                        result.put(entry.getKey(), BedrockModelLocators.model(entry.getValue(), modern));
                    } catch (final RuntimeException invalid) {
                        this.diagnostics.accept(resource.path, invalid);
                    }
                }
            } catch (final RuntimeException invalid) {
                this.diagnostics.accept(resource.path, invalid);
            }
        }
        return Map.copyOf(result);
    }

    record Document(String path, Supplier<JsonObject> content) {
    }

}
