/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack;

import net.raphimc.viabedrock.api.resourcepack.content.Content;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;

/** Particle graphs, controllers and textures in bottom-to-top server pack order. */
public final class NativeParticleLibrary {

    public static final String PATH = "assets/viabedrock/particle_library.zip";

    public static byte[] encode(final List<Content> packs) throws IOException {
        // Texture-only overlays can override built-in effects unavailable to the converter.
        return NativeResourceArchive.encode(packs, NativeParticleLibrary::resource, List.of(), List.of(".json", ".png", ".tga"));
    }

    public static List<Map<String, byte[]>> resources(final List<Content> packs) throws IOException {
        return NativeResourceArchive.select(packs, NativeParticleLibrary::resource, List.of(), List.of(".json", ".png", ".tga"));
    }

    public static List<Map<String, byte[]>> decode(final InputStream input) throws IOException {
        return NativeResourceArchive.decode(input, NativeParticleLibrary::resource);
    }

    private static boolean resource(final String path) {
        return path.endsWith(".json") && (path.startsWith("particles/") || path.startsWith("render_controllers/"))
                || path.endsWith(".png") || path.endsWith(".tga");
    }

    private NativeParticleLibrary() { }

}
