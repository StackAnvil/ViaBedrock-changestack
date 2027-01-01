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

import com.viaversion.viafabricplus.bedrock.json.GsonTrees;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.pistonmaster.cubeconverter.parser.bedrock.geometry.LegacyGeometry;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashSet;
import java.util.Set;

/** Resolves legacy geometry inheritance before its model reaches the renderer or wire format. */
final class BedrockLegacyGeometry {

    private BedrockLegacyGeometry() {
    }

    static JsonObject read(
            final JsonObject document,
            final String identifier,
            final BedrockClassicModel.ModelSource source)
            throws IOException {
        final var names = validate(document);
        final var external = names.contains(identifier) ? null : source.find(identifier);
        if (!names.contains(identifier) && external == null) {
            return null;
        }
        final JsonObject selected;
        try {
            // Resource packs use Minecraft Gson, while CubeConverter uses ViaVersion Gson.
            final var resolved = LegacyGeometry.resolveSkin(GsonTrees.toViaVersion(document).getAsJsonObject(),
                    identifier, name -> {
                        try {
                            final var library = identifier.equals(name) ? external : source.find(name);
                            if (library == null) {
                                return null;
                            }
                            validate(library);
                            return GsonTrees.toViaVersion(library).getAsJsonObject();
                        } catch (final IOException failure) {
                            throw new UncheckedIOException(failure);
                        }
                    });
            selected = GsonTrees.toMinecraft(resolved).getAsJsonObject();
        } catch (final UncheckedIOException failure) {
            throw failure.getCause();
        } catch (final IllegalArgumentException failure) {
            throw new IOException("Invalid legacy geometry", failure);
        }
        return selected;
    }

    private static void checkDepth(final JsonElement value, final int remaining) throws IOException {
        if (remaining < 0) {
            throw new IOException("The skin geometry is nested too deeply");
        }
        if (value instanceof JsonArray array) {
            for (final var child : array) {
                checkDepth(child, remaining - 1);
            }
        } else if (value instanceof JsonObject object) {
            for (final var entry : object.entrySet()) {
                checkDepth(entry.getValue(), remaining - 1);
            }
        }
    }

    private static Set<String> validate(final JsonObject document) throws IOException {
        // Both Gson conversions traverse every sibling. Allow the document and modern geometry array
        // above the model, without applying the selected model's numeric bounds to unrelated data.
        checkDepth(document, BedrockClassicModel.MAX_MODEL_DEPTH + 2);
        final Set<String> definitions = new HashSet<>();
        boolean inherited = false;
        for (final var entry : document.entrySet()) {
            if (!entry.getKey().startsWith("geometry.")) {
                continue;
            }
            final String[] names = entry.getKey().split(":", -1);
            if (names.length > 2
                    || names.length == 2
                            && !BedrockClassicModel.IDENTIFIER.matcher(names[1]).matches()) {
                throw new IOException("The classic skin geometry has an invalid parent name");
            }
            if (!BedrockClassicModel.IDENTIFIER.matcher(names[0]).matches()
                    || !definitions.add(names[0])) {
                throw new IOException("The skin geometry name is ambiguous");
            }
            inherited |= names.length == 2;
        }
        if (inherited && document.has("format_version")) {
            final String[] version = document.get("format_version").getAsString().split("\\.");
            if (Integer.parseInt(version[0]) > 1
                    || Integer.parseInt(version[0]) == 1
                            && version.length > 1
                            && Integer.parseInt(version[1]) >= 12) {
                throw new IOException("Geometry inheritance requires a format version before 1.12");
            }
        }
        return definitions;
    }

}
