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
package net.raphimc.viabedrock.api.resourcepack.content;

import net.pistonmaster.cubeconverter.io.PackArchive;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

public class ZipContent extends InMemoryContent {

    private static final long MAX_EXPANDED_BYTES = 1L << 30;

    private final byte[] sourceZip;
    private final Map<String, byte[]> sourceHashes = new HashMap<>();

    public ZipContent(final byte[] zipData) throws IOException {
        this(zipData, MAX_EXPANDED_BYTES);
    }

    ZipContent(final byte[] zipData, final long maxExpandedBytes) throws IOException {
        this.sourceZip = zipData.clone();
        try (var archive = new PackArchive(zipData, maxExpandedBytes)) {
            final var files = archive.materialize();
            for (final String path : files.files()) {
                this.content.put(path, files.get(path));
            }
        }
        final MessageDigest digest = digest();
        this.content.forEach((path, bytes) -> this.sourceHashes.put(path, digest.digest(bytes)));
    }

    /** Reuses the received archive only while its expanded contents are unchanged. */
    public byte[] sourceZip(final Content source) throws IOException {
        final var paths = source.files();
        if (this.sourceHashes.size() == paths.size()) {
            boolean unchanged = true;
            final MessageDigest digest = digest();
            for (final String path : paths) {
                if (!Arrays.equals(this.sourceHashes.get(path), digest.digest(source.get(path)))) {
                    unchanged = false;
                    break;
                }
            }
            if (unchanged) {
                return this.sourceZip.clone();
            }
        }
        return source.toZip();
    }

    private static MessageDigest digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (final NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

}
