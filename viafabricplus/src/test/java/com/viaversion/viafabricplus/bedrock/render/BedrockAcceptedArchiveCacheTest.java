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

import net.raphimc.viabedrock.api.resourcepack.BaseGameVersion;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import net.raphimc.viabedrock.api.resourcepack.BedrockResourcePackPayloads;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class BedrockAcceptedArchiveCacheTest {

    @Test
    void reloadsShareOneDecodedArchiveInsteadOfCopyingItPerGeneration() throws Exception {
        final var decodes = new AtomicInteger();
        final var cache = new BedrockAcceptedArchiveCache(input -> {
            decodes.incrementAndGet();
            return BedrockResourcePackPayloads.decode(input);
        }, 4096, 2, 4096);
        final byte[] encoded = {1, 2, 3};
        final var first = cache.decode(source(encoded));
        final var second = cache.decode(source(encoded));
        assertEquals(1, decodes.get());
        assertSame(first, second);
        assertArrayEquals(encoded, second.layers().getFirst().resources().get("textures/probe.png"));
        assertArrayEquals(encoded, second.layers().getFirst().sourceResources().get("future/probe.custom"));
        assertThrows(UnsupportedOperationException.class, () -> second.layers().getFirst().resources().put("textures/other.png", encoded));
        assertArrayEquals(new byte[]{4}, cache.decode(source(new byte[]{4})).layers().getFirst().resources().get("textures/probe.png"));
        assertEquals(2, decodes.get());
    }

    @Test
    void entryAndByteBudgetsDoNotRetainUnboundedArchives() throws Exception {
        final var decodes = new AtomicInteger();
        final BedrockAcceptedArchiveCache.Decoder decoder = input -> {
            decodes.incrementAndGet();
            return BedrockResourcePackPayloads.decode(input);
        };
        final var oneEntry = new BedrockAcceptedArchiveCache(decoder, 4096, 1, 4096);
        for (final int marker : List.of(1, 2, 1)) {
            oneEntry.decode(source(new byte[]{(byte) marker}));
        }
        assertEquals(3, decodes.get());
        final var noSpace = new BedrockAcceptedArchiveCache(decoder, 1, 2, 4096);
        noSpace.decode(source(new byte[]{3}));
        noSpace.decode(source(new byte[]{3}));
        assertEquals(5, decodes.get());
    }

    @Test
    void uncacheableLargeInputsReachTheCodecWithoutTruncationAndFailuresCanRetry() throws Exception {
        final var decodes = new AtomicInteger();
        final var cache = new BedrockAcceptedArchiveCache(input -> {
            decodes.incrementAndGet();
            final var layers = BedrockResourcePackPayloads.decode(input);
            final byte[] bytes = layers.getFirst().resources().get("textures/probe.png");
            if (bytes[0] == 0) {
                throw new IOException("Invalid archive");
            }
            return layers;
        }, 4096, 2, 2);
        final byte[] large = {1, 2, 3, 4, 5};
        assertArrayEquals(large, cache.decode(source(large)).layers().getFirst().resources().get("textures/probe.png"));
        cache.decode(source(large));
        assertEquals(2, decodes.get());
        assertThrows(IOException.class, () -> cache.decode(source(new byte[]{0})));
        assertThrows(IOException.class, () -> cache.decode(source(new byte[]{0})));
        assertEquals(4, decodes.get());
    }

    private static BedrockResourcePackPayloads.Sources source(final byte[] bytes) throws IOException {
        final var content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"name\":\"cache\",\"uuid\":\"00000000-0000-0000-0000-000000000001\",\"version\":[1,0,0]}}");
        content.put("textures/probe.png", bytes);
        content.put("future/probe.custom", bytes.clone());
        final var exported = BedrockResourcePackPayloads.export(BaseGameVersion.CURRENT.toString(), List.of(new ResourcePack(content)), _ -> true);
        return BedrockResourcePackPayloads.prepare(exported.getJson("pack.mcmeta").getAsJsonObject(BedrockResourcePackPayloads.METADATA_SECTION),
                sha -> new ByteArrayInputStream(exported.get(BedrockResourcePackPayloads.PAYLOAD_DIRECTORY + sha + ".mcpack")));
    }

}
