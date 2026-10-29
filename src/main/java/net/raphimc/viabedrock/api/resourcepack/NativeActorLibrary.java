/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack;

import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;

import org.apache.commons.io.output.UnsynchronizedByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/** Native actor resources in resolved pack order, including their server or built-in provenance. */
public final class NativeActorLibrary {

    public static final String PATH = "assets/viabedrock/actor_library.bin";
    private static final int MAX_PACKS = 4096;
    private static final List<String> ROOT_PATHS = List.of("manifest.json", "pack_manifest.json", "sounds.json");
    private static final List<String> EXTENSIONS = List.of(".json", ".material", ".png", ".tga", ".jpg", ".ogg", ".fsb", ".wav", ".lang");

    public static byte[] encode(final BaseGameVersion version, final Collection<ResourcePack> bottomToTop, final Predicate<ResourcePack> server) throws IOException {
        final List<ResourcePack> packs = List.copyOf(bottomToTop);
        if (packs.size() > MAX_PACKS) {
            throw new IOException("Too many native actor packs");
        }
        final var bytes = UnsynchronizedByteArrayOutputStream.builder().get();
        try (DataOutputStream fields = new DataOutputStream(bytes)) {
            fields.writeInt(2);
            fields.writeInt(ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
            fields.writeUTF(version.toString());
            fields.writeInt(packs.size());
            for (final ResourcePack pack : packs) {
                fields.writeByte(server.test(pack) ? 1 : 0);
            }
            NativeResourceArchive.write(packs.stream().map(ResourcePack::content).toList(),
                    NativeActorLibrary::resource, ROOT_PATHS, EXTENSIONS, fields);
        }
        return bytes.toByteArray();
    }

    /** Selects the same bounded resources as encoding, without compressing them for local consumers. */
    public static List<Layer> resources(final Collection<ResourcePack> bottomToTop, final Predicate<ResourcePack> server) throws IOException {
        final List<ResourcePack> packs = List.copyOf(bottomToTop);
        final List<Map<String, byte[]>> selected = NativeResourceArchive.select(packs.stream().map(ResourcePack::content).toList(),
                NativeActorLibrary::resource, ROOT_PATHS, EXTENSIONS);
        final List<Layer> layers = new ArrayList<>(packs.size());
        for (int index = 0; index < packs.size(); index++) {
            layers.add(new Layer(server.test(packs.get(index)), selected.get(index)));
        }
        return List.copyOf(layers);
    }

    /** Shares effect dependencies while preserving empty layers and excluding actor-only definitions. */
    public static List<Map<String, byte[]>> effects(final List<Layer> layers) throws IOException {
        final List<Content> packs = new ArrayList<>(layers.size());
        for (final Layer layer : layers) {
            final InMemoryContent content = new InMemoryContent();
            layer.resources().forEach(content::put);
            packs.add(content);
        }
        return NativeResourceArchive.select(packs, NativeActorLibrary::effectResource, List.of("sounds.json"),
                List.of(".json", ".png", ".tga", ".ogg", ".fsb", ".wav", ".lang"));
    }

    private static boolean effectResource(final String path) {
        return path.equals("sounds.json")
                || path.startsWith("sounds/") && (path.endsWith(".json") || path.endsWith(".ogg") || path.endsWith(".fsb") || path.endsWith(".wav"))
                || path.startsWith("texts/") && path.endsWith(".lang")
                || path.endsWith(".json") && (path.startsWith("particles/") || path.startsWith("render_controllers/"))
                || path.endsWith(".png") || path.endsWith(".tga");
    }

    public static Archive decode(final InputStream input) throws IOException {
        final DataInputStream fields = new DataInputStream(input);
        if (fields.readInt() != 2 || fields.readInt() != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) {
            throw new IOException("Unsupported native actor library");
        }
        final BaseGameVersion version;
        try {
            version = BaseGameVersion.parse(fields.readUTF());
        } catch (final IllegalArgumentException invalid) {
            throw new IOException("Invalid native resource base game version", invalid);
        }
        final int count = fields.readInt();
        if (count < 0 || count > MAX_PACKS) {
            throw new IOException("Invalid native actor pack count");
        }
        final List<Boolean> servers = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            final int role = fields.readUnsignedByte();
            if (role > 1) {
                throw new IOException("Invalid native actor pack provenance");
            }
            servers.add(role == 1);
        }
        final List<Map<String, byte[]>> packs = NativeResourceArchive.decode(fields, NativeActorLibrary::resource);
        if (packs.size() != count) {
            throw new IOException("Mismatched native actor pack indexes");
        }
        final List<Layer> layers = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            layers.add(new Layer(servers.get(index), packs.get(index)));
        }
        return new Archive(version, layers);
    }

    private static boolean resource(final String path) {
        if (path.equals("manifest.json") || path.equals("pack_manifest.json") || path.equals("sounds.json")) {
            return true;
        }
        if (path.endsWith(".png") || path.endsWith(".tga") || path.endsWith(".jpg")) {
            return true;
        }
        if (path.startsWith("sounds/") && (path.endsWith(".ogg") || path.endsWith(".fsb") || path.endsWith(".wav"))) {
            return true;
        }
        if (path.startsWith("texts/") && path.endsWith(".lang") || path.startsWith("materials/") && path.endsWith(".material")) {
            return true;
        }
        return path.endsWith(".json") && List.of("entity/", "attachables/", "models/", "animations/", "animation_controllers/",
                "render_controllers/", "particles/", "sounds/", "textures/", "items/").stream().anyMatch(path::startsWith);
    }

    private NativeActorLibrary() {
    }

    public record Archive(BaseGameVersion version, List<Layer> layers) {
        public Archive {
            Objects.requireNonNull(version);
            layers = List.copyOf(layers);
        }
    }

    public record Layer(boolean server, Map<String, byte[]> resources) {
        public Layer {
            resources = Map.copyOf(resources);
        }
    }

}
