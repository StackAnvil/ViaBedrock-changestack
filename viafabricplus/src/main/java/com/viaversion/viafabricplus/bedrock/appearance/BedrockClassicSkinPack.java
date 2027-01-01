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

import net.pistonmaster.cubeconverter.resource.ClassicSkinPack;
import com.viaversion.viafabricplus.bedrock.json.GsonTrees;
import net.pistonmaster.cubeconverter.io.PackArchive;
import net.pistonmaster.cubeconverter.resource.PackFiles;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Reads local or account-downloaded Classic Skin packs through the same bounded format reader. */
public record BedrockClassicSkinPack(String name, List<Skin> skins, Map<String, byte[]> files) {

    private static final int MAX_ARCHIVE_BYTES = 64 * 1024 * 1024;
    private static final int MAX_METADATA_BYTES = 1024 * 1024;
    private static final int MAX_SKIN_BYTES = 8 * 1024 * 1024;

    public BedrockClassicSkinPack {
        skins = List.copyOf(skins);
        files = Map.copyOf(files);
    }

    public static BedrockClassicSkinPack read(final Path path) throws IOException {
        return read(path, _ -> null);
    }

    public static BedrockClassicSkinPack read(final Path path, final BedrockClassicModel.ModelSource source) throws IOException {
        if (!Files.isRegularFile(path) || Files.size(path) > MAX_ARCHIVE_BYTES) {
            throw new IOException("The skin pack is missing or too large");
        }
        try (var zip = new PackArchive(path, MAX_ARCHIVE_BYTES, 4096, BedrockClassicSkinPack::safePath)) {
            final var contents = zip.materialize();
            final Map<String, byte[]> files = new HashMap<>();
            for (final String name : contents.files()) {
                files.put(name, contents.get(name));
            }
            return read(path.getFileName().toString(), files, source);
        }
    }

    public static BedrockClassicSkinPack read(final String fallbackName, final Map<String, byte[]> files,
                                              final BedrockClassicModel.ModelSource source) throws IOException {
        return read(fallbackName, files, source, false);
    }

    static BedrockClassicSkinPack readAccountPack(final String fallbackName, final Map<String, byte[]> files,
                                                  final BedrockClassicModel.ModelSource source) throws IOException {
        return read(fallbackName, files, source, true);
    }

    private static BedrockClassicSkinPack read(final String fallbackName, final Map<String, byte[]> files,
                                               final BedrockClassicModel.ModelSource source, final boolean trusted) throws IOException {
        validateFiles(files);
        try {
            final var assets = new ClassicSkinPack(PackFiles.of(files), "en_US", MAX_METADATA_BYTES, BedrockClassicModel.MAX_DOCUMENT_CHARS);
            final String canonicalPackId = assets.id().isBlank() ? "" : UUID.fromString(assets.id()).toString();
            final var models = assets.geometry();
            final var pack = assets.catalog();
            final List<Skin> skins = new ArrayList<>();
            for (final var skin : pack.skins()) {
                final String geometry = skin.geometry();
                final BedrockClassicModel model;
                if (skin.standardGeometry() && !assets.definesGeometry(geometry)) {
                    model = null;
                } else {
                    model = BedrockClassicModel.read(models == null ? "{}" : models.toString(), geometry, source);
                }
                final String texture = assets.image(skin.texture());
                if (texture == null) {
                    continue;
                }
                final String cape = trusted ? assets.image(skin.cape()) : null;
                final var definition = GsonTrees.toMinecraft(skin.source()).getAsJsonObject();
                skins.add(new Skin(skin.name(), texture, skin.slim(), model,
                    BedrockClassicOptions.read(definition, model), cape, canonicalPackId, skin.localizationName(), skin.index()));
            }
            if (skins.isEmpty()) {
                throw new IOException("The skin pack has no supported Classic Skins");
            }
            return new BedrockClassicSkinPack(pack.name().isBlank() ? fallbackName : pack.name(), skins, files);
        } catch (final RuntimeException e) {
            throw new IOException("The skin pack metadata is invalid", e);
        }
    }

    public BufferedImage image(final Skin skin) throws IOException {
        if (!this.skins.contains(skin)) {
            throw new IOException("The skin is not in this pack");
        }
        return skin.model() == null ? BedrockAppearanceStore.readSkin(bytes(this.files, skin.texture(), MAX_SKIN_BYTES))
            : BedrockAppearanceStore.readTexture(bytes(this.files, skin.texture(), MAX_SKIN_BYTES));
    }

    public BufferedImage cape(final Skin skin) throws IOException {
        if (!this.skins.contains(skin)) {
            throw new IOException("The skin is not in this pack");
        }
        return skin.cape() == null ? null : BedrockAppearanceStore.readCape(bytes(this.files, skin.cape(), MAX_SKIN_BYTES));
    }

    private static void validateFiles(final Map<String, byte[]> files) throws IOException {
        if (files.size() > 4096) {
            throw new IOException("The skin pack contains too many files");
        }
        long size = 0;
        for (final var entry : files.entrySet()) {
            if (!safePath(entry.getKey())) {
                throw new IOException("The skin pack contains an invalid path");
            }
            if ((size += entry.getValue().length) > MAX_ARCHIVE_BYTES) {
                throw new IOException("The expanded skin pack is too large");
            }
        }
    }

    private static byte[] bytes(final Map<String, byte[]> files, final String name, final int maxBytes) throws IOException {
        final byte[] data = files.get(name);
        if (data == null || data.length > maxBytes) {
            throw new IOException("Missing or oversized " + name + " in skin pack");
        }
        return data;
    }

    private static boolean safePath(final String name) {
        if (name.isBlank() || name.startsWith("/") || name.contains("\\") || name.contains(":")) {
            return false;
        }
        for (final String part : name.split("/", -1)) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) {
                return false;
            }
        }
        return true;
    }

    public record Skin(String name, String texture, boolean slim, BedrockClassicModel model, BedrockClassicOptions options,
                       String cape, String packId, String localizationName, int index) {
        public String skinId() {
            return this.packId.isBlank() || this.localizationName.isBlank() ? "" : this.packId + "_" + this.localizationName;
        }

        public String recipeId() {
            return this.packId.isBlank() ? "" : this.packId + "." + this.index;
        }
    }

}
