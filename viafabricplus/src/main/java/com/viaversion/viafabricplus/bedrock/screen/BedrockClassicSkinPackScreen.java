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

import net.pistonmaster.stackanvil.marketplace.OwnedSkinPacks;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockAppearanceStore;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockCharacterProfiles;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;
import com.viaversion.viafabricplus.bedrock.render.BedrockPlayerSkins;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockClassicSkinPack;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockClassicSkinPack.Skin;
import com.viaversion.viafabricplus.screen.base.VFPScreen;
import java.awt.image.BufferedImage;
import java.io.IOException;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerSkinWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerSkin;
import org.jspecify.annotations.NonNull;

/** Previews local packs and saves owned pack selections to the active account character. */
public final class BedrockClassicSkinPackScreen extends VFPScreen {

    private final BedrockDressingRoomScreen dressingRoom;
    private final BedrockClassicSkinPack pack;
    private final OwnedSkinPacks.Item owned;
    private final BedrockAuthManager account = ViaFabricPlusBedrock.impl().account().get();
    private final String accountId = BedrockAppearanceStore.accountId(this.account);
    private BedrockSkinList skins;
    private Button use;
    private boolean saving;
    private int request;
    private int selected;
    private PlayerSkin previewSkin;
    private BufferedImage selectedImage;
    private Component error;
    private BedrockPlayerSkins.Preview preview;
    private PlayerSkinWidget previewWidget;
    private BedrockMinecoinWallet wallet;

    public BedrockClassicSkinPackScreen(final BedrockDressingRoomScreen dressingRoom, final BedrockClassicSkinPack pack,
                                       final OwnedSkinPacks.Item owned) {
        super(Component.literal(pack.name()), true);
        this.dressingRoom = dressingRoom;
        this.pack = pack;
        this.owned = owned;
    }

    @Override
    public void tick() {
        super.tick();
        this.wallet.tick();
    }

    @Override
    protected void init() {
        super.init();
        this.wallet = new BedrockMinecoinWallet(this);
        this.wallet.buttons().forEach(this::addRenderableWidget);
        final BedrockScreenLayout.Split split = BedrockScreenLayout.split(this.width, this.height, true, 260);
        this.skins = this.addRenderableWidget(new BedrockSkinList(this.minecraft, split.contentX(), split.top(),
            split.contentWidth(), split.height(), this::changeSkin, _ -> this.importSkin()));
        this.skins.show(this.pack.skins().stream().map(skin -> new BedrockSkinList.Entry(Component.literal(skin.name()),
            Component.translatable(skin.model() != null ? "bedrock_dressing_room.viafabricplus.custom_model"
                : skin.slim() ? "bedrock_dressing_room.viafabricplus.slim" : "bedrock_dressing_room.viafabricplus.wide"))).toList(),
            this.selected);
        this.use = Button.builder(Component.translatable("bedrock_dressing_room.viafabricplus.use_pack_skin"),
            _ -> this.importSkin()).build();
        this.addFooter(this.use);
        final PlayerSkinWidget preview = new PlayerSkinWidget(split.previewWidth() - 8, split.height() - 8,
            this.minecraft.getEntityModels(), () -> this.previewSkin);
        preview.setX(split.previewX() + 4);
        preview.setY(split.top() + 4);
        this.preview(preview);
        if (this.preview == null && this.error == null) {
            this.showSkin();
        }
        this.updateControls();
    }

    @Override
    public void renderTitle(final GuiGraphicsExtractor graphics) {
        BedrockScreenLayout.title(graphics, this.font, this.width, this.title);
    }

    @Override
    public void extractRenderState(final @NonNull GuiGraphicsExtractor graphics) {
        final BedrockScreenLayout.Split split = BedrockScreenLayout.split(this.width, this.height, true, 260);
        BedrockScreenLayout.panel(graphics, split.previewX(), split.top(), split.previewWidth(), split.height());
        super.extractRenderState(graphics);
        BedrockScreenLayout.status(graphics, this.font, this.width, this.height, true, this.error != null ? this.error
            : Component.translatable("bedrock_dressing_room.viafabricplus.pack_skin_number", this.selected + 1, this.pack.skins().size()));
    }

    private void preview(final PlayerSkinWidget widget) {
        this.previewWidget = this.addRenderableWidget(widget);
        this.previewWidget.setVisible(this.previewSkin != null);
    }

    @Override
    public void removed() {
        this.request++;
        this.releasePreview();
        super.removed();
    }

    private void changeSkin(final int index) {
        if (this.saving || index == this.selected) {
            return;
        }
        this.selected = index;
        this.showSkin();
        this.updateControls();
    }

    private void showSkin() {
        this.releasePreview();
        this.selectedImage = null;
        this.previewSkin = null;
        this.error = null;
        try {
            final Skin skin = this.pack.skins().get(this.selected);
            this.selectedImage = this.pack.image(skin);
            final var appearance = new BedrockAppearanceStore.Appearance(BedrockAppearanceStore.Selection.CUSTOM,
                skin.slim(), this.selectedImage, this.pack.cape(skin), "preview", "preview", skin.model(), skin.options(), null);
            this.preview = BedrockPlayerSkins.preview(appearance.skinData(""));
            this.previewSkin = this.preview.skin();
        } catch (final IOException e) {
            this.error = Component.literal(e.getMessage());
        }
        if (this.previewWidget != null) {
            this.previewWidget.setVisible(this.previewSkin != null);
        }
    }

    private void importSkin() {
        if (this.selectedImage == null || this.saving || !this.currentAccount()) {
            return;
        }
        final Skin skin = this.pack.skins().get(this.selected);
        if (this.owned != null) {
            if (this.account == null) {
                return;
            }
            this.saving = true;
            this.error = null;
            this.updateControls();
            final int request = ++this.request;
            BedrockCharacterProfiles.selectClassic(this.account, this.owned, this.pack, skin)
                .whenComplete((_, _) -> this.minecraft.execute(() -> {
                    if (request != this.request || this.minecraft.gui.screen() != this || !this.currentAccount()) {
                        return;
                    }
                    this.saving = false;
                    if (this.error != null) {
                        this.error = Component.translatable("bedrock_character_slots.viafabricplus.select_failed");
                        ViaFabricPlusBedrock.impl().logger().warn("Could not save the classic account skin", this.error);
                        this.updateControls();
                    } else {
                        this.useSkin(skin);
                    }
                }));
        } else {
            this.useSkin(skin);
        }
    }

    private void useSkin(final Skin skin) {
        this.minecraft.gui.setScreen(this.dressingRoom);
        this.dressingRoom.importSkinPackSkin(this.pack, skin);
    }

    private boolean currentAccount() {
        return this.accountId.equals(BedrockAppearanceStore.accountId(ViaFabricPlusBedrock.impl().account().get()));
    }

    private void updateControls() {
        this.skins.active = !this.saving;
        this.use.active = !this.saving && this.selectedImage != null && this.currentAccount();
        this.use.setMessage(Component.translatable(this.saving ? "bedrock_character_slots.viafabricplus.saving_piece"
            : "bedrock_dressing_room.viafabricplus.use_pack_skin"));
    }

    private void releasePreview() {
        if (this.preview != null) {
            this.preview.close();
            this.preview = null;
        }
    }

}
