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

import com.viaversion.viafabricplus.bedrock.render.BedrockAcceptedResources;
import net.raphimc.viabedrock.api.resourcepack.NativeActorLibrary;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/** Shared server graphs, textures, audio and captions use accepted packs and bundled assets. */
final class BedrockServerResources {

    private static final AtomicLong GENERATION = new AtomicLong();
    private static volatile Snapshot snapshot;

    private BedrockServerResources() {
    }

    static long generation() {
        return GENERATION.get();
    }

    static void clear() {
        GENERATION.incrementAndGet();
        snapshot = null;
        BedrockAcceptedResources.clear();
    }

    static BedrockResourceLibrary library() throws IOException {
        return library(Minecraft.getInstance().getResourceManager(), BedrockBuiltinAssets.load());
    }

    static synchronized BedrockResourceLibrary library(final ResourceManager resources, final BedrockBuiltinAssets.Contents builtin) throws IOException {
        final long generation = GENERATION.get();
        final var archive = BedrockAcceptedResources.archive(resources)
                .orElseThrow(() -> new IOException("No accepted native world resource context"));
        final var layers = archive.layers();
        final var cached = snapshot;
        if (cached != null && cached.generation == generation && cached.archive == archive && cached.builtin == builtin) {
            return cached.library;
        }
        final List<Map<String, byte[]>> packs;
        if (cached != null && cached.generation == generation && cached.archive == archive) {
            packs = cached.packs;
        } else {
            packs = NativeActorLibrary.effects(layers);
        }
        final var vanilla = builtin == null ? BedrockResourceLibrary.empty(archive.version()) : builtin.library().forVersion(archive.version());
        final var library = BedrockResourceLibrary.withServerPacks(vanilla, packs);
        if (GENERATION.get() == generation) {
            snapshot = new Snapshot(generation, archive, builtin, packs, library);
        }
        return library;
    }

    private record Snapshot(long generation, NativeActorLibrary.Archive archive, BedrockBuiltinAssets.Contents builtin,
                            List<Map<String, byte[]>> packs, BedrockResourceLibrary library) {
    }

}
