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

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/** Keeps server name components styled while laying out explicit line breaks. */
public final class BedrockNameTags {

    // Native 1.26.51.1 name records use ten pixels even when the Java font advances nine.
    private static final int LINE_ADVANCE = 10;
    private static boolean capturing;
    private static boolean suppressing;
    private static final List<Part> CAPTURED = new ArrayList<>();

    private BedrockNameTags() {
    }

    public static int foregroundColor(final boolean nativeContext, final boolean seeThrough,
                                      final Font.DisplayMode mode, final int color) {
        if (!nativeContext) {
            return color;
        }
        if (!seeThrough && mode == Font.DisplayMode.NORMAL) {
            return color & 0x00FFFFFF | 0x20000000;
        }
        return mode == Font.DisplayMode.SEE_THROUGH ? color | 0xFF000000 : color;
    }

    public static float pixelScale(final float recordScale) {
        // Keep the two original native float multiplications in order.
        return recordScale * 1.6F * 0.016666668F;
    }

    public static float centerX(final float javaCenter) {
        // Java centers at -width / 2F; native truncates the integer half-width first.
        final int halfWidth = (int) -javaCenter;
        return -(float) halfWidth;
    }

    public static double rowLift(final int rows) {
        return Math.max(0, rows - 1) * 0.125;
    }

    public static List<Line> layout(final Component name, final int baseline) {
        if (name.getString().isEmpty()) {
            return List.of();
        }
        if (!name.getString().contains("\n")) {
            return List.of(new Line(name, baseline));
        }
        final List<MutableComponent> rows = new ArrayList<>();
        rows.add(Component.empty());
        name.visitUnbounded((style, text) -> {
            int start = 0;
            for (int end = 0; end < text.length(); end++) {
                if (text.charAt(end) != '\n') {
                    continue;
                }
                append(rows.getLast(), text.substring(start, end), style);
                rows.add(Component.empty());
                start = end + 1;
            }
            append(rows.getLast(), text.substring(start), style);
            return Optional.empty();
        }, Style.EMPTY);
        rows.removeIf(row -> row.getString().isEmpty());
        final List<Line> lines = new ArrayList<>(rows.size());
        for (int index = 0; index < rows.size(); index++) {
            lines.add(new Line(rows.get(index), baseline + index * LINE_ADVANCE));
        }
        return List.copyOf(lines);
    }

    private static void append(final MutableComponent line, final String text, final Style style) {
        if (!text.isEmpty()) {
            line.append(Component.literal(text).setStyle(style));
        }
    }

    /**
     * Native draws one background behind every line of a multi-line name, as wide as the widest line, with
     * the rows abutting. Java sizes each line's box from x - 1 to x + width and y - 1 to y + 9.
     */
    public static Box sharedBackground(final List<Part> parts) {
        float x0 = Float.MAX_VALUE;
        float y0 = Float.MAX_VALUE;
        float x1 = -Float.MAX_VALUE;
        float y1 = -Float.MAX_VALUE;
        for (final Part part : parts) {
            x0 = Math.min(x0, part.x() - 1);
            x1 = Math.max(x1, part.x() + part.width());
            y0 = Math.min(y0, part.y() - 1);
            y1 = Math.max(y1, part.y() + 9);
        }
        return new Box(x0, y0, x1, y1);
    }

    /** Render-thread state for the two submission passes of one multi-line name. */
    public static boolean capturing() {
        return capturing;
    }

    public static boolean suppressing() {
        return suppressing;
    }

    public static void capture(final Part part) {
        CAPTURED.add(part);
    }

    public static List<Part> beginCapture() {
        CAPTURED.clear();
        capturing = true;
        return CAPTURED;
    }

    public static void endCapture() {
        capturing = false;
    }

    public static void suppress(final boolean value) {
        suppressing = value;
    }

    public record Line(Component text, int baseline) {
    }

    /** One line's background-bearing name tag pass: its transformed pose, left edge, baseline and text width. */
    public record Part(Matrix4f pose, float x, float y, int width, int color, Font.DisplayMode mode, int light) {
    }

    /** The background rectangle a pass shares across lines: Java's per-line box, widened to the widest line. */
    public record Box(float x0, float y0, float x1, float y1) {
    }

}
