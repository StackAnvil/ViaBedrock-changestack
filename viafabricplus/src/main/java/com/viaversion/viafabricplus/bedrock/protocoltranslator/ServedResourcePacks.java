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

import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.resourcepack.http.ConvertedResourcePackCache;
import net.raphimc.viabedrock.api.resourcepack.http.ResourcePackHttpServer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jspecify.annotations.Nullable;

/**
 * Hands the client the packs that ViaBedrock serves in this process through Java's pack download cache.
 * The client then finds a file with the requested hash and makes no loopback HTTP request, which mods
 * such as ExploitPreventer block as a connection to a local address.
 */
public final class ServedResourcePacks {

    private static final Logger LOGGER = LogManager.getLogger("ViaFabricPlus Bedrock");

    private ServedResourcePacks() {
    }

    /** Writes the pack served at {@code url} to the file that HttpUtil.downloadFile checks before it connects. */
    public static void cache(final Path targetDir, final URL url, final @Nullable String requestedHash) {
        final ResourcePackHttpServer server = ViaBedrock.getResourcePackServer();
        if (requestedHash == null || server == null) {
            return;
        }
        final ConvertedResourcePackCache.Pack pack = server.getServedPack(url.toString());
        if (pack == null) {
            return;
        }
        try {
            cache(targetDir, requestedHash, pack);
        } catch (final IOException e) {
            // The client still falls back to the HTTP download.
            LOGGER.warn("Could not cache the served resource pack {}", pack.id(), e);
        }
    }

    static void cache(final Path targetDir, final String requestedHash, final ConvertedResourcePackCache.Pack pack) throws IOException {
        if (!pack.sha1().equalsIgnoreCase(requestedHash)) {
            return;
        }
        // HttpUtil.cachedFilePath names the file after the requested hash and verifies its content.
        final Path target = targetDir.resolve(requestedHash);
        if (Files.isRegularFile(target) && Files.size(target) == pack.size()) {
            return;
        }
        Files.createDirectories(targetDir);
        final Path temporary = Files.createTempFile(targetDir, "viabedrock", ".tmp");
        try {
            if (pack.bytes() != null) {
                Files.write(temporary, pack.bytes());
            } else {
                Files.copy(pack.path(), temporary, StandardCopyOption.REPLACE_EXISTING);
            }
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

}
