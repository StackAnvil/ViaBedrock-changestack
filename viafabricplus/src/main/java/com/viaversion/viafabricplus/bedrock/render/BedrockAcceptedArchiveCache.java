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
package com.viaversion.viafabricplus.bedrock.render;

import net.pistonmaster.stackanvil.packs.ArchiveCache;

import net.raphimc.viabedrock.api.resourcepack.NativeActorLibrary;
import net.raphimc.viabedrock.api.resourcepack.BedrockResourcePackPayloads;
import net.raphimc.viabedrock.api.resourcepack.BaseGameVersion;

import java.io.IOException;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reuses one decoded archive across resource generations without retaining their managers, packs or streams.
 * Layer maps are immutable and every consumer reads the byte arrays without writing to them, so generations share
 * the same arrays. A defensive copy per generation kept the whole decoded archive in memory twice.
 */
final class BedrockAcceptedArchiveCache {

    private final Decoder decoder;
    private final ArchiveCache<NativeActorLibrary.Archive> cache;
    private final int maxEncodedBytes;

    BedrockAcceptedArchiveCache(final Decoder decoder, final long budget, final int maxEntries, final int maxEncodedBytes) {
        this.decoder = decoder;
        this.cache = new ArchiveCache<>(budget, maxEntries, BedrockAcceptedArchiveCache::weight);
        this.maxEncodedBytes = maxEncodedBytes;
    }

    NativeActorLibrary.Archive decode(final BedrockResourcePackPayloads.Sources sources) throws IOException {
        final BaseGameVersion version;
        try {
            version = BaseGameVersion.parse(sources.baseGameVersion());
        } catch (final IllegalArgumentException invalid) {
            throw new IOException("Invalid Bedrock source base version", invalid);
        }
        return this.load("packs:" + sources.cacheKey(), () -> new NativeActorLibrary.Archive(version,
                this.decoder.decode(sources)), sources.encodedBytes() <= this.maxEncodedBytes);
    }

    private NativeActorLibrary.Archive load(final String key, final Loader loader, final boolean cacheable) throws IOException {
        return this.cache.load(key, loader::load, cacheable);
    }

    private static long weight(final NativeActorLibrary.Archive archive) {
        long weight = 256;
        final Map<byte[], Boolean> counted = new IdentityHashMap<>();
        for (final var layer : archive.layers()) {
            weight += 128L + layer.selectedSubpack().length() * 2L;
            final var views = layer.resources() == layer.sourceResources() ? List.of(layer.resources()) : List.of(layer.resources(), layer.sourceResources());
            for (final var files : views) {
                for (final var entry : files.entrySet()) {
                    weight += 128L + entry.getKey().length() * 2L;
                    if (counted.put(entry.getValue(), Boolean.TRUE) == null) {
                        weight += entry.getValue().length;
                    }
                }
            }
        }
        return weight;
    }

    @FunctionalInterface
    private interface Loader {
        NativeActorLibrary.Archive load() throws IOException;
    }

    @FunctionalInterface
    interface Decoder {
        List<NativeActorLibrary.Layer> decode(BedrockResourcePackPayloads.Sources sources) throws IOException;
    }

}
