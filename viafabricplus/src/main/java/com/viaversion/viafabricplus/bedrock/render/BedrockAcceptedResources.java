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

import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.raphimc.viabedrock.api.resourcepack.NativeActorLibrary;
import net.raphimc.viabedrock.api.resourcepack.BedrockResourcePackPayloads;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

/** Actor and effect loaders share one decoded accepted archive during each resource generation. */
public final class BedrockAcceptedResources {

    private static final BedrockAcceptedArchiveCache ARCHIVES = new BedrockAcceptedArchiveCache(
            BedrockResourcePackPayloads::decode, 128L << 20, 4, 96 << 20);
    // A worker captures its generation before scheduling. Late reads can only populate that generation.
    private static volatile BedrockAcceptedResources current = new BedrockAcceptedResources();
    private volatile Snapshot snapshot;

    private BedrockAcceptedResources() {
    }

    /** Decoding accepted assets never requests authentication or a direct Bedrock connection. */
    public static List<NativeActorLibrary.Layer> layers(final ResourceManager resources) throws IOException {
        return archive(resources).map(NativeActorLibrary.Archive::layers).orElse(List.of());
    }

    static BedrockAcceptedResources current() {
        return current;
    }

    public static Optional<NativeActorLibrary.Archive> archive(final ResourceManager resources) throws IOException {
        return current.resolve(resources);
    }

    Optional<NativeActorLibrary.Archive> resolve(final ResourceManager resources) throws IOException {
        final Snapshot ready = this.snapshot;
        if (ready != null && ready.resources == resources) {
            return ready.result();
        }
        // Reload workers ask at the same time. Each decode of its own would hold another copy of every pack.
        synchronized (this) {
            return this.read(resources);
        }
    }

    private Optional<NativeActorLibrary.Archive> read(final ResourceManager resources) throws IOException {
        final Snapshot cached = this.snapshot;
        if (cached != null && cached.resources == resources) {
            return cached.result();
        }
        Snapshot result;
        try {
            final Source source = source(resources);
            result = source == null ? new Snapshot(resources, null, null, null) : decode(resources, source, cached);
        } catch (IOException | RuntimeException invalid) {
            result = new Snapshot(resources, null, null, new IOException("Could not read accepted native resources", invalid));
        }
        this.snapshot = result;
        return result.result();
    }

    /** Reuses the archive decoded for the same source pack instance, which belongs to one resource generation. */
    public static Optional<NativeActorLibrary.Archive> archive(final Source source) throws IOException {
        final var generation = current;
        synchronized (generation) {
            final Snapshot cached = generation.snapshot;
            if (cached != null && cached.pack == source.pack()) {
                return cached.result();
            }
            final Snapshot result = decode(null, source, cached);
            generation.snapshot = result;
            return result.result();
        }
    }

    private static Snapshot decode(final ResourceManager resources, final Source source, final Snapshot cached) {
        if (cached != null && cached.pack == source.pack()) {
            return new Snapshot(resources, source.pack(), cached.archive, cached.error);
        }
        try {
            final var sources = BedrockResourcePackPayloads.prepare(source.index(), sha -> {
                final var resource = source.pack().getResource(PackType.CLIENT_RESOURCES,
                        Identifier.fromNamespaceAndPath("viabedrock", BedrockResourcePackPayloads.RESOURCE_DIRECTORY + sha + ".mcpack"));
                return resource == null ? null : resource.get();
            });
            return new Snapshot(resources, source.pack(), ARCHIVES.decode(sources), null);
        } catch (IOException | RuntimeException invalid) {
            return new Snapshot(resources, source.pack(), null, new IOException("Could not read accepted native resources", invalid));
        }
    }

    /** The highest server pack whose pack.mcmeta indexes accepted Bedrock packs, or null when none does. */
    public static Source source(final ResourceManager resources) throws IOException {
        final var packs = resources.listPacks().toList();
        for (int index = packs.size() - 1; index >= 0; index--) {
            final var pack = packs.get(index);
            final JsonObject sources = acceptedIndex(pack);
            if (sources != null) {
                return new Source(pack, sources);
            }
        }
        return null;
    }

    /** Whether this pack is a server pack converted from accepted Bedrock packs. */
    public static boolean converted(final PackResources pack) throws IOException {
        return acceptedIndex(pack) != null;
    }

    private static JsonObject acceptedIndex(final PackResources pack) throws IOException {
        if (pack.location().source() != PackSource.SERVER) {
            return null;
        }
        final var metadata = pack.getRootResource("pack.mcmeta");
        if (metadata == null) {
            return null;
        }
        try (var input = metadata.get()) {
            final byte[] bytes = input.readNBytes(BedrockResourcePackPayloads.MAX_METADATA_BYTES + 1);
            if (bytes.length > BedrockResourcePackPayloads.MAX_METADATA_BYTES) {
                throw new IOException("Native pack metadata exceeds limits");
            }
            final var root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            return root.has(BedrockResourcePackPayloads.METADATA_SECTION) ? root.getAsJsonObject(BedrockResourcePackPayloads.METADATA_SECTION) : null;
        }
    }

    public static void clear() {
        current = new BedrockAcceptedResources();
    }

    /** A server pack and the accepted-source index from its pack.mcmeta. */
    public record Source(PackResources pack, JsonObject index) {
    }

    private record Snapshot(ResourceManager resources, PackResources pack, NativeActorLibrary.Archive archive, IOException error) {
        Optional<NativeActorLibrary.Archive> result() throws IOException {
            if (this.error != null) {
                throw this.error;
            }
            return Optional.ofNullable(this.archive);
        }
    }

}
