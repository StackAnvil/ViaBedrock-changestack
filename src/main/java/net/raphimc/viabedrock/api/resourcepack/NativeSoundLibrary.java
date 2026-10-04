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

/** Native audio and caption resources retain their existing independent archive formats. */
public final class NativeSoundLibrary {

    public static final String PATH = "assets/viabedrock/sound_library.zip";
    public static final String TRANSLATIONS_PATH = "assets/viabedrock/sound_translations.zip";

    public static byte[] encode(final List<Content> packs) throws IOException {
        return NativeResourceArchive.encode(packs, NativeSoundLibrary::sound, List.of("sounds.json"), List.of(".json", ".ogg", ".fsb", ".wav"));
    }

    public static byte[] encodeTranslations(final List<Content> packs) throws IOException {
        return NativeResourceArchive.encode(packs, NativeSoundLibrary::translation, List.of(), List.of(".lang"));
    }

    public static List<Map<String, byte[]>> resources(final List<Content> packs) throws IOException {
        return NativeResourceArchive.select(packs, NativeSoundLibrary::sound, List.of("sounds.json"), List.of(".json", ".ogg", ".fsb", ".wav"));
    }

    public static List<Map<String, byte[]>> translationResources(final List<Content> packs) throws IOException {
        return NativeResourceArchive.select(packs, NativeSoundLibrary::translation, List.of(), List.of(".lang"));
    }

    public static List<Map<String, byte[]>> decode(final InputStream input) throws IOException {
        return NativeResourceArchive.decode(input, NativeSoundLibrary::sound);
    }

    public static List<Map<String, byte[]>> decodeTranslations(final InputStream input) throws IOException {
        return NativeResourceArchive.decode(input, NativeSoundLibrary::translation);
    }

    private static boolean sound(final String path) {
        return path.equals("sounds.json") || path.startsWith("sounds/")
                && (path.endsWith(".json") || path.endsWith(".ogg") || path.endsWith(".fsb") || path.endsWith(".wav"));
    }

    private static boolean translation(final String path) {
        return path.startsWith("texts/") && path.endsWith(".lang");
    }

    private NativeSoundLibrary() { }

}
