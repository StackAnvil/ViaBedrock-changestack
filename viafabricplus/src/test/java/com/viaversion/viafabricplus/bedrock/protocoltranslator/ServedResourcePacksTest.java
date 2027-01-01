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
package com.viaversion.viafabricplus.bedrock.protocoltranslator;

import com.google.common.hash.HashCode;
import com.google.common.hash.Hashing;
import java.io.IOException;
import java.net.Proxy;
import java.net.ServerSocket;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;
import net.minecraft.util.HttpUtil;
import net.raphimc.viabedrock.api.resourcepack.http.ConvertedResourcePackCache;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ServedResourcePacksTest {

    private static final byte[] CONTENT = "converted pack".getBytes(StandardCharsets.UTF_8);
    private static final HashCode HASH = Hashing.sha1().hashBytes(CONTENT);

    @Test
    void javaDownloadUsesTheCachedPackWithoutConnecting(@TempDir final Path directory) throws IOException {
        final Path packFile = directory.resolve("pack.zip");
        Files.write(packFile, CONTENT);
        final Path downloads = directory.resolve("downloads");

        ServedResourcePacks.cache(downloads, HASH.toString(), pack(packFile, null));

        final Path downloaded = HttpUtil.downloadFile(downloads, closedPortUrl(), Map.of(), Hashing.sha1(), HASH,
                Integer.MAX_VALUE, Proxy.NO_PROXY, new IgnoredProgress());
        assertArrayEquals(CONTENT, Files.readAllBytes(downloaded));
    }

    @Test
    void packWithAnotherHashIsNotCached(@TempDir final Path directory) throws IOException {
        final HashCode otherHash = Hashing.sha1().hashBytes(new byte[]{1});

        ServedResourcePacks.cache(directory, otherHash.toString(), pack(null, CONTENT));

        assertFalse(Files.exists(directory.resolve(otherHash.toString())));
    }

    private static ConvertedResourcePackCache.Pack pack(final Path path, final byte[] bytes) {
        return new ConvertedResourcePackCache.Pack(path, bytes, CONTENT.length, HASH.toString(), UUID.randomUUID(), Map.of());
    }

    /** A URL that refuses connections, so the download succeeds only from the cache. */
    private static URL closedPortUrl() throws IOException {
        final int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        return URI.create("http://127.0.0.1:" + port + "/?token=" + UUID.randomUUID()).toURL();
    }

    private static final class IgnoredProgress implements HttpUtil.DownloadProgressListener {
        @Override
        public void requestStart() {
        }

        @Override
        public void downloadStart(final OptionalLong sizeBytes) {
        }

        @Override
        public void downloadedBytes(final long bytesSoFar) {
        }

        @Override
        public void requestFinished(final boolean success) {
        }
    }

}
