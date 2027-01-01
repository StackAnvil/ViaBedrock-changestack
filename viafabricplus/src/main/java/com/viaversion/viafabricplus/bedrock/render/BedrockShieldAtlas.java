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

import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/** One pack-owned atlas; item appearances change uniforms without allocating more textures. */
record BedrockShieldAtlas(BufferedImage image, Map<String, Uv> sprites) {

    static BedrockShieldAtlas build(final Function<String, BufferedImage> images) {
        final var sources = new LinkedHashMap<String, BufferedImage>();
        int maxWidth = 0;
        int maxHeight = 0;
        long area = 0;
        for (final String name : BedrockShieldPatterns.TEXTURES.values().stream().distinct().sorted().toList()) {
            final var image = images.apply("textures/entity/shield_patterns/" + name);
            if (image == null) {
                continue;
            }
            if (image.getWidth() < 1 || image.getHeight() < 1 || image.getWidth() > 4096 || image.getHeight() > 4096
                    || (area += (long) image.getWidth() * image.getHeight()) > 16_777_216L) {
                return null;
            }
            sources.put(name, image);
            maxWidth = Math.max(maxWidth, image.getWidth());
            maxHeight = Math.max(maxHeight, image.getHeight());
        }
        if (!sources.containsKey("base")) {
            return null;
        }
        final int columns = (int) Math.ceil(Math.sqrt(sources.size()));
        final int rows = (sources.size() + columns - 1) / columns;
        final int width = powerOfTwo(columns * (maxWidth + 2));
        final int height = powerOfTwo(rows * (maxHeight + 2));
        if (width > 4096 || height > 4096 || (long) width * height > 16_777_216L) {
            return null;
        }
        final var atlas = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        final Map<String, Uv> sprites = new LinkedHashMap<>();
        int index = 0;
        for (final var entry : sources.entrySet()) {
            final var image = entry.getValue();
            final int x = index % columns * (maxWidth + 2) + 1;
            final int y = index / columns * (maxHeight + 2) + 1;
            // Extrude one texel so linear sampling at an authored edge cannot read another pattern.
            for (int dy = -1; dy <= image.getHeight(); dy++) {
                for (int dx = -1; dx <= image.getWidth(); dx++) {
                    atlas.setRGB(x + dx, y + dy, image.getRGB(Math.clamp(dx, 0, image.getWidth() - 1), Math.clamp(dy, 0, image.getHeight() - 1)));
                }
            }
            sprites.put(entry.getKey(), new Uv((float) x / width, (float) y / height,
                    (float) image.getWidth() / width, (float) image.getHeight() / height));
            index++;
        }
        return new BedrockShieldAtlas(atlas, Map.copyOf(sprites));
    }

    private static int powerOfTwo(final int value) {
        return Integer.highestOneBit(value - 1) << 1;
    }

    record Uv(float offsetU, float offsetV, float scaleU, float scaleV) {
    }

}
