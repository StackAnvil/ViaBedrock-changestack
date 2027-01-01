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

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.tukaani.xz.LZMA2Options;
import org.tukaani.xz.XZOutputStream;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockSharedCoreImagesTest {

    private static final String MODEL = "library/vanilla/models/mobs.json";
    private static final String TEXTURE = "library/vanilla/textures/pixels.png";

    @Test
    void restoresSharedTexturesFromTheCoreImageBundle() throws Exception {
        final byte[] archive = zip(Map.of(MODEL, new byte[] {1}));
        final byte[] images = zip(Map.of("manifest.json", "{\"format\":2,\"files\":[]}".getBytes(StandardCharsets.UTF_8), TEXTURE, new byte[] {2, 3}));
        final var files = BedrockAssets.readFiles(manifest(archive, images), "1.26.51", open(archive, images), _ -> null);
        assertEquals(2, files.size());
        assertArrayEquals(new byte[] {1}, files.get(MODEL));
        assertArrayEquals(new byte[] {2, 3}, files.get(TEXTURE));
    }

    @Test
    void restoresCoreImagesThatTheBundleLeavesToTheUiLayer() throws Exception {
        final byte[] archive = zip(Map.of(MODEL, new byte[] {1}));
        final var record = new JsonObject();
        record.addProperty("path", TEXTURE);
        record.addProperty("sha256", BedrockAssets.hash(new byte[] {2, 3}));
        record.addProperty("ui", true);
        final var records = new JsonArray();
        records.add(record);
        final var imageManifest = new JsonObject();
        imageManifest.addProperty("format", 2);
        imageManifest.add("files", records);
        final byte[] images = zip(Map.of("manifest.json", imageManifest.toString().getBytes(StandardCharsets.UTF_8)));
        final var manifest = manifest(archive, images);
        final var files = BedrockAssets.readFiles(manifest, "1.26.51", open(archive, images),
                path -> path.equals("textures/pixels.png") ? new byte[] {2, 3} : null);
        assertArrayEquals(new byte[] {2, 3}, files.get(TEXTURE));
        // The record digest rejects a UI layer without the image or with other bytes.
        assertThrows(IOException.class,
                () -> BedrockAssets.readFiles(manifest, "1.26.51", open(archive, images), _ -> null));
        assertThrows(IOException.class, () -> BedrockAssets.readFiles(manifest, "1.26.51",
                open(archive, images), _ -> new byte[] {2, 4}));
    }

    @Test
    void rejectsTheChangedCoreImageBundle() throws Exception {
        final byte[] archive = zip(Map.of(MODEL, new byte[] {1}));
        final byte[] images = zip(Map.of(TEXTURE, new byte[] {2, 3}));
        final var manifest = manifest(archive, images);
        final byte[] changed = images.clone();
        changed[changed.length - 1] ^= 1;
        assertThrows(IOException.class,
                () -> BedrockAssets.readFiles(manifest, "1.26.51", open(archive, changed), _ -> null));
    }

    @Test
    void rejectsTheCoreImageThatRepeatsAnArchiveResource() throws Exception {
        final byte[] archive = zip(Map.of(TEXTURE, new byte[] {1}));
        final byte[] images = zip(Map.of(TEXTURE, new byte[] {2, 3}));
        assertThrows(IOException.class,
                () -> BedrockAssets.readFiles(manifest(archive, images), "1.26.51", open(archive, images), _ -> null));
    }

    private static BedrockAssets.ResourceOpener open(final byte[] archive, final byte[] images) {
        return name -> new ByteArrayInputStream(name.equals(BedrockAssets.CORE_IMAGES) ? images : archive);
    }

    /** One one-byte file in the archive, and one two-byte image in the core bundle. */
    private static JsonObject manifest(final byte[] archive, final byte[] images) {
        final var manifest = new JsonObject();
        manifest.addProperty("format", 1);
        manifest.addProperty("version", "1.26.51.1");
        manifest.addProperty("protocolVersion", "1.26.51");
        manifest.addProperty("files", 2);
        manifest.addProperty("expandedBytes", 3);
        final var entry = new JsonObject();
        entry.addProperty("name", "builtin-01.zip.xz");
        entry.addProperty("sha256", BedrockAssets.hash(archive));
        entry.addProperty("files", 1);
        entry.addProperty("expandedBytes", 1);
        final var archives = new JsonArray();
        archives.add(entry);
        manifest.add("archives", archives);
        final var shared = new JsonObject();
        shared.addProperty("sha256", BedrockAssets.hash(images));
        shared.addProperty("files", 1);
        shared.addProperty("expandedBytes", 2);
        manifest.add("images", shared);
        return manifest;
    }

    /** A ZIP inside one xz stream, like the bundled archives. */
    private static byte[] zip(final Map<String, byte[]> entries) throws IOException {
        final var output = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(new XZOutputStream(output, new LZMA2Options()))) {
            for (final var entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return output.toByteArray();
    }

}
