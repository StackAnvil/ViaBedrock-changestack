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
package com.viaversion.viafabricplus.bedrock.screen.ui;

import com.viaversion.viaversion.libs.gson.JsonParseException;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.raphimc.viabedrock.api.resourcepack.content.Content;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** A single splash choice and pulse clock shared by the controls in a scene. */
final class NativeUiSplash {

    private final long start = System.nanoTime();
    private final List<Component> lines;

    NativeUiSplash(final List<Content> layers) {
        final var choices = candidates(layers);
        this.lines = choices.isEmpty() ? List.of() : split(choices.get(ThreadLocalRandom.current().nextInt(choices.size())))
            .stream().map(NativeUiText::component).toList();
    }

    void draw(final GuiGraphicsExtractor graphics, final Font font, final float x, final float y, final int color) {
        final boolean paired = this.lines.size() == 2;
        final int width = this.lines.stream().mapToInt(font::width).max().orElse(0);
        if (width <= 0) {
            return;
        }
        final float scale = scale((System.nanoTime() - this.start) / 1E9, width, y, NativeUiViewport.current().width(), paired);
        if (scale <= 0) {
            return;
        }
        graphics.pose().pushMatrix();
        try {
            // The pivot is half a line below the control origin, independent of the control size.
            graphics.pose().translate(x, y + 4F);
            graphics.pose().rotate((float) Math.toRadians(-20));
            graphics.pose().scale(scale);
            for (int i = 0; i < this.lines.size(); i++) {
                final var line = this.lines.get(i);
                final float left = -font.width(line) * 0.5F;
                final float top = -4F + (paired ? (i == 0 ? -4.8F : 4.8F) : 0F);
                graphics.pose().translate(left, top);
                graphics.text(font, line, 0, 0, color, true);
                graphics.pose().translate(-left, -top);
            }
        } finally {
            graphics.pose().popMatrix();
        }
    }

    static float scale(final double seconds, final int width, final float y, final int screenWidth, final boolean paired) {
        final double wave = Math.sin(seconds * Math.PI * 2.3);
        final int limit = (int) Math.min(screenWidth * 0.95, y / 0.34202015F - (paired ? 20 : 8) * 0.9396926F);
        return (float) (1 + 0.04 * wave * wave * wave * wave) * Math.clamp((float) limit / width, 0F, 1F);
    }

    static List<String> split(final String text) {
        final byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        if (bytes.length <= 20) {
            return List.of(text);
        }
        final int middle = bytes.length / 2;
        int left = middle;
        int right = middle;
        while (left > 0 && bytes[left] != ' ') {
            left--;
        }
        while (right < bytes.length && bytes[right] != ' ') {
            right++;
        }
        if (left > 0 || right < bytes.length) {
            final int space = right < bytes.length && (left == 0 || right - middle <= middle - left) ? right : left;
            return List.of(new String(bytes, 0, space, StandardCharsets.UTF_8),
                new String(bytes, space + 1, bytes.length - space - 1, StandardCharsets.UTF_8));
        }
        // Keep the native byte midpoint but never break a UTF-8 sequence.
        int cut = middle;
        while ((bytes[cut] & 0xC0) == 0x80) {
            cut--;
        }
        return List.of(new String(bytes, 0, cut, StandardCharsets.UTF_8) + "-",
            new String(bytes, cut, bytes.length - cut, StandardCharsets.UTF_8));
    }

    static List<String> candidates(final List<Content> layers) {
        final List<String> lines = new ArrayList<>();
        for (final var layer : layers) {
            final byte[] bytes = layer.get("splashes.json");
            if (bytes == null || bytes.length > 262144) {
                continue;
            }
            try {
                final var root = Content.parseJson(bytes);
                if (!root.isJsonObject()) {
                    continue;
                }
                final var entries = root.getAsJsonObject().get("splashes");
                if (entries == null || !entries.isJsonArray()) {
                    continue;
                }
                final var merge = root.getAsJsonObject().get("canMerge");
                final List<String> added = new ArrayList<>();
                for (final var entry : entries.getAsJsonArray()) {
                    if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isString()) {
                        continue;
                    }
                    final String line = entry.getAsString();
                    if (!line.isBlank()) {
                        added.add(line);
                    }
                }
                if (added.isEmpty()) {
                    continue;
                }
                if (merge == null || !merge.isJsonPrimitive() || !merge.getAsJsonPrimitive().isBoolean() || !merge.getAsBoolean()) {
                    lines.clear();
                }
                lines.addAll(added);
            } catch (final JsonParseException _) {
                // A broken override must not hide a usable lower layer.
            }
        }
        return lines;
    }

}
