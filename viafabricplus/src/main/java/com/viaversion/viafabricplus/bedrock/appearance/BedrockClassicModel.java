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
package com.viaversion.viafabricplus.bedrock.appearance;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.regex.Pattern;

/** Selected custom geometry from a Classic Skin pack, normalized for persistence and transport. */
public record BedrockClassicModel(String geometry, String identifier) {

    static final int MAX_MODEL_DEPTH = 32;
    static final Pattern IDENTIFIER = Pattern.compile("geometry\\.[a-zA-Z0-9_.'-]{1,128}");
    /** A selected model; detailed 4D Classic Skins exceed 1.6 MiB of compact JSON. */
    static final int MAX_MODEL_CHARS = 4 * 1024 * 1024;
    /** A pack geometry file, which can hold several such models. */
    static final int MAX_DOCUMENT_CHARS = 16 * 1024 * 1024;

    public static BedrockClassicModel read(final String data, final String identifier)
            throws IOException {
        return read(data, identifier, _ -> null);
    }

    public static BedrockClassicModel read(
            final String data, final String identifier, final ModelSource source)
            throws IOException {
        if (data.length() > MAX_DOCUMENT_CHARS || !IDENTIFIER.matcher(identifier).matches()) {
            throw new IOException("The classic skin geometry is too large or has an invalid name");
        }
        try {
            final JsonObject document = JsonParser.parseString(data).getAsJsonObject();
            JsonObject selected = null;
            if (document.has("minecraft:geometry")) {
                for (final var element : document.getAsJsonArray("minecraft:geometry")) {
                    final JsonObject model = element.getAsJsonObject();
                    if (identifier.equals(
                            model.getAsJsonObject("description").get("identifier").getAsString())) {
                        if (selected != null) {
                            throw new IOException("The skin geometry name is ambiguous");
                        }
                        // This document is private to the reader. Avoid copying before the depth check.
                        selected = model;
                    }
                }
                if (selected == null) {
                    selected = BedrockLegacyGeometry.read(new JsonObject(), identifier, source);
                }
            } else {
                selected = BedrockLegacyGeometry.read(document, identifier, source);
            }
            if (selected == null) {
                throw new IOException("The pack is missing the selected skin geometry");
            }
            final JsonObject description = selected.getAsJsonObject("description");
            for (final String dimension : new String[] {"texture_width", "texture_height"}) {
                // Like the legacy format, a model without a texture size uses the 64x64 skin layout.
                if (!description.has(dimension)) {
                    description.addProperty(dimension, 64);
                }
                final int size = description.get(dimension).getAsInt();
                if (size < 1 || size > 1024) {
                    throw new IOException("The skin geometry texture size is invalid");
                }
            }
            validateNumbers(selected, 0);
            final JsonArray bones = selected.getAsJsonArray("bones");
            if (bones == null || bones.size() > 256) {
                throw new IOException("The skin geometry has too many bones");
            }
            final Map<String, String> parents = new HashMap<>();
            int cubes = 0;
            for (final var element : bones) {
                final JsonObject bone = element.getAsJsonObject();
                if (bone.has("parent") && bone.get("parent").isJsonNull()) {
                    bone.remove("parent");
                }
                final String name = bone.get("name").getAsString();
                if (name.isBlank()
                        || parents.putIfAbsent(
                                        name,
                                        bone.has("parent") ? bone.get("parent").getAsString() : "")
                                != null) {
                    throw new IOException("The skin geometry has a duplicate or empty bone name");
                }
                if (bone.has("cubes") && (cubes += bone.getAsJsonArray("cubes").size()) > 2048) {
                    throw new IOException("The skin geometry has too many cubes");
                }
            }
            for (final String name : parents.keySet()) {
                final var visited = new HashSet<String>();
                String ancestor = name;
                while (!ancestor.isEmpty()) {
                    if (!visited.add(ancestor) || !parents.containsKey(ancestor)) {
                        throw new IOException("The skin geometry has an invalid bone hierarchy");
                    }
                    ancestor = parents.get(ancestor);
                }
            }
            final JsonArray models = new JsonArray();
            models.add(selected);
            final JsonObject normalized = new JsonObject();
            normalized.addProperty("format_version", "1.12.0");
            normalized.add("minecraft:geometry", models);
            final String geometry = normalized.toString();
            if (geometry.length() > MAX_MODEL_CHARS) {
                throw new IOException("The assembled skin geometry is too large");
            }
            if (BedrockGeometryModel.fromJson(geometry).size() != 1) {
                throw new IOException("The skin geometry could not be decoded");
            }
            return new BedrockClassicModel(geometry, identifier);
        } catch (final RuntimeException e) {
            throw new IOException("The classic skin geometry is invalid", e);
        }
    }

    private static void validateNumbers(final JsonElement element, final int depth)
            throws IOException {
        validateNumbers(element, depth, false);
    }

    /**
     * Bounds coordinates and sizes. Poly mesh indices only need to be vertex numbers: detailed
     * meshes exceed 32768 vertices, and the mesh builder checks each index against its list.
     */
    private static void validateNumbers(final JsonElement element, final int depth, final boolean indices)
            throws IOException {
        if (depth > MAX_MODEL_DEPTH) {
            throw new IOException("The skin geometry is nested too deeply");
        }
        if (element.isJsonObject()) {
            for (final var entry : element.getAsJsonObject().entrySet()) {
                validateNumbers(entry.getValue(), depth + 1, "polys".equals(entry.getKey()));
            }
        } else if (element.isJsonArray()) {
            for (final var item : element.getAsJsonArray()) {
                validateNumbers(item, depth + 1, indices);
            }
        } else if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
            final double value = element.getAsDouble();
            if (indices ? value < 0 || value > Integer.MAX_VALUE || value != Math.rint(value)
                    : !Double.isFinite(value) || Math.abs(value) > 32768) {
                throw new IOException("The skin geometry contains an invalid coordinate");
            }
        }
    }

    public String resourcePatch() {
        final JsonObject bindings = new JsonObject();
        final JsonObject patch = new JsonObject();
        bindings.addProperty("default", this.identifier);
        patch.add("geometry", bindings);
        return patch.toString();
    }

    @FunctionalInterface
    public interface ModelSource {
        JsonObject find(String identifier) throws IOException;
    }

}
