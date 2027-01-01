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
import com.viaversion.viafabricplus.bedrock.appearance.BedrockOwnedSkinPacks;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockMarketplaceTransactions;
import net.pistonmaster.stackanvil.marketplace.OwnedSkinPacks.Item;
import com.viaversion.viafabricplus.screen.base.VFPScreen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/** Browses owned account packs and opens the shared classic skin preview. */
public final class BedrockOwnedSkinPacksScreen extends VFPScreen {

    private final BedrockDressingRoomScreen dressingRoom;
    private final BedrockAuthManager account = ViaFabricPlusBedrock.impl().account().get();
    private final String accountId = BedrockAppearanceStore.accountId(this.account);
    private List<Item> items;
    private Item selected;
    private PackList packs;
    private Button open;
    private Button refresh;
    private Component status =
            Component.translatable("bedrock_owned_skin_packs.viafabricplus.loading");
    private boolean downloading;
    private boolean loading;
    private int request;
    private String query = "";
    private final BedrockEntitlementRefresh entitlements = new BedrockEntitlementRefresh();
    private BedrockMinecoinWallet wallet;

    public BedrockOwnedSkinPacksScreen(final BedrockDressingRoomScreen dressingRoom) {
        super(Component.translatable("bedrock_owned_skin_packs.viafabricplus.title"), true);
        this.dressingRoom = dressingRoom;
    }

    @Override
    public void tick() {
        super.tick();
        this.wallet.tick();
        if (!this.loading && !this.downloading && this.entitlements.poll()) {
            // A server refresh must never enter the purchase redemption path in loadItems().
            this.loading = true;
            this.updateControls();
            this.loadCatalog(++this.request, null);
        }
    }

    @Override
    protected void init() {
        super.init();
        this.wallet = new BedrockMinecoinWallet(this);
        this.wallet.buttons().forEach(this::addRenderableWidget);
        this.addSearchBar(query -> {
            this.query = query;
            if (this.items != null) {
                this.packs.populate();
            }
        }).setValue(this.query);
        this.packs = this.addRenderableWidget(new PackList());
        this.open =
                Button.builder(
                                Component.translatable(
                                        "bedrock_owned_skin_packs.viafabricplus.open"),
                                _ -> this.openSelected())
                        .build();
        this.refresh =
                Button.builder(
                                Component.translatable(
                                        "bedrock_owned_skin_packs.viafabricplus.refresh"),
                                _ -> this.loadItems())
                        .build();
        this.refresh.active = this.account != null;
        this.addFooter(this.open, this.refresh);
        if (this.items != null) {
            this.packs.populate();
        } else if (this.account == null) {
            this.status = Component.translatable("bedrock_owned_skin_packs.viafabricplus.sign_in");
        } else {
            this.loadItems();
        }
        this.updateControls();
    }

    @Override
    public void renderTitle(final GuiGraphicsExtractor graphics) {
        BedrockScreenLayout.title(graphics, this.font, this.width, this.title);
    }

    @Override
    public void extractRenderState(
            final @NonNull GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        BedrockScreenLayout.status(graphics, this.font, this.width, this.height, true, this.status);
    }

    @Override
    public void removed() {
        this.request++;
        if (this.downloading) {
            this.status = Component.empty();
        }
        this.downloading = false;
        this.loading = false;
        super.removed();
    }

    private boolean current(final int request) {
        return request == this.request
                && this.minecraft.gui.screen() == this
                && this.accountId.equals(
                        BedrockAppearanceStore.accountId(
                                ViaFabricPlusBedrock.impl().account().get()));
    }

    private void loadItems() {
        if (this.account == null || this.loading || this.downloading) {
            return;
        }
        final int request = ++this.request;
        this.loading = true;
        this.status = Component.translatable("bedrock_marketplace.viafabricplus.synchronizing");
        this.updateControls();
        BedrockMarketplaceTransactions.redeemXbox(this.account).whenComplete((result, error) ->
                this.minecraft.schedule(() -> {
                    if (!this.current(request)) {
                        return;
                    }
                    final Component purchaseStatus;
                    if (error != null) {
                        purchaseStatus = Component.translatable("bedrock_marketplace.viafabricplus.sync_failed");
                        ViaFabricPlusBedrock.impl().logger().warn("Could not synchronize Microsoft Store purchases", error);
                    } else {
                        purchaseStatus = result.failed() == 0 ? null
                            : Component.translatable("bedrock_marketplace.viafabricplus.sync_partial", result.failed());
                    }
                    this.wallet.refresh();
                    this.loadCatalog(request, purchaseStatus);
                }));
    }

    private void loadCatalog(final int request, final @Nullable Component purchaseStatus) {
        this.status = purchaseStatus == null
            ? Component.translatable("bedrock_owned_skin_packs.viafabricplus.loading") : purchaseStatus;
        BedrockOwnedSkinPacks.list(this.account)
                .whenComplete(
                        (_, error) ->
                                this.minecraft.schedule(
                                        () -> {
                                            if (!this.current(request)) {
                                                return;
                                            }
                                            this.loading = false;
                                            if (error != null) {
                                                this.status =
                                                        Component.translatable(
                                                                "bedrock_owned_skin_packs.viafabricplus.load_failed");
                                                ViaFabricPlusBedrock.impl()
                                                        .logger()
                                                        .warn(
                                                                "Could not load account skin packs",
                                                                error);
                                            } else {
                                                this.items = this.items;
                                                this.selected =
                                                        this.items.stream()
                                                                .filter(
                                                                        item ->
                                                                                item.equals(
                                                                                        this
                                                                                                .selected))
                                                                .findFirst()
                                                                .orElse(null);
                                                this.packs.populate();
                                                this.status = purchaseStatus != null ? purchaseStatus
                                                        : this.items.isEmpty()
                                                                ? Component.translatable(
                                                                        "bedrock_owned_skin_packs.viafabricplus.empty")
                                                                : Component.empty();
                                            }
                                            this.updateControls();
                                        }));
        this.updateControls();
    }

    private void openSelected() {
        if (this.account == null || this.selected == null || this.downloading || this.loading) {
            return;
        }
        final int request = ++this.request;
        final Item selected = this.selected;
        this.downloading = true;
        this.status = Component.translatable("bedrock_dressing_room.viafabricplus.loading_pack");
        this.updateControls();
        BedrockOwnedSkinPacks.load(this.account, selected)
                .whenComplete(
                        (pack, error) ->
                                this.minecraft.schedule(
                                        () -> {
                                            if (!this.current(request)) {
                                                return;
                                            }
                                            this.downloading = false;
                                            if (!selected.equals(this.selected)) {
                                                this.status = Component.empty();
                                            } else if (error != null) {
                                                this.status =
                                                        Component.translatable(
                                                                "bedrock_owned_skin_packs.viafabricplus.download_failed");
                                                ViaFabricPlusBedrock.impl()
                                                        .logger()
                                                        .warn(
                                                                "Could not download the selected"
                                                                        + " skin pack",
                                                                error);
                                            } else {
                                                this.status = Component.empty();
                                                new BedrockClassicSkinPackScreen(
                                                                this.dressingRoom, pack, selected)
                                                        .open(this);
                                            }
                                            this.updateControls();
                                        }));
    }

    private boolean matches(final Item item) {
        return this.query.isEmpty()
                || item.name().toLowerCase(Locale.ROOT).contains(this.query)
                || item.creator().toLowerCase(Locale.ROOT).contains(this.query);
    }

    private void updateControls() {
        if (this.open != null) {
            this.open.active = this.selected != null && !this.downloading && !this.loading && this.account != null;
        }
        if (this.refresh != null) {
            this.refresh.active = this.account != null && !this.downloading && !this.loading;
        }
    }

    private final class PackList extends ObjectSelectionList<PackEntry> {
        private PackList() {
            super(
                    BedrockOwnedSkinPacksScreen.this.minecraft,
                    Math.min(360, BedrockOwnedSkinPacksScreen.this.width - 24),
                    Math.max(36, BedrockScreenLayout.contentBottom(BedrockOwnedSkinPacksScreen.this.height, true)
                            - CONTENT_TOP),
                    CONTENT_TOP,
                    30);
            this.setX((BedrockOwnedSkinPacksScreen.this.width - this.getWidth()) / 2);
        }

        @Override
        public int getRowWidth() {
            return this.getWidth() - 12;
        }

        private void populate() {
            final Item selected = BedrockOwnedSkinPacksScreen.this.selected;
            this.clearEntries();
            for (final Item item : BedrockOwnedSkinPacksScreen.this.items) {
                if (!BedrockOwnedSkinPacksScreen.this.matches(item)) {
                    continue;
                }
                final var entry = new PackEntry(item);
                this.addEntry(entry);
                if (item.equals(selected)) {
                    this.setSelected(entry);
                }
            }
        }

        @Override
        public void setSelected(final @Nullable PackEntry entry) {
            super.setSelected(entry);
            BedrockOwnedSkinPacksScreen.this.selected = entry == null ? null : entry.item;
            BedrockOwnedSkinPacksScreen.this.updateControls();
        }
    }

    private final class PackEntry extends ObjectSelectionList.Entry<PackEntry> {
        private final Item item;

        private PackEntry(final Item item) {
            this.item = item;
        }

        @Override
        public void extractContent(
                final GuiGraphicsExtractor graphics, final boolean hovered) {
            final int left = BedrockOwnedSkinPacksScreen.this.packs.getRowLeft() + 4;
            final int width = BedrockOwnedSkinPacksScreen.this.packs.getRowWidth() - 8;
            graphics.text(
                    BedrockOwnedSkinPacksScreen.this.font,
                    BedrockOwnedSkinPacksScreen.this.font.plainSubstrByWidth(
                            this.item.name(), width),
                    left,
                    this.getY() + 4,
                    -1);
            graphics.text(
                    BedrockOwnedSkinPacksScreen.this.font,
                    BedrockOwnedSkinPacksScreen.this.font.plainSubstrByWidth(
                            this.item.creator(), width),
                    left,
                    this.getY() + 15,
                    BedrockScreenLayout.MUTED);
        }

        @Override
        public boolean mouseClicked(final MouseButtonEvent click, final boolean doubled) {
            BedrockOwnedSkinPacksScreen.this.packs.setSelected(this);
            if (doubled) {
                BedrockOwnedSkinPacksScreen.this.openSelected();
            }
            return true;
        }

        @Override
        public Component getNarration() {
            return Component.literal(this.item.name());
        }
    }

}
