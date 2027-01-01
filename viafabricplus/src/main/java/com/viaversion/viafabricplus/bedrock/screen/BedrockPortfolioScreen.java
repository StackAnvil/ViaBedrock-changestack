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

import com.viaversion.viafabricplus.bedrock.appearance.BedrockItemMetadata;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiHudPolicy;
import com.viaversion.viafabricplus.injection.access.core.IConnection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.jspecify.annotations.NonNull;

/** Retail worlds can give players an empty portfolio even without the Education photo service. */
public final class BedrockPortfolioScreen extends Screen implements NativeUiHudPolicy {

    private final ClientPacketListener owner;
    private final ResourcePackStorage packs;
    private boolean picking;

    private BedrockPortfolioScreen(final ClientPacketListener owner, final ResourcePackStorage packs) {
        super(Component.literal(packs.getTexts().translate("item.portfolio.name")));
        this.owner = owner;
        this.packs = packs;
    }

    public static boolean open(final ItemStack stack) {
        if (!BedrockInputPermissions.isBedrockConnection() || stack.isEmpty()
                || !"minecraft:portfolio".equals(BedrockItemMetadata.get(stack.get(DataComponents.CUSTOM_DATA)).identifier())) {
            return false;
        }
        final Minecraft game = Minecraft.getInstance();
        final ClientPacketListener listener = game.getConnection();
        if (game.gui.screen() != null || listener == null || !(listener.getConnection() instanceof IConnection connection)) {
            return false;
        }
        final var user = connection.viaFabricPlus$getUserConnection();
        final var packs = user == null ? null : user.get(ResourcePackStorage.class);
        if (packs == null) {
            return false;
        }
        game.gui.setScreen(new BedrockPortfolioScreen(listener, packs));
        return true;
    }

    @Override
    public boolean renderHud() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        if (this.minecraft.getConnection() != this.owner || !this.owner.getConnection().isConnected()) {
            this.minecraft.gui.setScreen(null);
        }
    }

    private int bookWidth() {
        return Math.min(this.width - 12, this.picking ? 225 : 320);
    }

    private int bookHeight() {
        return Math.min(this.height - (this.picking ? 8 : 40), this.picking ? 231 : 207);
    }

    @Override
    protected void init() {
        final int top = (this.height - this.bookHeight()) / 2;
        final int right = (this.width + this.bookWidth()) / 2;
        this.addRenderableWidget(Button.builder(Component.literal("×"), _ -> this.onClose())
                .bounds(right - 23, top + 5, 18, 18).build());
        if (!this.picking) {
            final int width = Math.min(110, this.bookWidth() / 2 - 8);
            this.addRenderableWidget(Button.builder(Component.literal(this.packs.getTexts().translate("portfolioScreen.addPhoto")), _ -> {
                this.picking = true;
                this.rebuildWidgets();
            }).bounds(this.width / 2 - this.bookWidth() / 4 - width / 2, this.height - top, width, 20).build());
        }
    }

    @Override
    public void onClose() {
        if (this.picking) {
            this.picking = false;
            this.rebuildWidgets();
        } else {
            super.onClose();
        }
    }

    @Override
    public void extractBackground(final @NonNull GuiGraphicsExtractor graphics) {
        final int width = this.bookWidth();
        final int height = this.bookHeight();
        final int left = (this.width - width) / 2;
        final int top = (this.height - height) / 2;
        final int middle = this.width / 2;
        graphics.fill(left, top, left + width, top + height, 0xFF58351D);
        graphics.fill(left + 4, top + 4, left + width - 4, top + height - 6, 0xFFF4EEDD);
        if (this.picking) {
            graphics.centeredText(this.font, this.packs.getTexts().translate("book.headerInventory"), middle, top + 14, 0xFF61442F);
        } else {
            graphics.fill(middle - 2, top + 4, middle + 2, top + height - 6, 0xFFD8CCB4);
        }
        final String key = this.picking ? "portfolioScreen.noInventory" : "portfolioScreen.nopics0";
        final int page = this.picking ? width : width / 2;
        final var lines = this.font.split(Component.literal(this.packs.getTexts().translate(key)), page - 32);
        final int center = this.picking ? middle : middle - width / 4;
        int y = (this.height - lines.size() * this.font.lineHeight) / 2;
        for (final var line : lines) {
            graphics.text(this.font, line, center - this.font.width(line) / 2, y, 0xFF61442F, false);
            y += this.font.lineHeight;
        }
    }

}
