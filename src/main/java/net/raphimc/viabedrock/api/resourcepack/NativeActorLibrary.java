/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack;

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
import java.util.function.Predicate;

/** Native actor resources in resolved pack order, including their server or built-in provenance. */
public final class NativeActorLibrary {

    public static final String PATH = "assets/viabedrock/actor_library.bin";
    private static final int MAX_PACKS = 4096;

    public static byte[] encode(final Collection<ResourcePack> bottomToTop, final Predicate<ResourcePack> server) throws IOException {
        final List<ResourcePack> packs = List.copyOf(bottomToTop);
        if (packs.size() > MAX_PACKS) {
            throw new IOException("Too many native actor packs");
        }
        final var bytes = UnsynchronizedByteArrayOutputStream.builder().get();
        try (DataOutputStream fields = new DataOutputStream(bytes)) {
            fields.writeInt(1);
            fields.writeInt(ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
            fields.writeInt(packs.size());
            for (final ResourcePack pack : packs) {
                fields.writeByte(server.test(pack) ? 1 : 0);
            }
            NativeResourceArchive.write(packs.stream().map(ResourcePack::content).toList(),
                    NativeActorLibrary::resource, List.of("manifest.json", "pack_manifest.json", "sounds.json"),
                    List.of(".json", ".material", ".png", ".tga", ".jpg", ".ogg", ".fsb", ".wav", ".lang"), fields);
        }
        return bytes.toByteArray();
    }

    public static List<Layer> decode(final InputStream input) throws IOException {
        final DataInputStream fields = new DataInputStream(input);
        if (fields.readInt() != 1 || fields.readInt() != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) {
            throw new IOException("Unsupported native actor library");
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
        return List.copyOf(layers);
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

    public record Layer(boolean server, Map<String, byte[]> resources) {
        public Layer {
            resources = Map.copyOf(resources);
        }
    }

}
