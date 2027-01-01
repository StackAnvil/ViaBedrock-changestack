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
package net.raphimc.viabedrock.protocol.provider;

import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import net.raphimc.viabedrock.api.resourcepack.BaseGameVersion;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import org.tukaani.xz.XZInputStream;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.zip.ZipInputStream;

/**
 * Optional versioned images retain native paths and lower-priority overlay order. The bundle omits
 * images that the bundled UI layer carries with the same bytes at the same pack path; their manifest
 * records are marked {@code ui} and are read from that layer, so the JAR stores each image once.
 */
final class BundledImagePacks {

    /** A 64 MiB LZMA2 dictionary plus decoder state, in KiB. */
    static final int XZ_MEMORY_LIMIT_KIB = 65 * 1024;
    private static List<ResourcePack> bundled;

    private BundledImagePacks() {
    }

    static synchronized List<ResourcePack> load() throws IOException {
        if (bundled == null) {
            try (InputStream input = BundledImagePacks.class.getResourceAsStream("/assets/viabedrock/builtin_images.zip.xz")) {
                bundled = input == null ? List.of() : read(input, ProtocolConstants.BEDROCK_VERSION_NAME, JsonUiProgram::builtinFile);
            }
        }
        return bundled;
    }

    /**
     * Reads the bundle, a ZIP with stored entries inside one xz stream. {@code uiFiles} returns a file of
     * the bundled UI layer by path, or {@code null}.
     */
    static List<ResourcePack> read(final InputStream input, final String protocolVersion,
                                   final Function<String, byte[]> uiFiles) throws IOException {
        try {
            final Map<String, byte[]> files = new LinkedHashMap<>();
            long total = 0;
            try (var xz = new XZInputStream(input, XZ_MEMORY_LIMIT_KIB);
                 var zip = new ZipInputStream(xz)) {
                for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                    final String path = entry.getName();
                    if (entry.isDirectory() || files.size() >= 32769 || !safePath(path)) {
                        throw new IOException("Invalid bundled image entry");
                    }
                    final byte[] bytes = zip.readNBytes(32 * 1024 * 1024 + 1);
                    total += bytes.length;
                    if (bytes.length == 0 || bytes.length > 32 * 1024 * 1024 || total > 256L * 1024 * 1024
                            || files.putIfAbsent(path, bytes) != null) {
                        throw new IOException("Invalid bundled image size or duplicate entry");
                    }
                }
                // The ZIP reader stops at the central directory. Read the rest so the xz check runs.
                xz.transferTo(OutputStream.nullOutputStream());
            }
            final byte[] metadata = files.remove("manifest.json");
            if (metadata == null) {
                throw new IOException("Missing bundled image manifest");
            }
            final JsonObject manifest = JsonParser.parseString(new String(metadata, StandardCharsets.UTF_8)).getAsJsonObject();
            final String version = manifest.get("version").getAsString();
            if (manifest.get("format").getAsInt() != 2 || !version.matches("[0-9]+\\.[0-9]+\\.[0-9]+\\.[0-9]+")
                    || !version.startsWith(protocolVersion + '.')) {
                throw new IOException("Bundled images do not match the target version");
            }
            final Map<String, InMemoryContent> packs = new LinkedHashMap<>();
            String previous = null;
            for (final var value : manifest.getAsJsonArray("packs")) {
                final String name = value.getAsString();
                if (!name.matches("vanilla(?:_base|_[0-9]+\\.[0-9]+(?:\\.[0-9]+)?)?")
                        || previous != null && compare(previous, name) >= 0 || compare(name, "vanilla_" + protocolVersion) > 0
                        || packs.putIfAbsent(name, new InMemoryContent()) != null) {
                    throw new IOException("Invalid bundled image overlay order");
                }
                previous = name;
            }
            if (packs.isEmpty() || packs.size() > 256) {
                throw new IOException("Invalid bundled image layers");
            }
            for (final var value : manifest.getAsJsonArray("files")) {
                final var record = value.getAsJsonObject();
                final String path = record.get("path").getAsString();
                final int separator = path.indexOf('/', "library/".length());
                if (!path.startsWith("library/") || separator < 0) {
                    throw new IOException("Invalid bundled image layer path");
                }
                final var pack = packs.get(path.substring("library/".length(), separator));
                final String resource = path.substring(separator + 1);
                final boolean shared = record.has("ui") && record.get("ui").getAsBoolean();
                final byte[] bytes = shared ? uiFiles.apply(resource) : files.remove(path);
                if (bytes == null || !hash(bytes).equals(record.get("sha256").getAsString())) {
                    throw new IOException("Bundled image identity mismatch");
                }
                if (pack == null || !resource.startsWith("textures/") || !(resource.endsWith(".png") || resource.endsWith(".jpg")
                        || resource.endsWith(".tga") || resource.endsWith(".jpeg") || resource.equals("textures/flipbook_textures.json")
                        || resource.equals("textures/item_texture.json") || resource.equals("textures/terrain_texture.json"))) {
                    throw new IOException("Unsupported bundled image resource");
                }
                pack.put(resource, bytes);
            }
            if (!files.isEmpty()) {
                throw new IOException("Unindexed bundled images");
            }
            final List<ResourcePack> result = new ArrayList<>();
            for (final var entry : packs.entrySet()) {
                if (entry.getValue().size() == 0) {
                    throw new IOException("Empty bundled image layer");
                }
                final JsonObject pack = new JsonObject();
                final JsonObject header = new JsonObject();
                pack.addProperty("format_version", 2);
                header.addProperty("name", "Licensed native images: " + entry.getKey());
                header.addProperty("uuid", UUID.nameUUIDFromBytes(("viabedrock/builtin-images/" + version + '/' + entry.getKey())
                        .getBytes(StandardCharsets.UTF_8)).toString());
                final JsonArray revision = new JsonArray();
                revision.add(1);
                revision.add(0);
                revision.add(0);
                header.add("version", revision);
                final var minimum = BaseGameVersion.vanillaLayer(entry.getKey());
                final JsonArray minimumVersion = new JsonArray();
                minimumVersion.add(minimum.major());
                minimumVersion.add(minimum.minor());
                minimumVersion.add(minimum.patch());
                header.add("min_engine_version", minimumVersion);
                pack.add("header", header);
                entry.getValue().putJson("manifest.json", pack);
                result.add(new ResourcePack(entry.getValue()));
            }
            return List.copyOf(result);
        } catch (final RuntimeException invalid) {
            throw new IOException("Invalid bundled image manifest", invalid);
        }
    }

    private static int compare(final String left, final String right) {
        final int leftRank = left.equals("vanilla") ? 0 : left.equals("vanilla_base") ? 1 : 2;
        final int rightRank = right.equals("vanilla") ? 0 : right.equals("vanilla_base") ? 1 : 2;
        if (leftRank != rightRank) {
            return Integer.compare(leftRank, rightRank);
        }
        if (leftRank < 2) {
            return 0;
        }
        final String[] a = left.substring(8).split("\\.");
        final String[] b = right.substring(8).split("\\.");
        for (int index = 0; index < 3; index++) {
            final int difference = Integer.compare(index < a.length ? Integer.parseInt(a[index]) : 0,
                    index < b.length ? Integer.parseInt(b[index]) : 0);
            if (difference != 0) {
                return difference;
            }
        }
        return 0;
    }

    private static boolean safePath(final String path) {
        return !path.isEmpty() && !path.startsWith("/") && !path.contains("\\") && !path.contains(":") && !path.contains("\0")
                && Arrays.stream(path.split("/", -1)).noneMatch(part -> part.isEmpty() || part.equals(".") || part.equals(".."));
    }

    private static String hash(final byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (final NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

}
