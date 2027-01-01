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
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorMaterialDefinitions;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorOcclusion;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.raphimc.viabedrock.api.resourcepack.NativeActorLibrary;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

/** Resolves one actor's native dependencies below accepted server overrides, off the render thread. */
public final class BedrockEntityResources {

    private static ResourcePackStorage source;
    private static final Map<String, CompletableFuture<Definition>> ACTORS = new HashMap<>();
    // The client entity identifier of each entity file, by its shared bytes. Every actor type scans all entity files, and
    // parsing them again for each type dominated actor loading on servers with hundreds of entity files.
    private static final Map<byte[], String> ENTITY_IDENTIFIERS = Collections.synchronizedMap(new IdentityHashMap<>());
    private static final Map<byte[], Set<String>> CONTROLLER_NAMES = Collections.synchronizedMap(new IdentityHashMap<>());

    private BedrockEntityResources() {
    }

    public static synchronized Definition get(final ResourcePackStorage accepted, final String identifier) {
        if (accepted == null) {
            return null;
        }
        if (source != accepted) {
            ACTORS.values().forEach(result -> result.cancel(false));
            ACTORS.clear();
            ENTITY_IDENTIFIERS.clear();
            CONTROLLER_NAMES.clear();
            source = accepted;
        }
        final var result = ACTORS.computeIfAbsent(identifier, _ -> BedrockActorDependencies.get(accepted).thenApplyAsync(dependencies -> {
            try {
                return merge(dependencies, identifier);
            } catch (final IOException invalid) {
                throw new CompletionException(invalid);
            }
        }));
        // A failed actor keeps its Java fallback for this generation, without repeated log spam.
        return result.isCompletedExceptionally() ? null : result.getNow(null);
    }

    /** Whether the actor's definition for these accepted packs is still resolving. */
    public static synchronized boolean loading(final ResourcePackStorage accepted, final String identifier) {
        if (accepted == null || source != accepted) {
            return false;
        }
        final var result = ACTORS.get(identifier);
        return result != null && !result.isDone();
    }

    static Definition merge(final BedrockResourceLibrary builtin,
                                     final List<NativeActorLibrary.Layer> accepted, final String identifier) throws IOException {
        return merge(BedrockActorDependencies.merge(builtin, accepted), identifier);
    }

    private static Definition merge(final BedrockActorDependencies.Resolved dependencies, final String identifier) throws IOException {
        final var library = dependencies.library();
        final var entity = library.entity(identifier);
        if (entity == null) {
            return null;
        }
        final var description = entity.getAsJsonObject("description");
        final Set<String> controllers = new HashSet<>();
        if (description.has("render_controllers")) {
            for (final var reference : description.getAsJsonArray("render_controllers")) {
                if (reference.isJsonObject()) {
                    controllers.addAll(reference.getAsJsonObject().keySet());
                } else {
                    controllers.add(reference.getAsString());
                }
            }
        }
        final Set<String> textures = new HashSet<>();
        if (description.has("textures")) {
            description.getAsJsonObject("textures").entrySet()
                .forEach(entry -> textures.add(entry.getValue().getAsString()));
        }
        final var hardcoded = BedrockHardcodedActor.of(identifier);
        if (hardcoded != null) {
            textures.addAll(hardcoded.textures());
        }
        // A pack can contain thousands of files. Build the extension boundary once per texture.
        final String[] texturePrefixes = textures.stream().map(texture -> texture + ".").toArray(String[]::new);
        final var layers = dependencies.layers();
        final List<NativeActorLibrary.Layer> selected = new ArrayList<>();
        for (final var layer : layers) {
            final Map<String, byte[]> files = new LinkedHashMap<>();
            for (final var entry : layer.resources().entrySet()) {
                final String path = entry.getKey();
                if (path.startsWith("entity/") && path.endsWith(".json")
                        && identifier.equals(ENTITY_IDENTIFIERS.computeIfAbsent(entry.getValue(), BedrockEntityResources::entityIdentifier))) {
                    files.put(path, entry.getValue());
                }
                if (path.equals("manifest.json") || path.startsWith("materials/") || path.startsWith("animations/")
                        || path.startsWith("animation_controllers/")
                        // Player skins inspect every server controller file to detect overrides.
                        || (path.startsWith("render_controllers/")
                            && (identifier.equals("minecraft:player") || usesController(entry.getValue(), controllers)))
                        || matchesTexture(path, texturePrefixes)) {
                    files.put(path, entry.getValue());
                }
            }
            selected.add(new NativeActorLibrary.Layer(layer.server(), files));
        }
        // Normalize only this actor's geometry, resolving legacy parents against the complete library.
        final JsonArray geometries = new JsonArray();
        if (description.has("geometry")) {
            for (final var entry : description.getAsJsonObject("geometry").entrySet()) {
                final String name = entry.getValue().getAsString();
                final var document = library.model(name);
                if (document == null) {
                    continue;
                }
                if (document.has("minecraft:geometry")) {
                    document.getAsJsonArray("minecraft:geometry").forEach(geometries::add);
                } else {
                    geometries.add(BedrockLegacyGeometry.read(document, name, library::model));
                }
            }
        }
        final JsonObject model = new JsonObject();
        model.addProperty("format_version", "1.12.0");
        model.add("minecraft:geometry", geometries);
        final JsonObject definition = new JsonObject();
        final JsonObject manifest = new JsonObject();
        // The catalog already applied each file's format rules before merging the layers.
        definition.add("minecraft:client_entity", entity);
        manifest.addProperty("format_version", 2);
        final var header = new JsonObject();
        header.addProperty("name", "Resolved native actor");
        header.addProperty("uuid", UUID.nameUUIDFromBytes(identifier.getBytes(StandardCharsets.UTF_8)).toString());
        final var version = new JsonArray();
        version.add(1);
        version.add(0);
        version.add(0);
        header.add("version", version);
        manifest.add("header", header);
        selected.add(new NativeActorLibrary.Layer(false, Map.of(
                "manifest.json", bytes(manifest), "entity/resolved.json", bytes(definition), "models/entity/resolved.json", bytes(model))));
        return new Definition(ResourcePackStorage.nativeActors(selected, library.baseGameVersion()), library, identifier);
    }

    private static boolean usesController(final byte[] bytes, final Set<String> controllers) {
        final var names = CONTROLLER_NAMES.computeIfAbsent(bytes, data -> {
            try {
                final var root = JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
                return root.has("render_controllers") ? Set.copyOf(root.getAsJsonObject("render_controllers").keySet()) : Set.of();
            } catch (final RuntimeException _) {
                return null; // Let ViaBedrock handle invalid documents.
            }
        });
        return names == null || !Collections.disjoint(names, controllers);
    }

    private static boolean matchesTexture(final String path, final String[] prefixes) {
        for (final String prefix : prefixes) {
            if (path.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static String entityIdentifier(final byte[] bytes) {
        final var nativeEntity = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8))
                .getAsJsonObject().getAsJsonObject("minecraft:client_entity");
        return nativeEntity == null ? "" : nativeEntity.getAsJsonObject("description").get("identifier").getAsString();
    }

    private static byte[] bytes(final JsonObject json) {
        return json.toString().getBytes(StandardCharsets.UTF_8);
    }

    public static synchronized void clear() {
        source = null;
        ACTORS.values().forEach(result -> result.cancel(false));
        ACTORS.clear();
        ENTITY_IDENTIFIERS.clear();
        CONTROLLER_NAMES.clear();
        BedrockActorDependencies.clear();
    }

    /** Actor-local geometry storage paired with the complete shared animation and effect library. */
    public static final class Definition {
        private final ResourcePackStorage packs;
        private final BedrockResourceLibrary library;
        private final String identifier;
        private final boolean ignoresOcclusion;

        private Definition(final ResourcePackStorage packs, final BedrockResourceLibrary library, final String identifier) {
            this.packs = packs;
            this.library = library;
            this.identifier = identifier;
            this.ignoresOcclusion = BedrockActorOcclusion.ignoresOcclusion(
                    packs.resources().entities().get(identifier).resources().materials().values(),
                    BedrockActorMaterialDefinitions.load(packs));
        }

        public ResourcePackStorage packs() {
            return this.packs;
        }

        public boolean ignoresOcclusion() {
            return this.ignoresOcclusion;
        }

        public BedrockActorAnimation animation() throws IOException {
            return this.animation(BedrockClassicOptions.EMPTY);
        }

        public BedrockActorAnimation animation(final BedrockClassicOptions options) throws IOException {
            synchronized (this.library) {
                return BedrockActorAnimation.read(this.library.entity(this.identifier).getAsJsonObject("description"),
                        options.animations(), this.library);
            }
        }
    }

}
