/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack.ui;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;
import net.raphimc.viabedrock.api.resourcepack.content.Content;

/** Normalizes a pack layer using the same image format priority as Bedrock content lookups, retaining JPEG encoding. */
final class UiTextures {

    static final int MAX_FILES = 16384;

    private UiTextures() {
    }

    /** Applies a normalized layer with the same shared admission limit and cross-format replacement as a source layer. */
    static void merge(final Map<String, byte[]> source, final Map<String, byte[]> prepared, final Map<String, byte[]> result) {
        final Set<String> images = new LinkedHashSet<>();
        for (final var entry : source.entrySet()) {
            final String path = entry.getKey();
            if (!path.startsWith("textures/") || !JsonUiProgram.safePath(path) || entry.getValue().length > UiTextureLimits.MAX_ENCODED_BYTES) {
                continue;
            }
            if (path.endsWith(".json")) {
                final byte[] metadata = prepared.get(path);
                if (metadata != null && (result.size() < MAX_FILES || result.containsKey(path))) {
                    result.put(path, metadata);
                }
            } else if (path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".tga")) {
                images.add(path.substring(0, path.length() - 4));
            }
        }
        for (final String basename : images) {
            if (result.size() >= MAX_FILES && !result.containsKey(basename + ".png") && !result.containsKey(basename + ".jpg")) {
                continue;
            }
            final String path = prepared.containsKey(basename + ".jpg") ? basename + ".jpg" : basename + ".png";
            final byte[] image = prepared.get(path);
            if (image != null) {
                result.remove(basename + ".png");
                result.remove(basename + ".jpg");
                result.put(path, image);
            }
        }
    }

    static void load(final Map<String, byte[]> files, final Map<String, byte[]> result) {
        final Set<String> images = new LinkedHashSet<>();
        for (final var entry : files.entrySet()) {
            final String path = entry.getKey();
            if (!path.startsWith("textures/") || !JsonUiProgram.safePath(path)
                    || entry.getValue().length > UiTextureLimits.MAX_ENCODED_BYTES) {
                continue;
            }
            if (path.endsWith(".json")) {
                if (result.size() < MAX_FILES || result.containsKey(path)) {
                    result.put(path, entry.getValue());
                }
            } else if (path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".tga")) {
                images.add(path.substring(0, path.length() - 4));
            }
        }
        for (final String path : images) {
            if (result.size() >= MAX_FILES && !result.containsKey(path + ".png") && !result.containsKey(path + ".jpg")) {
                continue;
            }
            for (final String format : List.of("png", "jpg", "tga")) {
                final byte[] bytes = files.get(path + "." + format);
                if (bytes == null || bytes.length > UiTextureLimits.MAX_ENCODED_BYTES) {
                    continue;
                }
                try {
                    validateDimensions(bytes, format);
                    final Content.LazyImage image = new Content.LazyImage(bytes, format);
                    final boolean jpeg = format.equals("jpg");
                    if (jpeg && image.getImage() == null) {
                        throw new IOException("Invalid UI JPEG");
                    }
                    final byte[] encoded = jpeg ? bytes : image.getPngBytes();
                    if (encoded.length <= UiTextureLimits.MAX_ENCODED_BYTES) {
                        result.remove(path + ".png");
                        result.remove(path + ".jpg");
                        result.put(path + (jpeg ? ".jpg" : ".png"), encoded);
                    }
                } catch (final IOException | RuntimeException malformed) {
                    // An unusable image cannot prevent unrelated controls or textures from loading.
                }
                break;
            }
        }
    }

    private static void validateDimensions(final byte[] bytes, final String format) throws IOException {
        if (format.equals("tga")) {
            if (bytes.length < 18) {
                throw new IOException("Truncated UI texture");
            }
            validateDimensions(Byte.toUnsignedInt(bytes[12]) | Byte.toUnsignedInt(bytes[13]) << 8,
                    Byte.toUnsignedInt(bytes[14]) | Byte.toUnsignedInt(bytes[15]) << 8);
            return;
        }
        try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            final var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IOException("Unsupported UI texture");
            }
            final var reader = readers.next();
            try {
                reader.setInput(input, true, true);
                validateDimensions(reader.getWidth(0), reader.getHeight(0));
            } finally {
                reader.dispose();
            }
        }
    }

    private static void validateDimensions(final int width, final int height) throws IOException {
        if (!UiTextureLimits.supportsDimensions(width, height)) {
            throw new IOException("UI texture exceeds dimension limits");
        }
    }

}
