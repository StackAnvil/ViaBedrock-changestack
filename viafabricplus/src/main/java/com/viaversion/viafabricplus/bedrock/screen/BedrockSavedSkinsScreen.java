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

import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockAppearanceStore;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockAppearanceStore.SavedSkin;
import com.viaversion.viafabricplus.bedrock.render.BedrockPlayerSkins;
import com.viaversion.viafabricplus.screen.base.VFPScreen;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerSkinWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerSkin;
import org.jspecify.annotations.NonNull;

/** Browses custom skins imported earlier on this account. */
public final class BedrockSavedSkinsScreen extends VFPScreen {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM);

    private final BedrockDressingRoomScreen dressingRoom;
    private final BedrockAppearanceStore store = ViaFabricPlusBedrock.impl().appearances();
    private final String accountId = BedrockAppearanceStore.accountId(ViaFabricPlusBedrock.impl().account().get());
    private List<SavedSkin> skins = List.of();
    private int selected;
    private BedrockSkinList list;
    private PlayerSkinWidget previewWidget;
    private Button use;
    private Button remove;
    private PlayerSkin previewSkin;
    private BedrockPlayerSkins.Preview preview;
    private Component error;

    public BedrockSavedSkinsScreen(final BedrockDressingRoomScreen dressingRoom) {
        super(Component.translatable("bedrock_saved_skins.viafabricplus.title"), true);
        this.dressingRoom = dressingRoom;
    }

    @Override
    protected void init() {
        super.init();
        final BedrockScreenLayout.Split split = BedrockScreenLayout.split(this.width, this.height, true, 260);
        this.list = this.addRenderableWidget(new BedrockSkinList(this.minecraft, split.contentX(), split.top(),
            split.contentWidth(), split.height(), this::selectSkin, _ -> this.wear()));
        this.use = Button.builder(Component.translatable("bedrock_dressing_room.viafabricplus.use_pack_skin"), _ -> this.wear()).build();
        this.remove = Button.builder(Component.translatable("bedrock_saved_skins.viafabricplus.remove"), _ -> this.removeSelected()).build();
        this.addFooter(this.use, this.remove);
        this.previewWidget = this.addRenderableWidget(new PlayerSkinWidget(split.previewWidth() - 8, split.height() - 8,
            this.minecraft.getEntityModels(), () -> this.previewSkin));
        this.previewWidget.setX(split.previewX() + 4);
        this.previewWidget.setY(split.top() + 4);
        this.reload();
    }

    @Override
    public void renderTitle(final GuiGraphicsExtractor graphics) {
        BedrockScreenLayout.title(graphics, this.font, this.width, this.title);
    }

    @Override
    public void extractRenderState(final @NonNull GuiGraphicsExtractor graphics) {
        final BedrockScreenLayout.Split split = BedrockScreenLayout.split(this.width, this.height, true, 260);
        if (!this.skins.isEmpty()) {
            BedrockScreenLayout.panel(graphics, split.previewX(), split.top(), split.previewWidth(), split.height());
        }
        super.extractRenderState(graphics);
        if (this.skins.isEmpty()) {
            final int width = Math.min(260, this.width - 32);
            graphics.textWithWordWrap(this.font, Component.translatable("bedrock_saved_skins.viafabricplus.empty"),
                (this.width - width) / 2, split.top() + split.height() / 2 - 10, width, BedrockScreenLayout.MUTED);
        }
        BedrockScreenLayout.status(graphics, this.font, this.width, this.height, true, this.error != null ? this.error
            : this.skins.isEmpty() ? null : Component.translatable("bedrock_dressing_room.viafabricplus.pack_skin_number",
                this.selected + 1, this.skins.size()));
    }

    @Override
    public void removed() {
        this.releasePreview();
        super.removed();
    }

    private void reload() {
        try {
            this.skins = this.store.savedSkins(this.accountId);
        } catch (final IOException e) {
            this.skins = List.of();
            this.error = Component.literal(e.getMessage());
        }
        this.selected = this.skins.isEmpty() ? 0 : Math.min(this.selected, this.skins.size() - 1);
        this.list.show(this.skins.stream().map(skin -> new BedrockSkinList.Entry(Component.literal(skin.name()),
            Component.translatable("bedrock_saved_skins.viafabricplus.saved_at",
                DATE.format(Instant.ofEpochMilli(skin.savedAt()).atZone(ZoneId.systemDefault()))))).toList(), this.selected);
        this.showSkin();
    }

    private void selectSkin(final int index) {
        if (index == this.selected || index >= this.skins.size()) {
            return;
        }
        this.selected = index;
        this.showSkin();
    }

    private void showSkin() {
        this.releasePreview();
        this.previewSkin = null;
        if (!this.skins.isEmpty()) {
            try {
                this.preview = BedrockPlayerSkins.preview(this.store.savedAppearance(this.accountId, this.skins.get(this.selected).id()).skinData(""));
                this.previewSkin = this.preview.skin();
                this.error = null;
            } catch (final IOException e) {
                this.error = Component.literal(e.getMessage());
            }
        }
        this.previewWidget.setVisible(this.previewSkin != null);
        this.list.setVisible(!this.skins.isEmpty());
        this.use.active = this.previewSkin != null && this.currentAccount();
        this.remove.active = !this.skins.isEmpty() && this.currentAccount();
    }

    private void wear() {
        if (this.skins.isEmpty() || !this.currentAccount()) {
            return;
        }
        final String id = this.skins.get(this.selected).id();
        this.minecraft.gui.setScreen(this.dressingRoom);
        this.dressingRoom.wearSavedSkin(id);
    }

    private void removeSelected() {
        if (this.skins.isEmpty() || !this.currentAccount()) {
            return;
        }
        try {
            this.store.removeSavedSkin(this.accountId, this.skins.get(this.selected).id());
        } catch (final IOException e) {
            this.error = Component.literal(e.getMessage());
        }
        this.reload();
    }

    private boolean currentAccount() {
        return this.accountId.equals(BedrockAppearanceStore.accountId(ViaFabricPlusBedrock.impl().account().get()));
    }

    private void releasePreview() {
        if (this.preview != null) {
            this.preview.close();
            this.preview = null;
        }
    }

}
