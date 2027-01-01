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
package com.viaversion.viafabricplus.bedrock.screen;

import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerSkinWidget;
import net.minecraft.client.input.MouseButtonEvent;
import org.jetbrains.annotations.Nullable;

/** The pause screen shows the in-world skin, independent of the selected Dressing Room slot. */
public final class BedrockPausePreview extends PlayerSkinWidget {

    private final Minecraft client;
    private float rotation = -30F;

    private BedrockPausePreview(final Minecraft client, final Bounds bounds) {
        super(bounds.width(), bounds.height(), client.getEntityModels(), () -> client.player.getSkin());
        this.client = client;
        this.setX(bounds.left());
        this.setY(bounds.top());
    }

    @Nullable
    public static BedrockPausePreview create(final Minecraft client, final int width, final int height) {
        if (client.player == null || !BedrockInputPermissions.isBedrockConnection()
                || !FeelFeature.NATIVE_PLAYER_SKINS.enabled()) {
            return null;
        }
        final var bounds = layout(width, height);
        return bounds == null ? null : new BedrockPausePreview(client, bounds);
    }

    public float rotation() {
        return this.rotation;
    }

    @Nullable
    static Bounds layout(final int width, final int height) {
        // Leave the central 204-unit pause menu and the top row of actions clickable.
        final int left = width / 2 + 110;
        final int available = width - left - 8;
        final int modelHeight = Math.min(160, Math.min(height - 56, available * 3 / 2));
        if (modelHeight < 96) {
            return null;
        }
        return new Bounds(left, (height - modelHeight) / 2 + 12, available, modelHeight);
    }

    @Override
    protected void onDrag(final MouseButtonEvent event, final double dx, final double dy) {
        // The desktop control turns about 135 degrees over six 28-unit horizontal drags.
        this.rotation -= (float) dx * 0.8F;
    }

    @Override
    protected void extractWidgetRenderState(final GuiGraphicsExtractor graphics) {
        final var player = this.client.player;
        if (player == null) {
            return;
        }
        super.extractWidgetRenderState(graphics);
        final var font = this.client.font;
        final var name = font.plainSubstrByWidth(player.getName().getString(), this.getWidth() - 4);
        final int width = font.width(name);
        if (width == 0) {
            return;
        }
        final int x = this.getX() + (this.getWidth() - width) / 2;
        final int y = this.getY() - 11;
        graphics.fill(x - 2, y - 2, x + width + 2, y + 9, 0xCC000000);
        graphics.text(font, name, x, y, -1, false);
    }

    record Bounds(int left, int top, int width, int height) {
    }

}
