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

import com.google.gson.JsonObject;
import net.pistonmaster.stackanvil.jsonui.NativeUiImageRegions;
import net.pistonmaster.stackanvil.jsonui.NativeUiInput;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import net.pistonmaster.stackanvil.jsonui.NativeUiPresentation;

import java.util.List;

/** Horizontal source window owned by one panorama image component. */
final class NativeUiPanorama {

    static final String RENDERER = "panorama_renderer";
    private float origin = Float.NaN;
    private float velocity;

    static NativeUiScene.Node press(final List<NativeUiPresentation.Draw> draws, final double x, final double y) {
        for (final var draw : draws.reversed()) {
            final var box = draw.box();
            if (!draw.enabled() || !NativeUiRenderer.visible(draw) || !box.visibleBounds().contains(x, y)) {
                continue;
            }
            final var panel = box.node();
            if (panel.type().equals("input_panel") && !panel.name().isEmpty()) {
                final String button = panel.string("gesture_tracking_button", "");
                if (!button.isEmpty() && NativeUiInput.parse(panel.properties()).mappings().stream().anyMatch(mapping ->
                    mapping.kind() == NativeUiInput.Kind.PRESSED && mapping.condition() != NativeUiInput.Condition.GAMEPAD
                        && mapping.source() == NativeUiInput.symbol("button.menu_select") && mapping.target() == NativeUiInput.symbol(button))
                    && move(panel, draws, 0)) {
                    return panel;
                }
            }
            if (panel.interactive()) {
                break;
            }
        }
        return null;
    }

    static boolean move(final NativeUiScene.Node panel, final List<NativeUiPresentation.Draw> draws, final float dx) {
        boolean found = false;
        for (final var draw : draws) {
            final var image = draw.box().node();
            if (!RENDERER.equals(image.string("renderer", "")) || !panel.name().equals(image.string("gesture_source", ""))
                || !draw.enabled() || !NativeUiRenderer.visible(draw) || !panel.children().contains(image)) {
                continue;
            }
            final var value = image.get("property_bag");
            if (value == null || !value.isJsonObject()) {
                continue;
            }
            found = true;
            if (dx == 0) {
                continue;
            }
            // Mouse events can arrive faster than the next render pass consumes the binding.
            final var bag = value.getAsJsonObject();
            bag.addProperty("#gesture_mouse_delta_x", consume(bag, "#gesture_mouse_delta_x") + dx);
        }
        return found;
    }

    NativeUiImageRegions.Source source(final NativeUiScene.Node node, final NativeUiLayout.Rect bounds,
                                       final int width, final int height) {
        final var value = node.get("property_bag");
        if (value == null || !value.isJsonObject() || bounds.width() < 1 || bounds.height() < 1) {
            return null;
        }
        final JsonObject bag = value.getAsJsonObject();
        if (!node.string("panorama_texture", "").equals(node.string("texture", ""))) {
            return null;
        }

        final float crop = bounds.width() * (height / bounds.height());
        final float end = width - crop;
        if (Float.isNaN(this.origin)) {
            this.origin = end * 0.5F;
        }
        final float offset = consume(bag, "#uv_offset_x");
        final float delta = consume(bag, "#gesture_mouse_delta_x");
        if (end <= 0) {
            bag.addProperty("#can_scroll_left", false);
            bag.addProperty("#can_scroll_right", false);
            return null;
        }

        final float drag = -(bounds.height() / height) * delta;
        if (offset != 0) {
            this.velocity = 0;
        } else if (this.velocity * drag < 0) {
            this.velocity = drag;
        } else {
            this.velocity += drag;
        }
        final float motion = NativeUiScene.flag(bag, "#scroll_button_release", false) ? this.velocity : drag * 15;
        this.origin = Math.clamp(this.origin + (offset + motion), 0, end);
        this.velocity *= 0.95F;
        bag.addProperty("#can_scroll_left", this.origin > 0);
        bag.addProperty("#can_scroll_right", this.origin < end);
        return new NativeUiImageRegions.Source(this.origin, 0, crop, height);
    }

    private static float consume(final JsonObject bag, final String name) {
        final var input = bag.get(name);
        if (input == null || !input.isJsonPrimitive() || !input.getAsJsonPrimitive().isNumber()) {
            return 0;
        }
        final float number = input.getAsFloat();
        if (number != 0) {
            bag.addProperty(name, 0);
        }
        return Float.isFinite(number) ? number : 0;
    }

}
