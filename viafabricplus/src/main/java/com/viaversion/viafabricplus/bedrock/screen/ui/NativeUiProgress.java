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

import net.pistonmaster.stackanvil.jsonui.NativeUiColor;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;

import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/** Pack progress, storage and durability bars use the same device-pixel grid. */
public final class NativeUiProgress {

    public static final String RENDERER = "progress_bar_renderer";

    private NativeUiProgress() {
    }

    public static void validate(final NativeUiLayout.Box box, final boolean touch) {
        quads(box, 1, 1, touch);
    }

    public static void draw(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final float alpha,
                            final float scale, final boolean touch) {
        for (final var quad : quads(box, alpha, scale, touch)) {
            final var bounds = quad.bounds();
            if (bounds.width() <= 0 || bounds.height() <= 0) {
                continue;
            }
            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate(bounds.x(), bounds.y());
                graphics.pose().scale(bounds.width(), bounds.height());
                graphics.fill(0, 0, 1, 1, quad.color().argb(1));
            } finally {
                graphics.pose().popMatrix();
            }
        }
    }

    static List<Quad> quads(final NativeUiLayout.Box box, final float alpha, final float scale, final boolean touch) {
        final var node = box.node();
        final JsonObject bag = node.has("property_bag") ? node.get("property_bag").getAsJsonObject() : null;
        final boolean storage = flag(bag, "is_storage_bar");
        final boolean durability = flag(bag, "is_durability");
        if (!node.flag(!storage && (durability || touch) ? "touch_progress_bar_visible" : "progress_bar_visible", false)) {
            return List.of();
        }
        final float total = node.number("progress_bar_total_amount", 0);
        final float current = node.number("progress_bar_current_amount", 0);
        if (!Float.isFinite(scale) || scale <= 0 || total <= 0 || current < 0) {
            throw new IllegalArgumentException("Unsupported native progress input");
        }
        final float fraction = Math.min(current / total, 1);
        final boolean shadow = flag(bag, "drop_shadow");
        final float x = box.bounds().x();
        final float y = box.bounds().y();
        final float width = box.bounds().width() + (shadow ? 1 : 0);
        final float height = box.bounds().height() + (shadow ? 1 : 0);
        final float left = quantize(x, scale);
        final float top = quantize(y, scale);
        final float right = quantize(x + width, scale);
        final float bottom = quantize(y + height, scale);
        final List<Quad> result = new ArrayList<>();
        if (shadow) {
            result.add(quad(left, top, right, bottom, new NativeUiColor(0, 0, 0, alpha)));
        }
        final NativeUiColor background = durability ? new NativeUiColor(0, 0, 0, alpha) : color(node, "secondary_color", .3F, .3F, .3F, alpha);
        result.add(quad(left, top, right - (shadow ? 1 : 0), bottom - (shadow ? 1 : 0), background));
        float end = quantize(x + fraction * width, scale);
        if (shadow && right - end < 1) {
            end = right - 1;
        }
        if (flag(bag, "round_value")) {
            end = x + (float) Math.floor(width * fraction);
        }
        if (storage) {
            end = x + Math.min(width, (float) Math.floor((width - 1) * fraction + 1));
        }
        final NativeUiColor fill = durability ? new NativeUiColor(Math.min(1, 2 - 2 * fraction), Math.min(1, 2 * fraction), 0, alpha)
            : storage && fraction == 1 && node.has("full_storage_color") ? color(node, "full_storage_color", 1, .4F, .4F, alpha)
                : color(node, "primary_color", 0, 1, 0, alpha);
        result.add(quad(left, top, end, bottom - (shadow ? 1 : 0), fill));
        return List.copyOf(result);
    }

    private static boolean flag(final JsonObject bag, final String name) {
        if (bag == null) {
            return false;
        }
        final var value = bag.get(name);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean() && value.getAsBoolean();
    }

    private static float quantize(final float value, final float scale) {
        return (int) (value * scale) / scale;
    }

    private static Quad quad(final float x, final float y, final float right, final float bottom, final NativeUiColor color) {
        return new Quad(new NativeUiLayout.Rect(x, y, right - x, bottom - y), color);
    }

    private static NativeUiColor color(final NativeUiScene.Node node, final String name, final float red, final float green,
            final float blue, final float alpha) {
        return new NativeUiColor(NativeUiLayout.vector(node, name, 0, red), NativeUiLayout.vector(node, name, 1, green),
            NativeUiLayout.vector(node, name, 2, blue), alpha);
    }

    record Quad(NativeUiLayout.Rect bounds, NativeUiColor color) {
    }

}
