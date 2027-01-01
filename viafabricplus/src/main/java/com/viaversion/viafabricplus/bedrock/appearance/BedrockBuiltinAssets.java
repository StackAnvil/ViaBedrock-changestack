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

import net.pistonmaster.stackanvil.assets.BedrockAssets;

import net.pistonmaster.stackanvil.persona.PersonaSources;

import com.google.gson.JsonObject;
import com.viaversion.viafabricplus.bedrock.json.GsonTrees;
import net.pistonmaster.cubeconverter.particle.ParticleDocument;
import net.pistonmaster.stackanvil.audio.BedrockAudio;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntUnaryOperator;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;

/** Loads the versioned built-in resource libraries shipped with the add-on. */
final class BedrockBuiltinAssets {

    private static final String PACK_ID = "2099de18-429a-465a-a49b-fc4710a17bb3";
    private static final String ROOT = "/assets/viafabricplus-bedrock/builtin/";
    private static Contents bundled;

    private BedrockBuiltinAssets() {
    }

    static synchronized Contents load() throws IOException {
        if (bundled == null) {
            final JsonObject manifest;
            try (InputStream input = openResource("manifest.json")) {
                manifest = BedrockAssets.json(input.readNBytes(8 * 1024 * 1024 + 1));
            }
            final Map<String, byte[]> files = BedrockAssets.readFiles(manifest, ProtocolConstants.BEDROCK_VERSION_NAME,
                    BedrockBuiltinAssets::openResource, JsonUiProgram::builtinFile);
            final String version = manifest.get("version").getAsString();
            final Contents contents = index(version, files);
            requireLibrary(files, version, contents.library());
            bundled = contents;
        }
        return bundled;
    }

    private static InputStream openResource(final String name) throws IOException {
        // Core resources live in the ViaBedrock JAR, so resolve them through one of its classes.
        final InputStream input = name.startsWith("/")
                ? BedrockProtocol.class.getResourceAsStream(name)
                : BedrockBuiltinAssets.class.getResourceAsStream(ROOT + name);
        if (input == null) {
            throw new IOException("The add-on does not include " + name);
        }
        return input;
    }

    static Contents index(final String version, final Map<String, byte[]> files)
            throws IOException {
        try {
            final JsonObject manifest = BedrockAssets.json(files.get("manifest.json"));
            if (!PACK_ID.equals(manifest.getAsJsonObject("header").get("uuid").getAsString())) {
                throw new IOException("The package has a different persona pack");
            }
            final Map<UUID, BedrockMarketplaceAssets.Pack> pieces = new LinkedHashMap<>();
            for (final var entry : files.entrySet()) {
                if (entry.getKey().startsWith("library/")
                        || !entry.getKey().endsWith(".meta.json")
                        || entry.getValue().length == 0) {
                    continue;
                }
                final JsonObject metadata = BedrockAssets.json(entry.getValue());
                if (!metadata.has("piece_id")) {
                    continue;
                }
                final UUID id = UUID.fromString(metadata.get("piece_id").getAsString());
                final String prefix =
                        entry.getKey().substring(0, entry.getKey().lastIndexOf('/') + 1);
                final Map<String, byte[]> local = new LinkedHashMap<>();
                files.forEach(
                        (name, bytes) -> {
                            if (name.startsWith(prefix)) {
                                local.put(name.substring(prefix.length()), bytes);
                            }
                        });
                if (pieces.putIfAbsent(
                                id, new BedrockMarketplaceAssets.Pack(id.toString(), Map.copyOf(local)))
                        != null) {
                    throw new IOException("Duplicate built-in persona piece");
                }
            }
            if (pieces.isEmpty()) {
                throw new IOException("The package has no built-in persona pieces");
            }
            long pixels = 0;
            for (final var piece : pieces.entrySet()) {
                final var textures = PersonaSources.read(piece.getValue());
                for (final var texture : textures) {
                    pixels +=
                            (long) texture.image().getWidth()
                                    * texture.image().getHeight()
                                    * (texture.tintMap() == null ? 1 : 2);
                    if (pixels > 16 * 1024 * 1024) {
                        throw new IOException("Decoded persona textures exceed the size limit");
                    }
                }
            }
            return new Contents(
                    version,
                    Map.copyOf(files),
                    Map.copyOf(pieces),
                    BedrockResourceLibrary.read(files));
        } catch (final RuntimeException e) {
            throw new IOException("Invalid built-in persona metadata", e);
        }
    }

    private static void requireLibrary(final Map<String, byte[]> files, final String version,
            final BedrockResourceLibrary library)
            throws IOException {
        final String[] parts = version.split("\\.");
        if (parts.length != 4
                || !BedrockResourceLibrary.packName(
                        "vanilla_" + String.join(".", Arrays.copyOf(parts, 3)))) {
            throw new IOException("Invalid persona package version");
        }
        final String latest = "vanilla_" + String.join(".", Arrays.copyOf(parts, 3));
        if (!library.packNames().containsAll(List.of("vanilla", "vanilla_base", latest))) {
            throw new IOException("The cache is missing the versioned vanilla resource stack");
        }
        for (final String pack : library.packNames()) {
            final JsonObject manifest = BedrockAssets.json(files.get("library/" + pack + "/manifest.json"));
            final JsonObject header = manifest.getAsJsonObject("header");
            final String expected =
                    pack.equals("vanilla_base")
                            ? "9ae3d2cc-7811-404c-b578-cb27689c8ac5"
                            : "0575c61f-a5da-4b7f-9961-ffda2908861e";
            if (!expected.equals(header.get("uuid").getAsString())) {
                throw new IOException("The package has a different vanilla resource pack");
            }
            if (!pack.equals("vanilla") && !pack.equals("vanilla_base")) {
                final String[] packVersion = pack.substring("vanilla_".length()).split("\\.");
                final var declared = header.getAsJsonArray("version");
                if (declared.size() != 3) {
                    throw new IOException("Invalid vanilla overlay version");
                }
                for (int part = 0; part < 3; part++) {
                    if (declared.get(part).getAsInt()
                            != (part < packVersion.length
                                    ? Integer.parseInt(packVersion[part])
                                    : 0)) {
                        throw new IOException(
                                "The vanilla overlay version does not match its directory");
                    }
                }
            }
        }
        for (final String path : List.of(
                "models/mobs.json", "entity/player.entity.json", "animations/player.animation.json",
                "animation_controllers/player.animation_controllers.json",
                "render_controllers/player.render_controllers.json",
                "sounds/sound_definitions.json", "sounds.json", "texts/en_US.lang")) {
            final byte[] bytes = files.get("library/vanilla/" + path);
            if (bytes == null || bytes.length == 0) {
                throw new IOException("The cache is missing a required player resource: " + path);
            }
        }
        if (!hasResource(files, "sounds/", ".fsb", ".ogg", ".wav")
                || !hasResource(files, "particles/", ".json")
                || !hasResource(files, "textures/particle/", ".png", ".tga")) {
            throw new IOException("The cache is missing the animation effect library");
        }
        if (!hasResource(files, "textures/items/", ".png", ".jpg", ".tga")) {
            throw new IOException("The cache is missing the vanilla image library");
        }
    }

    private static boolean hasResource(
            final Map<String, byte[]> files, final String directory, final String... extensions) {
        return files.entrySet().stream()
                .anyMatch(
                        entry ->
                                entry.getValue().length > 0
                                        && entry.getKey().startsWith("library/vanilla/" + directory)
                                        && Arrays.stream(extensions)
                                                .anyMatch(entry.getKey()::endsWith));
    }

    record Contents(
            String version,
            Map<String, byte[]> files,
            Map<UUID, BedrockMarketplaceAssets.Pack> pieces,
            BedrockResourceLibrary library) {
        JsonObject model(final String identifier) throws IOException {
            return this.library.model(identifier);
        }

        BedrockAudio sound(final String path) throws IOException {
            return BedrockSoundFile.read(this.library.sound(path));
        }

        ResolvedSound soundEvent(
                    final String name,
                    final IntUnaryOperator random,
                    final float volume,
                    final float pitch,
                    final boolean forceNonpositional) throws IOException {
            return this.library.soundEvent(name, random, volume, pitch, forceNonpositional);
        }

        JsonObject particle(final String path) throws IOException {
            BedrockAssets.validPath(path);
            if (!path.startsWith("particles/") || !path.endsWith(".json")) {
                throw new IOException("Invalid built-in particle path");
            }
            return GsonTrees.toMinecraft(ParticleDocument.read(this.library.file(path))).getAsJsonObject();
        }

                BedrockMarketplaceAssets.Pack piece(final String id) throws IOException {
            try {
                final var piece = this.pieces.get(UUID.fromString(id));
                if (piece == null) {
                    throw new IOException(
                            "The built-in persona piece is missing from this game version");
                }
                return piece;
            } catch (final IllegalArgumentException invalid) {
                throw new IOException("Invalid built-in persona identity", invalid);
            }
        }

        record ResolvedSound(
                    BedrockSoundEvent event,
                    BedrockSoundEvent.Selection selection,
                    BedrockAudio audio) {
        }
    }

}
