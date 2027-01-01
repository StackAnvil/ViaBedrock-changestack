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

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;

/** The classic frame owns nine fixed slots. A collection-bound control owns just its indexed slot. */
final class NativeUiHotbar {

    private static final String[] TEXTURES = new String[9];
    private static final NativeUiColor COOLDOWN = new NativeUiColor(1, 1, 1, 127F / 255F);

    static {
        for (int i = 0; i < TEXTURES.length; i++) {
            TEXTURES[i] = JsonUiProgram.textureId("textures/ui/hotbar_" + i + ".png");
        }
    }

    private static final int SLOT_WIDTH = 20;
    private static final int SLOT_HEIGHT = 22;

    private NativeUiHotbar() {
    }

    static int index(final NativeUiScene.Node node) {
        final var bag = node.get("property_bag");
        final var bound = bag != null && bag.isJsonObject() ? bag.getAsJsonObject().get("#collection_index") : null;
        final var value = bound != null ? bound : node.get("collection_index");
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            return -1;
        }
        final double slot = value.getAsDouble();
        return slot >= 0 && slot < TEXTURES.length && slot == (int) slot ? (int) slot : -1;
    }

    static void slot(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final float alpha, final NativeUiImages images) {
        final int slot = index(box.node());
        if (slot < 0) {
            return;
        }
        final var rect = box.bounds();
        draw(graphics, images, slot, (int) rect.x(), (int) rect.y(), (int) rect.width(), (int) rect.height(), NativeUiColor.WHITE.argb(alpha));
    }

    static NativeUiLayout.Rect strip(final NativeUiLayout.Rect bounds) {
        return new NativeUiLayout.Rect((int) bounds.x(), (int) bounds.y(), TEXTURES.length * SLOT_WIDTH, SLOT_HEIGHT);
    }

    static void slots(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final float alpha, final NativeUiImages images) {
        final var rect = box.bounds();
        final int color = NativeUiColor.WHITE.argb(alpha);
        // hud.hotbar_slots_renderer declares a zero width. The slot strip extends from its origin.
        for (int i = 0; i < TEXTURES.length; i++) {
            draw(graphics, images, i, (int) rect.x() + i * SLOT_WIDTH, (int) rect.y(), SLOT_WIDTH, SLOT_HEIGHT, color);
        }
    }

    private static void draw(final GuiGraphicsExtractor graphics, final NativeUiImages images, final int slot,
                             final int x, final int y, final int width, final int height, final int color) {
        if (width <= 0 || height <= 0) {
            return;
        }
        graphics.innerBlit(GuiPipeline.TEXTURED, images.image(TEXTURES[slot]).id(), x, x + width, y, y + height, 0, 1, 0, 1, color);
    }

    static void cooldown(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final float alpha) {
        final int slot = index(box.node());
        final var player = Minecraft.getInstance().player;
        if (player == null || slot < 0) {
            return;
        }
        final var stack = player.getInventory().getItem(slot);
        if (stack.isEmpty()) {
            return;
        }
        final float remaining = player.getCooldowns().getCooldownPercent(stack, 0F);
        overlay(graphics, box.bounds(), alpha, remaining);
    }

    static void overlay(final GuiGraphicsExtractor graphics, final NativeUiLayout.Rect bounds, final float alpha, final float remaining) {
        final int height = (int) (17 * Math.min(1F, remaining));
        if (height <= 0) {
            return;
        }
        final int x = (int) (bounds.x() + 2);
        final int bottom = (int) (bounds.y() + bounds.height() - 2);
        graphics.fill(x, bottom - height, x + 16, bottom, COOLDOWN.argb(alpha));
    }

}
