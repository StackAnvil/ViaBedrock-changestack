/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.api.resourcepack.content;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.CheckedInputStream;
import java.util.zip.ZipException;
import org.apache.commons.compress.archivers.zip.ZipFile;
import org.apache.commons.compress.utils.SeekableInMemoryByteChannel;

public class ZipContent extends InMemoryContent {

    private final byte[] sourceZip;
    private final Map<String, byte[]> sourceHashes = new HashMap<>();

    public ZipContent(final byte[] zipData) throws IOException {
        this.sourceZip = zipData.clone();
        try (var channel = new SeekableInMemoryByteChannel(this.sourceZip);
             var archive = ZipFile.builder().setSeekableByteChannel(channel).get()) {
            final var entries = archive.getEntriesInPhysicalOrder();
            while (entries.hasMoreElements()) {
                final var zipEntry = entries.nextElement();
                if (!zipEntry.isDirectory()) {
                    final String path = zipEntry.getName().replace('\\', '/').replaceAll("/{2,}", "/");
                    try (var input = new CheckedInputStream(archive.getInputStream(zipEntry), new CRC32())) {
                        final byte[] data = input.readAllBytes();
                        if (data.length != zipEntry.getSize() || input.getChecksum().getValue() != zipEntry.getCrc()) {
                            throw new ZipException("ZIP entry size or checksum does not match its central directory");
                        }
                        this.content.put(path, data);
                    }
                }
            }
        }
        final MessageDigest digest = digest();
        this.content.forEach((path, bytes) -> this.sourceHashes.put(path, digest.digest(bytes)));
    }

    /** Reuses the received archive only while its expanded contents are unchanged. */
    public byte[] sourceZip() throws IOException {
        if (this.sourceHashes.size() == this.content.size()) {
            boolean unchanged = true;
            final MessageDigest digest = digest();
            for (final var entry : this.content.entrySet()) {
                if (!Arrays.equals(this.sourceHashes.get(entry.getKey()), digest.digest(entry.getValue()))) {
                    unchanged = false;
                    break;
                }
            }
            if (unchanged) {
                return this.sourceZip.clone();
            }
        }
        return this.toZip();
    }

    private static MessageDigest digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (final NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

}
