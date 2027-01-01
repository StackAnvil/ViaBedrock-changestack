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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/** Reads private native-package fixtures for independent asset comparisons. */
final class NativeAssetFixture {

    private NativeAssetFixture() {
    }

    static Map<String, byte[]> read(final Path raw) throws IOException {
        final Map<String, byte[]> files = new LinkedHashMap<>();
        final Map<String, byte[]> archives = new LinkedHashMap<>();
        long inputBytes = 0;
        long expandedBytes = 0;
        try (var paths = Files.walk(raw)) {
            for (final Path path : paths.sorted().toList()) {
                if (Files.isSymbolicLink(path)) {
                    throw new IOException("Persona assets contain a symbolic link");
                }
                if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
                    continue;
                }
                final String name = raw.relativize(path).toString().replace('\\', '/');
                validPath(name);
                final long size = Files.size(path);
                if (size > 32L * 1024 * 1024 || (inputBytes += size) > 256L * 1024 * 1024) {
                    throw new IOException("Persona assets exceed the size limit");
                }
                final byte[] bytes = Files.readAllBytes(path);
                final String[] parts = name.split("/", 3);
                final boolean libraryArchive =
                        parts.length == 3
                                && parts[0].equals("library")
                                && BedrockResourceLibrary.packName(parts[1])
                                && parts[2].startsWith("__brarchive/");
                if ((name.startsWith("__brarchive/") || libraryArchive)
                        && name.endsWith(".brarchive")) {
                    archives.put(name, bytes);
                } else {
                    files.put(name, bytes);
                    expandedBytes += size;
                }
                if (files.size() + archives.size() > 8192) {
                    throw new IOException("Too many persona files");
                }
            }
        }
        for (final var archive : archives.entrySet()) {
            final String name = archive.getKey();
            final int marker = name.indexOf("__brarchive/");
            final String prefix =
                    name.substring(0, marker)
                            + name.substring(
                                    marker + "__brarchive/".length(),
                                    name.length() - ".brarchive".length())
                            + "/";
            for (final var entry : BedrockBrArchive.read(archive.getValue()).entrySet()) {
                final String path = prefix + entry.getKey();
                final byte[] existing = files.get(path);
                if (existing != null) {
                    // The official package repeats some loose files in its archives.
                    if (!Arrays.equals(existing, entry.getValue())) {
                        throw new IOException("Persona assets contain conflicting file contents");
                    }
                    continue;
                }
                if ((expandedBytes += entry.getValue().length) > 256L * 1024 * 1024
                        || files.size() >= 32768) {
                    throw new IOException("Unpacked persona assets exceed the size limit");
                }
                // Empty archive stubs leave the separately supplied loose file intact.
                files.put(path, entry.getValue());
            }
        }
        return Map.copyOf(files);
    }

    private static void validPath(final String name) throws IOException {
        if (name.contains("\\") || name.contains(":") || name.contains("\0")
                || Arrays.stream(name.split("/", -1))
                        .anyMatch(part -> part.isEmpty() || part.equals(".") || part.equals(".."))) {
            throw new IOException("Invalid native fixture path");
        }
    }

}
