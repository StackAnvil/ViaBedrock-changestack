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
package net.raphimc.viabedrock.api.resourcepack.http;

import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Backend-only disk cache index for one conversion key. It names the content-addressed ZIP and holds the converted
 * model scales, readiness, and unresolved assets that the backend needs. Java clients never receive this metadata.
 */
final class ConverterDataManifest {

    static final String SUFFIX = ".converter.json";
    private static final int VERSION = 2;
    private static final Pattern SHA1 = Pattern.compile("[0-9a-f]{40}");

    private ConverterDataManifest() {
    }

    static byte[] encodeIndex(final String sha1, final Map<String, Object> data) {
        if (!SHA1.matcher(sha1).matches()) {
            throw new IllegalArgumentException("Invalid converted pack digest");
        }
        final JsonObject manifest = encode(data);
        manifest.addProperty("sha1", sha1);
        return manifest.toString().getBytes(StandardCharsets.UTF_8);
    }

    static Index decodeIndex(final String source) {
        final JsonObject manifest = JsonParser.parseString(source).getAsJsonObject();
        final String sha1 = manifest.get("sha1").getAsString();
        if (!SHA1.matcher(sha1).matches()) {
            throw new IllegalArgumentException("Invalid converted pack digest");
        }
        return new Index(sha1, decode(manifest));
    }

    static JsonObject encode(final Map<String, Object> data) {
        final JsonObject manifest = new JsonObject();
        manifest.addProperty("version", VERSION);
        final JsonObject scales = new JsonObject();
        final JsonObject attachables = new JsonObject();
        final JsonArray itemVariants = new JsonArray();
        final JsonObject missing = new JsonObject();
        data.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            if (entry.getKey().startsWith("ce_") && entry.getKey().endsWith("_scale") && entry.getValue() instanceof Number scale && Float.isFinite(scale.floatValue())) {
                scales.addProperty(entry.getKey(), scale.doubleValue());
            } else if (entry.getKey().startsWith("ca_") && entry.getValue() instanceof Boolean ready) {
                attachables.addProperty(entry.getKey(), ready);
            } else if (entry.getKey().startsWith("it_") && Boolean.TRUE.equals(entry.getValue())) {
                itemVariants.add(entry.getKey());
            } else if (entry.getKey().startsWith("model_missing_") && entry.getValue() instanceof String reason) {
                missing.addProperty(entry.getKey(), reason);
            } else {
                throw new IllegalArgumentException("Unsupported converter metadata " + entry.getKey());
            }
        });
        manifest.add("entity_scales", scales);
        manifest.add("attachable_models", attachables);
        manifest.add("item_variants", itemVariants);
        manifest.add("unresolved_models", missing);
        return manifest;
    }

    static Map<String, Object> decode(final JsonObject manifest) {
        if (!manifest.has("version") || manifest.get("version").getAsInt() != VERSION) {
            throw new IllegalArgumentException("Unsupported converter metadata version");
        }
        final Map<String, Object> data = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : manifest.getAsJsonObject("entity_scales").entrySet()) {
            final float scale = entry.getValue().getAsFloat();
            if (!entry.getKey().startsWith("ce_") || !entry.getKey().endsWith("_scale") || !Float.isFinite(scale)) {
                throw new IllegalArgumentException("Invalid converted entity scale");
            }
            data.put(entry.getKey(), scale);
        }
        for (Map.Entry<String, JsonElement> entry : manifest.getAsJsonObject("attachable_models").entrySet()) {
            if (!entry.getKey().startsWith("ca_") || !entry.getValue().getAsJsonPrimitive().isBoolean()) {
                throw new IllegalArgumentException("Invalid converted attachable readiness");
            }
            data.put(entry.getKey(), entry.getValue().getAsBoolean());
        }
        for (JsonElement variant : manifest.getAsJsonArray("item_variants")) {
            if (!variant.getAsJsonPrimitive().isString() || !variant.getAsString().startsWith("it_")) {
                throw new IllegalArgumentException("Invalid converted item variant");
            }
            data.put(variant.getAsString(), true);
        }
        for (Map.Entry<String, JsonElement> entry : manifest.getAsJsonObject("unresolved_models").entrySet()) {
            if (!entry.getKey().startsWith("model_missing_") || !entry.getValue().getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException("Invalid unresolved model asset");
            }
            data.put(entry.getKey(), entry.getValue().getAsString());
        }
        return Map.copyOf(data);
    }

    record Index(String sha1, Map<String, Object> converterData) {
    }

}
