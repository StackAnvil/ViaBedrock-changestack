/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack.ui;

import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/**
 * Shares converted UI images with byte-identical images elsewhere in the same Java pack.
 * UI controls keep their path-derived identifiers, because bindings select paths at runtime.
 * Clients resolve a removed identifier through the alias table in the same pack.
 */
public final class UiTextureAliases {

    /** Resource path in the {@code viabedrock} namespace. */
    public static final String RESOURCE = "server_ui_textures.json";
    private static final String ASSETS = "assets/viabedrock/";
    private static final String TEXTURES = ASSETS + "textures/";
    private static final String UI_TEXTURES = TEXTURES + "server_ui/";
    private static final int FORMAT = 1;

    private UiTextureAliases() {
    }

    /**
     * Returns the pack without UI images whose exact bytes exist at another texture path with the same format.
     * A target must have no animation or sampling sidecar, so both identifiers draw identically.
     */
    public static Content share(final Content content) {
        final Map<ContentKey, List<String>> targets = new HashMap<>();
        final List<String> ui = new ArrayList<>();
        final List<String> paths = new ArrayList<>(content.getFilesDeep(TEXTURES, ""));
        Collections.sort(paths);
        for (final String path : paths) {
            final String format = format(path);
            if (format == null || content.contains(path + ".mcmeta")) {
                continue;
            }
            if (path.startsWith(UI_TEXTURES)) {
                ui.add(path);
            } else {
                targets.computeIfAbsent(ContentKey.of(format, content.get(path)), key -> new ArrayList<>()).add(path);
            }
        }

        final Map<String, String> aliases = new TreeMap<>();
        for (final String path : ui) {
            final byte[] bytes = content.get(path);
            final List<String> candidates = targets.computeIfAbsent(ContentKey.of(format(path), bytes), key -> new ArrayList<>());
            String target = null;
            for (final String candidate : candidates) {
                // The digest only groups candidates; equal bytes decide sharing.
                if (Arrays.equals(bytes, content.get(candidate))) {
                    target = candidate;
                    break;
                }
            }
            if (target != null) {
                aliases.put(path.substring(ASSETS.length()), target.substring(ASSETS.length()));
            } else {
                // Later identical UI images share the first exported one.
                candidates.add(path);
            }
        }
        if (aliases.isEmpty()) {
            return content;
        }

        final Content shared = new InMemoryContent();
        for (final String path : content.getFilesDeep("", "")) {
            if (path.startsWith(UI_TEXTURES) && aliases.containsKey(path.substring(ASSETS.length()))) {
                continue;
            }
            if (content.isStored(path)) {
                shared.putStored(path, content.get(path));
            } else {
                shared.put(path, content.get(path));
            }
        }
        final JsonObject table = new JsonObject();
        aliases.forEach(table::addProperty);
        final JsonObject root = new JsonObject();
        root.addProperty("format", FORMAT);
        root.add("aliases", table);
        shared.putJson(ASSETS + RESOURCE, root);
        return shared;
    }

    /** Reads an alias table. Invalid or unknown entries are ignored, so the identifier stays unchanged. */
    public static Map<String, String> read(final byte[] json) {
        final JsonElement parsed = JsonParser.parseString(new String(json, StandardCharsets.UTF_8));
        if (!parsed.isJsonObject() || !parsed.getAsJsonObject().has("aliases")
                || !Objects.equals(parsed.getAsJsonObject().get("format"), new JsonPrimitive(FORMAT))
                || !parsed.getAsJsonObject().get("aliases").isJsonObject()) {
            return Map.of();
        }
        final Map<String, String> aliases = new HashMap<>();
        for (final var entry : parsed.getAsJsonObject().getAsJsonObject("aliases").entrySet()) {
            if (entry.getKey().startsWith("textures/server_ui/") && entry.getValue().isJsonPrimitive()
                    && entry.getValue().getAsString().startsWith("textures/") && JsonUiProgram.safePath(entry.getValue().getAsString())) {
                aliases.put(entry.getKey(), entry.getValue().getAsString());
            }
        }
        return Map.copyOf(aliases);
    }

    private static String format(final String path) {
        return path.endsWith(".png") ? "png" : path.endsWith(".jpg") ? "jpg" : null;
    }

    /** Hashes each image once, so unrelated images of the same size are never compared byte by byte. */
    private record ContentKey(String format, int length, String digest) {

        static ContentKey of(final String format, final byte[] bytes) {
            try {
                return new ContentKey(format, bytes.length, HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
            } catch (final NoSuchAlgorithmException impossible) {
                throw new IllegalStateException(impossible);
            }
        }

    }

}
