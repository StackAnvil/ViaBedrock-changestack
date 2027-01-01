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

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockAppearanceStore;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockAppearanceStore.Selection;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockCharacterProfiles;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockCharacterProfiles.AccountWardrobe;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockCharacterProfiles.Category;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockCharacterProfiles.ColorTarget;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockCharacterProfiles.Height;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockCharacterProfiles.Slot;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockCharacterProfiles.Starter;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockCharacterProfiles.WardrobeItem;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockLimbSide;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockMarketplaceTransactions;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockSkinChange;
import com.viaversion.viafabricplus.bedrock.render.BedrockPlayerSkins;
import com.viaversion.viafabricplus.bedrock.visual.BedrockImageCache;
import com.viaversion.viafabricplus.screen.base.VFPScreen;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.PlayerSkinWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;
import org.jspecify.annotations.NonNull;

/** Browses the saved Character Creator recipes and owned persona pieces for the signed-in account. */
public final class BedrockCharacterSlotsScreen extends VFPScreen {

    public static final Component TITLE = Component.translatable("screen.viafabricplus.bedrock_character_slots");

    private AccountWardrobe wardrobe;
    private List<WardrobeItem> items;
    private Category category = Category.HAIRS;
    private BedrockLimbSide limbSide = BedrockLimbSide.BOTH;
    private final Button[] limbSideButtons = new Button[BedrockLimbSide.values().length];
    private Category loadedCategory;
    private String activeAvatar;
    private BedrockPlayerSkins.Preview capePreview;
    private PlayerSkinWidget capeWidget;
    private CompletableFuture<BedrockCharacterProfiles.PreparedCharacter> loadingPreview;
    private boolean avatarFailed;
    private long avatarRequest;
    private long colorRequest;
    private ColorContext colorContext;
    private List<ColorTarget> availableColors = List.of();
    private boolean colorsLoading;
    private View view = View.SLOTS;
    private View colorOrigin = View.SLOTS;
    private ColorTarget colorTarget = ColorTarget.SKIN;
    private final List<ColorSwatch> colorSwatches = new ArrayList<>();
    private int selectedColor;
    private int selectedSlot;
    private int selectedItem;
    private int selectedEmoteSlot;
    private int itemPage;
    private boolean loading;
    private Component purchaseStatus;
    private boolean failed;
    private boolean itemsFailed;
    private boolean itemsLoading;
    private boolean saving;
    private boolean acquiring;
    private boolean acquisitionFailed;
    private boolean selectionFailed;
    private boolean editFailed;
    private boolean modelFailed;
    private boolean liveFailed;
    private int liveRequestGeneration;
    private boolean characterSelected;
    private boolean confirmDelete;
    private final Button[] slotButtons = new Button[5];
    private final Button[] presetButtons = new Button[Starter.values().length];
    private final Button[] emoteSlotButtons = new Button[4];
    private final Button[] heightButtons = new Button[Height.values().length];
    private final Button[] armSizeButtons = new Button[2];
    private CategoryList categories;
    private Button slotsTab;
    private Button wardrobeTab;
    private Button sizeTab;
    private Button previousItem;
    private Button resetLimb;
    private Button nextItem;
    private Button useSlot;
    private Button deleteSlot;
    private Button editPiece;
    private Button previewEmote;
    private Button colorButton;
    private Button colorChannelButton;
    private Button refreshButton;
    private Button presetBackButton;
    private final BedrockEntitlementRefresh entitlements = new BedrockEntitlementRefresh();
    private BedrockMinecoinWallet wallet;

    public BedrockCharacterSlotsScreen() {
        super(TITLE, true);
    }

    public BedrockCharacterSlotsScreen(final Category category) {
        this();
        this.category = category;
        this.view = View.WARDROBE;
    }

    @Override
    public void tick() {
        super.tick();
        this.wallet.tick();
        if (this.view == View.WARDROBE && this.wardrobe != null && !this.loading && !this.saving
                && !this.itemsLoading && this.entitlements.poll()) {
            this.loadedCategory = null;
            this.items = null;
            this.loadCategory();
            this.updateControls();
        }
    }

    @Override
    protected void init() {
        super.init();
        this.wallet = new BedrockMinecoinWallet(this);
        this.wallet.buttons().forEach(this::addRenderableWidget);
        final int left = this.blockLeft();
        final int width = this.blockWidth();
        final int tabsTop = this.tabsTop();
        this.slotsTab = this.tab(View.SLOTS, "bedrock_character_slots.viafabricplus.slots");
        this.wardrobeTab = this.tab(View.WARDROBE, "bedrock_character_slots.viafabricplus.wardrobe");
        this.sizeTab = this.tab(View.SIZE, "bedrock_character_slots.viafabricplus.size");
        BedrockScreenLayout.row(left, tabsTop, width, this.slotsTab, this.wardrobeTab, this.sizeTab);
        for (int index = 0; index < 5; index++) {
            final int slot = index;
            this.slotButtons[index] = this.addRenderableWidget(BedrockScreenLayout.selectable(Button.builder(
                Component.translatable("bedrock_character_slots.viafabricplus.slot", index + 1),
                _ -> {
                    this.selectedSlot = slot;
                    this.selectionFailed = false;
                    this.confirmDelete = false;
                    this.updateControls();
                }).build(), () -> this.selectedSlot == slot));
        }
        BedrockScreenLayout.row(left, tabsTop + BedrockScreenLayout.ROW, width, this.slotButtons);
        final Starter[] starters = Starter.values();
        final int starterWidth = (width - 2 * BedrockScreenLayout.GAP) / 3;
        for (int index = 0; index < starters.length; index++) {
            final Starter starter = starters[index];
            this.presetButtons[index] = this.addRenderableWidget(Button.builder(Component.literal(starter.label()),
                _ -> this.createCharacter(false, starter))
                .bounds(left + index % 3 * (starterWidth + BedrockScreenLayout.GAP), this.starterTop(index), starterWidth, 20).build());
        }
        this.categories = this.addRenderableWidget(new CategoryList());
        final int controlsTop = this.contentTop(View.WARDROBE);
        for (int index = 0; index < this.emoteSlotButtons.length; index++) {
            final int slot = index;
            this.emoteSlotButtons[index] = this.addRenderableWidget(BedrockScreenLayout.selectable(Button.builder(
                Component.literal(Integer.toString(index + 1)),
                _ -> {
                    this.selectedEmoteSlot = slot;
                    this.updateControls();
                }).bounds(this.gridLeft() + index * 24, controlsTop, 20, 20)
                .tooltip(Tooltip.create(Component.translatable("bedrock_character_slots.viafabricplus.emote_wheel", index + 1)))
                .build(), () -> this.selectedEmoteSlot == slot));
        }
        for (final BedrockLimbSide side : BedrockLimbSide.values()) {
            this.limbSideButtons[side.ordinal()] = this.addRenderableWidget(BedrockScreenLayout.selectable(Button.builder(
                Component.translatable("bedrock_character_slots.viafabricplus.limb_" + side.name().toLowerCase(Locale.ROOT)),
                _ -> {
                    this.limbSide = side;
                    this.updateControls();
                }).bounds(this.gridLeft() + side.ordinal() * 50, controlsTop, 46, 20).build(), () -> this.limbSide == side));
        }
        final int sizeTop = this.contentTop(View.SIZE);
        final Height[] heights = Height.values();
        for (int index = 0; index < heights.length; index++) {
            final Height height = heights[index];
            this.heightButtons[index] = this.addRenderableWidget(BedrockScreenLayout.selectable(
                Button.builder(Component.literal(height.label()), _ -> this.changeHeight(height)).build(),
                () -> this.currentHeight() == height));
        }
        BedrockScreenLayout.row(left, sizeTop + 14, width, this.heightButtons);
        this.armSizeButtons[0] = this.addRenderableWidget(BedrockScreenLayout.selectable(Button.builder(
            Component.translatable("bedrock_character_slots.viafabricplus.narrow"),
            _ -> this.changeArmSize("slim")).build(), () -> "slim".equals(this.currentArm())));
        this.armSizeButtons[1] = this.addRenderableWidget(BedrockScreenLayout.selectable(Button.builder(
            Component.translatable("bedrock_character_slots.viafabricplus.wide"),
            _ -> this.changeArmSize("wide")).build(), () -> "wide".equals(this.currentArm())));
        BedrockScreenLayout.row(left, sizeTop + 14 + BedrockScreenLayout.ROW + 18, width, this.armSizeButtons);
        this.previousItem = Button.builder(Component.translatable("bedrock_character_slots.viafabricplus.previous"),
            _ -> this.changePage(-1)).build();
        this.nextItem = Button.builder(Component.translatable("bedrock_character_slots.viafabricplus.next"),
            _ -> this.changePage(1)).build();
        this.useSlot = Button.builder(Component.translatable("bedrock_character_slots.viafabricplus.use_slot"),
            _ -> this.useSelectedSlot()).build();
        this.deleteSlot = Button.builder(Component.translatable("bedrock_character_slots.viafabricplus.delete"),
            _ -> this.deleteSelectedSlot()).build();
        this.editPiece = Button.builder(Component.empty(), _ -> this.changePiece()).build();
        this.resetLimb = Button.builder(Component.translatable("bedrock_character_slots.viafabricplus.default_limb"),
            _ -> this.resetLimb()).build();
        this.previewEmote = Button.builder(Component.translatable("bedrock_emote.viafabricplus.preview"),
            _ -> new BedrockEmotePreviewScreen(this.items.get(this.selectedItem)).open(this)).build();
        this.colorButton = Button.builder(Component.empty(), _ -> this.toggleColors()).build();
        this.colorChannelButton = this.addRenderableWidget(Button.builder(Component.empty(), _ -> this.nextColorChannel())
            .bounds(left + width - 120, this.contentTop(View.COLORS), 120, 20).build());
        this.refreshButton = Button.builder(Component.translatable("bedrock_character_slots.viafabricplus.refresh"),
            _ -> this.refresh()).build();
        this.presetBackButton = Button.builder(Component.translatable("bedrock_character_slots.viafabricplus.back"),
            _ -> this.changeView(View.SLOTS)).build();
        this.addFooter(this.previousItem, this.nextItem, this.useSlot, this.deleteSlot, this.editPiece, this.resetLimb,
            this.colorButton, this.refreshButton, this.presetBackButton, this.previewEmote);
        if (this.items != null && !this.items.isEmpty()) {
            this.selectedItem = Math.clamp(this.selectedItem, 0, this.items.size() - 1);
            this.itemPage = this.selectedItem / this.pageSize();
        }
        this.colorSwatches.clear();
        int swatchCount = 0;
        for (final ColorTarget target : ColorTarget.values()) {
            swatchCount = Math.max(swatchCount, target.palette().size());
        }
        for (int index = 0; index < swatchCount; index++) {
            this.colorSwatches.add(this.addRenderableWidget(new ColorSwatch(index)));
        }
        this.updateControls();
        if (this.wardrobe == null && !this.loading) {
            this.refresh();
        } else if (this.wardrobe != null && this.activeAvatar == null && this.capeWidget == null && this.loadingPreview == null) {
            final var account = ViaFabricPlusBedrock.impl().account().get();
            if (account != null) {
                this.loadAvatar(account);
            }
        }
    }

    private Button tab(final View tab, final String key) {
        return this.addRenderableWidget(BedrockScreenLayout.selectable(
            Button.builder(Component.translatable(key), _ -> this.changeView(tab)).build(), () -> this.view == tab));
    }

    @Override
    public void renderTitle(final GuiGraphicsExtractor graphics) {
        BedrockScreenLayout.title(graphics, this.font, this.width, this.title);
    }

    @Override
    public void extractRenderState(final @NonNull GuiGraphicsExtractor graphics) {
        final int left = this.blockLeft();
        final int top = this.contentTop();
        if (this.wardrobe != null && this.view == View.SLOTS) {
            BedrockScreenLayout.panel(graphics, left, top, this.previewWidth(), this.contentBottom() - top);
        } else if (this.wardrobe != null && this.view == View.WARDROBE && this.showDetails()) {
            BedrockScreenLayout.panel(graphics, this.detailLeft(), top, this.detailWidth(), this.contentBottom() - top);
        }
        super.extractRenderState(graphics);
        BedrockScreenLayout.status(graphics, this.font, this.width, this.height, true, this.statusLine());
        if (this.wardrobe == null) {
            graphics.textWithWordWrap(this.font, Component.translatable(this.loading ? "bedrock_character_slots.viafabricplus.loading"
                    : this.failed ? "bedrock_character_slots.viafabricplus.failed" : "bedrock_character_slots.viafabricplus.sign_in"),
                left, top + 4, this.blockWidth(), BedrockScreenLayout.MUTED);
            return;
        }
        switch (this.view) {
            case COLORS -> this.renderColors(graphics, left, top);
            case PRESETS -> this.renderPresets(graphics, left, top);
            case WARDROBE -> this.renderWardrobe(graphics);
            case SIZE -> this.renderSize(graphics, left, top);
            case SLOTS -> this.renderSlot(graphics, left, top);
        }
    }

    /** One line under the content for progress, failures and the selected piece when there is no detail column. */
    private Component statusLine() {
        if (this.purchaseStatus != null) {
            return this.purchaseStatus;
        }
        if (this.wardrobe == null) {
            return null;
        }
        if (this.saving) {
            return Component.translatable(this.acquiring ? "bedrock_character_slots.viafabricplus.acquiring"
                : this.view == View.SLOTS || this.view == View.PRESETS ? "bedrock_character_slots.viafabricplus.saving"
                : "bedrock_character_slots.viafabricplus.saving_piece");
        }
        if (this.editFailed) {
            return Component.translatable("bedrock_character_slots.viafabricplus.edit_failed");
        }
        if (this.acquisitionFailed) {
            return Component.translatable("bedrock_character_slots.viafabricplus.acquire_failed");
        }
        return switch (this.view) {
            case SLOTS -> this.modelFailed ? Component.translatable("bedrock_character_slots.viafabricplus.model_failed")
                : this.liveFailed ? Component.translatable("bedrock_character_slots.viafabricplus.live_failed")
                : this.selectionFailed ? Component.translatable("bedrock_character_slots.viafabricplus.select_failed") : null;
            case PRESETS -> this.selectionFailed ? Component.translatable("bedrock_character_slots.viafabricplus.select_failed")
                : Component.translatable("bedrock_character_slots.viafabricplus.choose_starter");
            case SIZE -> this.selectedSlotData().occupied() && this.currentHeight() == null
                ? Component.translatable("bedrock_character_slots.viafabricplus.unknown_height") : null;
            case COLORS -> this.selectedColor >= 0 ? Component.literal(this.palette().get(this.selectedColor))
                : Component.translatable("bedrock_character_slots.viafabricplus.choose_color");
            case WARDROBE -> this.showDetails() || this.items == null || this.items.isEmpty() ? null
                : Component.translatable("bedrock_character_slots.viafabricplus.piece_status",
                    this.items.get(this.selectedItem).name(), this.pieceStatus(this.items.get(this.selectedItem)));
        };
    }

    private void renderSlot(final GuiGraphicsExtractor graphics, final int left, final int top) {
        final Slot slot = this.selectedSlotData();
        final int previewWidth = this.previewWidth();
        final int bottom = this.contentBottom();
        if (this.wardrobe.activeSlot() == slot.number() && (this.activeAvatar != null || this.capeWidget != null)) {
            this.drawAvatar(graphics, slot, left, top, previewWidth, bottom - top);
        } else {
            graphics.textWithWordWrap(this.font, Component.translatable(!slot.occupied() ? "bedrock_character_slots.viafabricplus.empty"
                    : this.wardrobe.activeSlot() != slot.number() ? "bedrock_character_slots.viafabricplus.no_preview"
                    : this.avatarFailed ? "bedrock_character_slots.viafabricplus.preview_failed"
                    : "bedrock_character_slots.viafabricplus.preview_loading"),
                left + 6, top + (bottom - top) / 2 - 10, previewWidth - 12, BedrockScreenLayout.MUTED);
        }
        final int x = left + previewWidth + BedrockScreenLayout.MARGIN;
        final int width = this.blockWidth() - previewWidth - BedrockScreenLayout.MARGIN;
        int y = top + 4;
        graphics.text(this.font, Component.translatable("bedrock_character_slots.viafabricplus.selected", slot.number()), x, y, -1);
        graphics.text(this.font, Component.translatable(!slot.occupied() ? "bedrock_character_slots.viafabricplus.empty"
                : this.wardrobe.activeSlot() != slot.number() ? "bedrock_character_slots.viafabricplus.saved"
                : this.characterSelected ? "bedrock_character_slots.viafabricplus.world_active"
                : "bedrock_character_slots.viafabricplus.active"), x, y += 12, ACCENT_COLOR);
        if (slot.occupied()) {
            graphics.text(this.font, Component.translatable("bedrock_character_slots.viafabricplus.arms",
                this.armLabel(slot.arm())), x, y += 16, BedrockScreenLayout.MUTED);
            graphics.text(this.font, Component.translatable("bedrock_character_slots.viafabricplus.height_value",
                BedrockCharacterProfiles.height(slot).map(Height::label).orElse("?")), x, y += 12, BedrockScreenLayout.MUTED);
        }
        final Component notice = Component.translatable("bedrock_character_slots.viafabricplus.recipe_notice");
        if (y + 16 + this.font.split(notice, width).size() * 9 <= bottom) {
            graphics.textWithWordWrap(this.font, notice, x, y + 16, width, BedrockScreenLayout.MUTED);
        }
    }

    private void renderPresets(final GuiGraphicsExtractor graphics, final int left, final int top) {
        final int width = (this.blockWidth() - 2 * BedrockScreenLayout.GAP) / 3;
        for (int index = 0; index < Starter.values().length; index++) {
            final int x = left + index % 3 * (width + BedrockScreenLayout.GAP);
            final int y = this.starterTop(index) - 5;
            graphics.fill(x + 2, y, x + width - 2, y + 3,
                (int) Long.parseLong(Starter.values()[index].skinColor().substring(1), 16));
        }
    }

    private void drawAvatar(final GuiGraphicsExtractor graphics, final Slot slot, final int x, final int y, final int width, final int height) {
        if (this.capeWidget != null) {
            this.capeWidget.setRectangle(width - 8, height - 8, x + 4, y + 4);
            this.capeWidget.extractRenderState(graphics);
            return;
        }
        // The account render is 3:4. Fit it inside the panel without stretching.
        final int drawHeight = Math.min(height - 8, (width - 8) * 4 / 3);
        final int drawWidth = drawHeight * 3 / 4;
        BedrockImageCache.drawEncoded(graphics, slot.profileHash(), this.activeAvatar,
            x + (width - drawWidth) / 2, y + (height - drawHeight) / 2, drawWidth, drawHeight);
    }

    private Slot selectedSlotData() {
        return this.wardrobe.slots().get(this.selectedSlot);
    }

    private Height currentHeight() {
        return this.wardrobe == null ? null : BedrockCharacterProfiles.height(this.selectedSlotData()).orElse(null);
    }

    private String currentArm() {
        return this.wardrobe == null ? "" : this.selectedSlotData().arm();
    }

    private Component armLabel(final String arm) {
        return "slim".equals(arm) ? Component.translatable("bedrock_character_slots.viafabricplus.narrow")
            : "wide".equals(arm) ? Component.translatable("bedrock_character_slots.viafabricplus.wide") : Component.literal("?");
    }

    private int blockWidth() {
        return Math.min(this.width - BedrockScreenLayout.MARGIN * 2, 360);
    }

    private int blockLeft() {
        return (this.width - this.blockWidth()) / 2;
    }

    private int previewWidth() {
        return Math.clamp(this.blockWidth() / 3, 80, 120);
    }

    private int tabsTop() {
        return BedrockScreenLayout.TOP_BAR + 2;
    }

    private int contentTop() {
        return this.contentTop(this.view);
    }

    /** The color and starter pickers hide the tabs and slots, so their content starts right below the title. */
    private int contentTop(final View view) {
        return view == View.COLORS || view == View.PRESETS ? this.tabsTop() : this.tabsTop() + 2 * BedrockScreenLayout.ROW + 4;
    }

    private int contentBottom() {
        return BedrockScreenLayout.contentBottom(this.height, true);
    }

    private int starterTop(final int index) {
        return this.contentTop(View.PRESETS) + 8 + index / 3 * 30;
    }

    private int wardrobeWidth() {
        return Math.min(this.width - BedrockScreenLayout.MARGIN * 2, 720);
    }

    private int wardrobeLeft() {
        return (this.width - this.wardrobeWidth()) / 2;
    }

    private int categoryWidth() {
        return Math.clamp(this.wardrobeWidth() / 4, 80, 110);
    }

    private boolean showDetails() {
        return this.wardrobeWidth() >= 520;
    }

    private int detailWidth() {
        return this.showDetails() ? Math.clamp(this.wardrobeWidth() / 4, 120, 160) : 0;
    }

    private int detailLeft() {
        return this.wardrobeLeft() + this.wardrobeWidth() - this.detailWidth();
    }

    private int gridLeft() {
        return this.wardrobeLeft() + this.categoryWidth() + BedrockScreenLayout.MARGIN;
    }

    private int gridTop() {
        return this.contentTop(View.WARDROBE) + BedrockScreenLayout.ROW;
    }

    private int gridWidth() {
        return (this.showDetails() ? this.detailLeft() - BedrockScreenLayout.MARGIN
            : this.wardrobeLeft() + this.wardrobeWidth()) - this.gridLeft();
    }

    /** Large windows get 56 pixel cells. Smaller ones shrink the cells so at least two rows fit. */
    private int cellSize() {
        final int available = this.contentBottom() - this.gridTop();
        return Math.clamp((available - BedrockScreenLayout.GAP) / 2 - BedrockScreenLayout.GAP / 2, 28, 56);
    }

    private int cellStep() {
        return this.cellSize() + BedrockScreenLayout.GAP;
    }

    private int gridColumns() {
        return Math.max(1, (this.gridWidth() + BedrockScreenLayout.GAP) / this.cellStep());
    }

    private int gridRows() {
        return Math.max(1, (this.contentBottom() - this.gridTop() + BedrockScreenLayout.GAP) / this.cellStep());
    }

    private int pageSize() {
        return this.gridColumns() * this.gridRows();
    }

    private void renderWardrobe(final GuiGraphicsExtractor graphics) {
        final int gridLeft = this.gridLeft();
        final int top = this.contentTop();
        if (this.items == null) {
            graphics.textWithWordWrap(this.font, Component.translatable(this.itemsFailed
                ? "bedrock_character_slots.viafabricplus.items_failed" : "bedrock_character_slots.viafabricplus.items_loading"),
                gridLeft, this.gridTop(), this.gridWidth(), BedrockScreenLayout.MUTED);
            return;
        }
        if (this.items.isEmpty()) {
            graphics.textWithWordWrap(this.font, Component.translatable("bedrock_character_slots.viafabricplus.no_pieces"),
                gridLeft, this.gridTop(), this.gridWidth(), BedrockScreenLayout.MUTED);
            return;
        }
        final int pageSize = this.pageSize();
        final int pages = (this.items.size() + pageSize - 1) / pageSize;
        final Component page = Component.translatable("bedrock_character_slots.viafabricplus.page", this.itemPage + 1, pages);
        graphics.text(this.font, page, gridLeft + this.gridWidth() - this.font.width(page), top + 6, BedrockScreenLayout.MUTED);
        if (this.category != Category.EMOTES && !this.isLimbCategory()) {
            graphics.text(this.font, Component.translatable("bedrock_character_slots.viafabricplus.category_count",
                this.category.label(), this.items.size()), gridLeft, top + 6, -1);
        }
        final Slot slot = this.selectedSlotData();
        final int cell = this.cellSize();
        for (int index = this.itemPage * pageSize; index < Math.min(this.items.size(), (this.itemPage + 1) * pageSize); index++) {
            final WardrobeItem item = this.items.get(index);
            final int offset = index - this.itemPage * pageSize;
            final int x = gridLeft + offset % this.gridColumns() * this.cellStep();
            final int y = this.gridTop() + offset / this.gridColumns() * this.cellStep();
            final int border = index == this.selectedItem ? 0xFFFFFFFF
                : this.isEquippedHere(item, slot) ? 0xFF67C878 : 0xFF3C3C3C;
            graphics.fill(x, y, x + cell, y + cell, border);
            graphics.fill(x + 1, y + 1, x + cell - 1, y + cell - 1, 0xFF202428);
            BedrockImageCache.drawRemote(graphics, item.thumbnailUrl(), x + 2, y + 2, cell - 4, cell - 4);
            if (!item.canEquip() && !this.isEquippedHere(item, slot)) {
                graphics.fill(x + 1, y + 1, x + cell - 1, y + cell - 1, 0x80000000);
            }
        }
        if (this.showDetails()) {
            this.renderDetails(graphics, this.items.get(this.selectedItem), slot);
        }
    }

    private void renderDetails(final GuiGraphicsExtractor graphics, final WardrobeItem item, final Slot slot) {
        final int x = this.detailLeft() + 6;
        final int width = this.detailWidth() - 12;
        int y = this.contentTop() + 6;
        final int thumbnail = Math.min(width, 64);
        BedrockImageCache.drawRemote(graphics, item.thumbnailUrl(), x + (width - thumbnail) / 2, y, thumbnail, thumbnail);
        y += thumbnail + 6;
        graphics.textWithWordWrap(this.font, Component.literal(item.name()), x, y, width, -1);
        y += this.font.split(Component.literal(item.name()), width).size() * 9 + 2;
        graphics.text(this.font, BedrockScreenLayout.ellipsize(this.font,
            Component.translatable("bedrock_character_slots.viafabricplus.item_number", this.selectedItem + 1, this.items.size()),
            width), x, y, BedrockScreenLayout.MUTED);
        y += 14;
        graphics.textWithWordWrap(this.font, this.pieceStatus(item), x, y, width, ACCENT_COLOR);
        y += this.font.split(this.pieceStatus(item), width).size() * 9 + 6;
        final int avatarHeight = this.contentBottom() - y - 4;
        if (this.wardrobe.activeSlot() == slot.number() && (this.activeAvatar != null || this.capeWidget != null) && avatarHeight >= 60) {
            this.drawAvatar(graphics, slot, this.detailLeft(), y, this.detailWidth(), avatarHeight);
        }
    }

    private Component pieceStatus(final WardrobeItem item) {
        final Slot slot = this.selectedSlotData();
        if (this.isEquippedHere(item, slot)) {
            return this.category == Category.EMOTES
                ? Component.translatable("bedrock_character_slots.viafabricplus.emote_equipped", this.selectedEmoteSlot + 1)
                : Component.translatable("bedrock_character_slots.viafabricplus.equipped");
        }
        if (!item.canEquip()) {
            return Component.translatable("bedrock_character_slots.viafabricplus.piece_locked");
        }
        if (this.isSaved(item)) {
            return Component.translatable(this.category == Category.EMOTES
                ? "bedrock_character_slots.viafabricplus.emote_available"
                : this.category == Category.CAPES ? "bedrock_character_slots.viafabricplus.cape_available"
                : "bedrock_character_slots.viafabricplus.saved_piece");
        }
        return Component.translatable("bedrock_character_slots.viafabricplus.piece_available");
    }

    private void renderSize(final GuiGraphicsExtractor graphics, final int left, final int top) {
        if (!this.selectedSlotData().occupied()) {
            graphics.text(this.font, Component.translatable("bedrock_character_slots.viafabricplus.empty"), left, top + 4,
                BedrockScreenLayout.MUTED);
            return;
        }
        graphics.text(this.font, Component.translatable("bedrock_character_slots.viafabricplus.height"), left, top + 2, -1);
        graphics.text(this.font, Component.translatable("bedrock_character_slots.viafabricplus.arm_size"),
            left, top + 14 + BedrockScreenLayout.ROW + 6, -1);
    }

    private void renderColors(final GuiGraphicsExtractor graphics, final int left, final int top) {
        graphics.text(this.font, Component.translatable(this.colorLabel()), left, top + 6, -1);
    }

    @Override
    public boolean mouseClicked(final MouseButtonEvent event, final boolean doubleClick) {
        if (this.view == View.WARDROBE && !this.saving && this.items != null && !this.items.isEmpty()
            && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            final int index = this.itemAt(event.x(), event.y());
            if (index >= 0) {
                this.selectedItem = index;
                this.editFailed = false;
                this.acquisitionFailed = false;
                this.updateControls();
                if (doubleClick && this.editPiece.active) {
                    this.changePiece();
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(final double x, final double y, final double horizontal, final double vertical) {
        if (this.view == View.WARDROBE && vertical != 0 && x >= this.gridLeft() && x < this.gridLeft() + this.gridWidth()
            && y >= this.gridTop() && y < this.contentBottom() && this.items != null && this.items.size() > this.pageSize()) {
            this.changePage(vertical > 0 ? -1 : 1);
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    private int itemAt(final double x, final double y) {
        final int column = (int) Math.floor((x - this.gridLeft()) / this.cellStep());
        final int row = (int) Math.floor((y - this.gridTop()) / this.cellStep());
        if (column < 0 || column >= this.gridColumns() || row < 0 || row >= this.gridRows()
            || x - this.gridLeft() - column * this.cellStep() >= this.cellSize()
            || y - this.gridTop() - row * this.cellStep() >= this.cellSize()) {
            return -1;
        }
        final int index = this.itemPage * this.pageSize() + row * this.gridColumns() + column;
        return index < this.items.size() ? index : -1;
    }

    private int swatchSize() {
        return this.height >= 320 ? 24 : 18;
    }

    private void updateColorSwatches() {
        final List<String> colors = this.palette();
        final int size = this.swatchSize();
        final int step = size + BedrockScreenLayout.GAP;
        final int columns = Math.max(1, Math.min(colors.size(), (this.blockWidth() + BedrockScreenLayout.GAP) / step));
        final int left = this.blockLeft() + (this.blockWidth() - columns * step + BedrockScreenLayout.GAP) / 2;
        final int top = this.contentTop(View.COLORS) + BedrockScreenLayout.ROW + 4;
        for (final ColorSwatch swatch : this.colorSwatches) {
            swatch.setVisible(this.view == View.COLORS && this.wardrobe != null && swatch.index < colors.size());
            swatch.active = !this.saving && !this.loading;
            if (swatch.index < colors.size()) {
                swatch.setRectangle(size, size, left + swatch.index % columns * step, top + swatch.index / columns * step);
                swatch.setMessage(Component.literal(colors.get(swatch.index)));
                swatch.setTooltip(Tooltip.create(swatch.getMessage()));
            }
        }
    }

    private List<String> palette() {
        return this.colorTarget.palette();
    }

    private String colorLabel() {
        return colorLabel(this.colorTarget);
    }

    private static String colorLabel(final ColorTarget target) {
        return switch (target) {
            case SKIN -> "bedrock_character_slots.viafabricplus.skin_tone";
            case HAIR -> "bedrock_character_slots.viafabricplus.hair_color";
            case FACIAL_HAIR -> "bedrock_character_slots.viafabricplus.facial_hair_color";
            case IRIS -> "bedrock_character_slots.viafabricplus.iris_color";
            case EYEBROWS -> "bedrock_character_slots.viafabricplus.eyebrow_color";
            case SCLERA -> "bedrock_character_slots.viafabricplus.sclera_color";
            case MOUTH -> "bedrock_character_slots.viafabricplus.mouth_color";
        };
    }

    private void nextColorChannel() {
        final List<ColorTarget> targets = this.availableColors;
        if (targets.size() < 2) {
            return;
        }
        this.colorTarget = targets.get((targets.indexOf(this.colorTarget) + 1) % targets.size());
        this.selectedColor = this.colorTarget.paletteIndex(this.currentColor());
        this.editFailed = false;
        this.acquisitionFailed = false;
        this.updateControls();
    }

    private boolean isEquipped(final WardrobeItem item, final Slot slot) {
        return slot.pieceIds().stream().anyMatch(item::matches);
    }

    private boolean isSaved(final WardrobeItem item) {
        return this.wardrobe.slots().stream().anyMatch(slot -> this.isEquipped(item, slot))
            || BedrockCharacterProfiles.hasPresetPiece(item) || this.category == Category.CAPES;
    }

    private boolean isEquippedHere(final WardrobeItem item, final Slot slot) {
        return this.category == Category.EMOTES
            ? item.matches(BedrockCharacterProfiles.emoteIds(slot, this.items).get(this.selectedEmoteSlot))
            : this.isLimbCategory() ? BedrockCharacterProfiles.limbEquipped(slot, item, this.limbSide)
            : this.isEquipped(item, slot);
    }

    private boolean isLimbCategory() {
        return this.category == Category.ARMS || this.category == Category.LEGS;
    }

    private void changeView(final View next) {
        this.view = next;
        this.confirmDelete = false;
        this.updateControls();
        if (next == View.WARDROBE) {
            this.loadCategory();
        }
    }

    private void toggleColors() {
        if (this.view == View.COLORS) {
            this.view = this.colorOrigin;
        } else {
            if (this.availableColors.isEmpty()) {
                return;
            }
            this.colorOrigin = this.view;
            this.colorTarget = this.availableColors.getFirst();
            this.selectedColor = this.colorTarget.paletteIndex(this.currentColor());
            this.editFailed = false;
            this.acquisitionFailed = false;
            this.view = View.COLORS;
        }
        this.updateControls();
    }

    private String currentColor() {
        return this.currentColor(this.colorTarget);
    }

    private String currentColor(final ColorTarget target) {
        if (this.wardrobe == null) {
            return "";
        }
        final Slot slot = this.wardrobe.slots().get(this.selectedSlot);
        if (target == ColorTarget.SKIN) {
            return slot.skinColor();
        }
        if (this.items == null || this.items.isEmpty()) {
            return "";
        }
        final WardrobeItem item = this.items.get(this.selectedItem);
        final JsonObject collection = slot.profile().getAsJsonObject("personaCollection");
        if (collection == null || !collection.has("universalApp")) {
            return "";
        }
        for (final JsonElement entry : collection.getAsJsonArray("universalApp")) {
            if (!entry.isJsonObject()) {
                continue;
            }
            final JsonObject piece = entry.getAsJsonObject();
            if (piece.has("id") && item.matches(piece.get("id").getAsString())
                && piece.has("col") && piece.getAsJsonArray("col").size() > target.channel()) {
                return piece.getAsJsonArray("col").get(target.channel()).getAsString();
            }
        }
        return "";
    }

    private void selectCategory(final Category category) {
        if (this.category == category) {
            return;
        }
        this.category = category;
        this.limbSide = BedrockLimbSide.BOTH;
        this.selectedItem = 0;
        this.itemPage = 0;
        this.items = null;
        this.itemsFailed = false;
        this.editFailed = false;
        this.acquisitionFailed = false;
        this.updateControls();
        this.loadCategory();
    }

    private void loadCategory() {
        final BedrockAuthManager account = ViaFabricPlusBedrock.impl().account().get();
        if (account == null || this.wardrobe == null || this.itemsLoading
            || this.loadedCategory == this.category && this.items != null) {
            return;
        }
        final Category requested = this.category;
        this.itemsLoading = true;
        this.itemsFailed = false;
        BedrockCharacterProfiles.loadItems(account, requested).whenComplete((loaded, error) -> this.minecraft.execute(() -> {
            this.itemsLoading = false;
            if (this.minecraft.gui.screen() != this) {
                return;
            }
            if (this.category != requested) {
                this.loadCategory();
                return;
            }
            if (error != null) {
                this.itemsFailed = true;
                ViaFabricPlusBedrock.impl().logger().warn("Could not load Bedrock wardrobe items", error);
            } else {
                this.items = loaded;
                this.loadedCategory = requested;
                this.selectedItem = Math.min(this.selectedItem, Math.max(0, loaded.size() - 1));
            }
            this.updateControls();
        }));
    }

    private void releasePreview() {
        this.avatarRequest++;
        this.loadingPreview = null;
        this.capeWidget = null;
        if (this.capePreview != null) {
            this.capePreview.close();
            this.capePreview = null;
        }
    }

    @Override
    public void removed() {
        this.releasePreview();
        super.removed();
    }

    private void loadAvatar(final BedrockAuthManager account) {
        this.releasePreview();
        this.activeAvatar = null;
        this.avatarFailed = false;
        final long request = this.avatarRequest;
        final Slot expected = this.wardrobe.capePreview().orElse(null);
        if (expected == null) {
            this.loadAccountImage(account, request);
            return;
        }
        // The account PNG can show the cape through the torso. Render the same attached model as the dressing room.
        this.loadingPreview = BedrockCharacterProfiles.loadActiveModel(account);
        this.loadingPreview.whenComplete((prepared, error) -> this.minecraft.execute(() -> {
            if (this.minecraft.gui.screen() != this || this.avatarRequest != request) {
                return;
            }
            this.loadingPreview = null;
            if (error == null && prepared.slot().number() == expected.number()
                    && expected.profileHash().equals(prepared.slot().profileHash())) {
                try {
                    this.capePreview = BedrockPlayerSkins.preview(prepared.skinData());
                    this.capeWidget = new PlayerSkinWidget(1, 1, this.minecraft.getEntityModels(), this.capePreview::skin);
                    return;
                } catch (IOException | IllegalArgumentException unsupported) {
                    ViaFabricPlusBedrock.impl().logger().warn("Could not preview the equipped cape", unsupported);
                }
            }
            this.loadAccountImage(account, request);
        }));
    }

    private void loadAccountImage(final BedrockAuthManager account, final long request) {
        BedrockCharacterProfiles.loadActiveAvatar(account).whenComplete((encoded, error) -> this.minecraft.execute(() -> {
            if (this.minecraft.gui.screen() != this || this.avatarRequest != request) {
                return;
            }
            if (error != null) {
                ViaFabricPlusBedrock.impl().logger().warn("Could not load Bedrock character preview", error);
                this.avatarFailed = true;
            } else {
                this.activeAvatar = encoded;
            }
        }));
    }

    private void loadColors() {
        final BedrockAuthManager account = ViaFabricPlusBedrock.impl().account().get();
        final View origin = this.view == View.COLORS ? this.colorOrigin : this.view;
        final Slot slot = this.wardrobe == null ? null : this.wardrobe.slots().get(this.selectedSlot);
        final WardrobeItem item = this.items == null || this.items.isEmpty() ? null : this.items.get(this.selectedItem);
        final List<ColorTarget> targets = origin == View.SLOTS ? List.of(ColorTarget.SKIN)
            : origin == View.WARDROBE && item != null && slot != null && this.isEquipped(item, slot)
                ? this.category.colorTargets() : List.of();
        if (account == null || this.loading || slot == null || !slot.occupied() || targets.isEmpty()) {
            this.colorContext = null;
            this.availableColors = List.of();
            this.colorsLoading = false;
            this.colorRequest++;
            return;
        }
        final ColorContext context = new ColorContext(account, slot.profileHash(), origin == View.SLOTS ? "" : item.packId(), targets);
        if (context.equals(this.colorContext)) {
            return;
        }
        this.colorContext = context;
        this.availableColors = List.of();
        this.colorsLoading = true;
        final long request = ++this.colorRequest;
        BedrockCharacterProfiles.loadColorTargets(account, slot, targets,
            origin == View.SLOTS ? List.of() : this.items).whenComplete((loaded, error) -> this.minecraft.execute(() -> {
                if (request != this.colorRequest) {
                    return;
                }
                this.colorsLoading = false;
                if (this.minecraft.gui.screen() != this
                    || ViaFabricPlusBedrock.impl().account().get() != account) {
                    this.colorContext = null;
                    return;
                }
                if (error != null) {
                    ViaFabricPlusBedrock.impl().logger().warn("Could not load Bedrock character colors", error);
                } else {
                    this.availableColors = loaded;
                }
                this.updateControls();
            }));
    }

    private void changePage(final int offset) {
        if (this.items == null || this.items.isEmpty()) {
            return;
        }
        final int pages = (this.items.size() + this.pageSize() - 1) / this.pageSize();
        this.itemPage = Math.floorMod(this.itemPage + offset, pages);
        this.selectedItem = Math.min(this.itemPage * this.pageSize(), this.items.size() - 1);
        this.updateControls();
    }

    private void updateControls() {
        this.loadColors();
        this.updateColorSwatches();
        this.refreshButton.active = !this.loading && !this.saving && ViaFabricPlusBedrock.impl().account().get() != null;
        final boolean canEditSides = this.isLimbCategory() && this.wardrobe != null
            && this.items != null && !this.items.isEmpty()
            && (BedrockCharacterProfiles.canEditLimbSides(this.wardrobe, this.wardrobe.slots().get(this.selectedSlot),
                this.items, this.items.get(this.selectedItem))
                || BedrockCharacterProfiles.canResetLimb(this.wardrobe.slots().get(this.selectedSlot),
                    this.category, this.items, BedrockLimbSide.BOTH));
        if (this.isLimbCategory() && !canEditSides) {
            this.limbSide = BedrockLimbSide.BOTH;
        }

        this.slotsTab.setVisible(this.view != View.COLORS && this.view != View.PRESETS);
        this.wardrobeTab.setVisible(this.view != View.COLORS && this.view != View.PRESETS);
        this.sizeTab.setVisible(this.view != View.COLORS && this.view != View.PRESETS);
        for (int index = 0; index < this.slotButtons.length; index++) {
            final Button button = this.slotButtons[index];
            button.setVisible(this.view != View.COLORS && this.view != View.PRESETS);
            final Slot slot = this.wardrobe == null ? null : this.wardrobe.slots().get(index);
            final Component label = Component.translatable("bedrock_character_slots.viafabricplus.slot", index + 1);
            // Green marks the account's active character and gray marks an empty slot.
            button.setMessage(slot == null ? label : this.wardrobe.activeSlot() == index + 1 ? label.copy().withStyle(ChatFormatting.GREEN)
                : slot.occupied() ? label : label.copy().withStyle(ChatFormatting.GRAY));
            button.setTooltip(slot == null ? null : Tooltip.create(Component.translatable(!slot.occupied()
                ? "bedrock_character_slots.viafabricplus.empty" : this.wardrobe.activeSlot() == index + 1
                ? "bedrock_character_slots.viafabricplus.active" : "bedrock_character_slots.viafabricplus.saved")));
        }
        for (final Button button : this.presetButtons) {
            button.setVisible(this.view == View.PRESETS);
            button.active = !this.saving;
        }
        this.categories.setVisible(this.view == View.WARDROBE);
        this.categories.active = !this.saving;
        this.categories.show(this.category);
        for (int index = 0; index < this.emoteSlotButtons.length; index++) {
            this.emoteSlotButtons[index].setVisible(this.view == View.WARDROBE && this.category == Category.EMOTES);
            this.emoteSlotButtons[index].active = !this.saving;
        }
        for (final BedrockLimbSide side : BedrockLimbSide.values()) {
            final Button button = this.limbSideButtons[side.ordinal()];
            button.setVisible(this.view == View.WARDROBE && this.isLimbCategory());
            button.active = !this.saving && (side == BedrockLimbSide.BOTH || canEditSides);
        }
        final Slot sizeSlot = this.wardrobe == null ? null : this.wardrobe.slots().get(this.selectedSlot);
        final Height currentHeight = sizeSlot == null ? null : BedrockCharacterProfiles.height(sizeSlot).orElse(null);
        for (int index = 0; index < this.heightButtons.length; index++) {
            this.heightButtons[index].setVisible(this.view == View.SIZE);
            this.heightButtons[index].active = !this.saving && !this.loading && sizeSlot != null && sizeSlot.occupied()
                && currentHeight != null;
        }
        for (int index = 0; index < this.armSizeButtons.length; index++) {
            this.armSizeButtons[index].setVisible(this.view == View.SIZE);
            this.armSizeButtons[index].active = !this.saving && !this.loading && sizeSlot != null && sizeSlot.occupied()
                && ("wide".equals(sizeSlot.arm()) || "slim".equals(sizeSlot.arm()));
        }
        this.previewEmote.setVisible(this.view == View.WARDROBE && this.category == Category.EMOTES);
        this.previewEmote.active = this.items != null && !this.items.isEmpty()
            && "persona_emote".equals(this.items.get(this.selectedItem).type());
        this.previousItem.setVisible(this.view == View.WARDROBE);
        this.nextItem.setVisible(this.view == View.WARDROBE);
        this.useSlot.setVisible(this.view == View.SLOTS);
        this.deleteSlot.setVisible(this.view == View.SLOTS);
        this.editPiece.setVisible(this.view == View.WARDROBE || this.view == View.COLORS);
        this.resetLimb.setVisible(this.view == View.WARDROBE && this.isLimbCategory());
        this.resetLimb.active = !this.saving && !this.loading && !this.itemsLoading && this.wardrobe != null
            && this.items != null && this.loadedCategory == this.category
            && BedrockCharacterProfiles.canResetLimb(this.wardrobe.slots().get(this.selectedSlot),
                this.category, this.items, this.limbSide);
        this.colorButton.setVisible(this.view == View.COLORS || (this.colorsLoading || !this.availableColors.isEmpty())
            && (this.view == View.SLOTS || this.view == View.WARDROBE));
        this.colorChannelButton.setVisible(this.view == View.COLORS && this.colorOrigin == View.WARDROBE
            && this.availableColors.size() > 1);
        this.colorChannelButton.setMessage(Component.translatable(this.colorLabel()));
        this.refreshButton.setVisible(this.view != View.COLORS && this.view != View.PRESETS);
        this.presetBackButton.setVisible(this.view == View.PRESETS);
        this.presetBackButton.active = !this.saving;
        this.colorButton.setMessage(Component.translatable(this.view == View.COLORS
            ? "bedrock_character_slots.viafabricplus.back"
            : this.view == View.SLOTS ? "bedrock_character_slots.viafabricplus.skin_tone"
            : this.category.colorTargets().isEmpty() ? "bedrock_character_slots.viafabricplus.choose_color"
            : colorLabel(this.category.colorTargets().getFirst())));
        this.colorButton.active = !this.saving && !this.loading && (this.view == View.COLORS || !this.availableColors.isEmpty() && this.wardrobe != null
            && this.wardrobe.slots().get(this.selectedSlot).occupied()
            && (this.view == View.SLOTS || this.view == View.WARDROBE
                && !this.category.colorTargets().isEmpty()
                && this.items != null
                && !this.items.isEmpty() && this.isEquipped(this.items.get(this.selectedItem),
                    this.wardrobe.slots().get(this.selectedSlot))));
        final boolean activeSlot = this.wardrobe != null && this.wardrobe.activeSlot() == this.selectedSlot + 1;
        final boolean occupied = this.wardrobe != null && this.wardrobe.slots().get(this.selectedSlot).occupied();
        this.useSlot.setMessage(Component.translatable(!occupied
            ? "bedrock_character_slots.viafabricplus.create"
            : activeSlot
            ? this.characterSelected ? "bedrock_character_slots.viafabricplus.world_active"
                : "bedrock_character_slots.viafabricplus.use_in_worlds"
            : "bedrock_character_slots.viafabricplus.use_slot"));
        this.useSlot.active = this.wardrobe != null && !this.saving && !this.loading
            && (!occupied || !activeSlot || !this.characterSelected);
        this.deleteSlot.setMessage(Component.translatable(!occupied
            ? "bedrock_character_slots.viafabricplus.copy_active"
            : this.confirmDelete ? "bedrock_character_slots.viafabricplus.confirm_delete"
                : "bedrock_character_slots.viafabricplus.delete"));
        this.deleteSlot.active = this.wardrobe != null && !this.saving && !this.loading && (occupied
            ? this.wardrobe.slots().stream().filter(Slot::occupied).count() > 1
            : this.wardrobe.activeSlot() > 0
                && this.wardrobe.slots().get(this.wardrobe.activeSlot() - 1).occupied());
        final boolean hasPages = this.items != null && this.items.size() > this.pageSize();
        this.previousItem.active = hasPages;
        this.nextItem.active = hasPages;
        if (this.view == View.COLORS) {
            this.editPiece.setMessage(Component.translatable("bedrock_character_slots.viafabricplus.apply_color"));
            this.editPiece.active = !this.saving && !this.loading && this.selectedColor >= 0
                && this.availableColors.contains(this.colorTarget)
                && (this.colorTarget == ColorTarget.SKIN || this.items != null)
                && this.selectedColor != this.colorTarget.paletteIndex(this.currentColor());
        } else if (this.view == View.WARDROBE && this.wardrobe != null && this.items != null && !this.items.isEmpty()) {
            final WardrobeItem item = this.items.get(this.selectedItem);
            final Slot slot = this.wardrobe.slots().get(this.selectedSlot);
            final boolean equipped = this.isEquippedHere(item, slot);
            this.editPiece.setMessage(!equipped && !item.canEquip()
                ? Component.translatable(item.price() == 0 ? "bedrock_character_slots.viafabricplus.get"
                    : "bedrock_character_slots.viafabricplus.buy", item.price())
                : Component.translatable(this.pieceActionLabel(equipped)));
            this.editPiece.active = !this.saving && !this.loading && slot.occupied()
                && (equipped || item.canEquip() || item.price() >= 0);
        } else {
            this.editPiece.active = false;
        }
        final List<Button> footer = List.of(this.previousItem, this.nextItem, this.useSlot, this.deleteSlot,
                this.editPiece, this.resetLimb, this.colorButton, this.refreshButton, this.presetBackButton, this.previewEmote)
            .stream().filter(button -> button.isVisible()).toList();
        final int buttonWidth = Math.min(120, (this.width - 24 - (footer.size() - 1) * 4) / footer.size());
        int x = (this.width - footer.size() * buttonWidth - (footer.size() - 1) * 4) / 2;
        for (final Button button : footer) {
            button.setWidth(buttonWidth);
            button.setX(x);
            x += buttonWidth + 4;
        }
    }

    private String pieceActionLabel(final boolean equipped) {
        return switch (this.category) {
            case EMOTES -> equipped ? "bedrock_character_slots.viafabricplus.remove_emote"
                : "bedrock_character_slots.viafabricplus.use_emote";
            case CAPES -> equipped ? "bedrock_character_slots.viafabricplus.remove_cape"
                : "bedrock_character_slots.viafabricplus.use_cape";
            default -> equipped ? "bedrock_character_slots.viafabricplus.remove_piece"
                : "bedrock_character_slots.viafabricplus.use_piece";
        };
    }

    private void changeArmSize(final String armSize) {
        if (this.wardrobe == null || this.saving || armSize.equals(this.currentArm())) {
            return;
        }
        final BedrockAuthManager account = ViaFabricPlusBedrock.impl().account().get();
        if (account == null) {
            return;
        }
        final Slot slot = this.wardrobe.slots().get(this.selectedSlot);
        this.saveCharacterEdit(account, slot, BedrockCharacterProfiles.changeArmSize(
            account, slot.number(), slot.profileHash(), armSize));
    }

    private void changeHeight(final Height height) {
        if (this.wardrobe == null || this.saving || height == this.currentHeight()) {
            return;
        }
        final BedrockAuthManager account = ViaFabricPlusBedrock.impl().account().get();
        if (account == null) {
            return;
        }
        final Slot slot = this.wardrobe.slots().get(this.selectedSlot);
        this.saveCharacterEdit(account, slot, BedrockCharacterProfiles.changeHeight(
            account, slot.number(), slot.profileHash(), height));
    }

    private void changePiece() {
        if (this.view == View.COLORS) {
            this.applyColor();
            return;
        }
        final BedrockAuthManager account = ViaFabricPlusBedrock.impl().account().get();
        if (account == null || this.wardrobe == null || this.items == null || this.items.isEmpty() || this.saving) {
            return;
        }
        final WardrobeItem item = this.items.get(this.selectedItem);
        final Slot slot = this.wardrobe.slots().get(this.selectedSlot);
        final boolean remove = this.isEquippedHere(item, slot);
        if (!remove && !item.canEquip()) {
            if (item.price() > 0) {
                VFPScreen.setScreen(new ConfirmScreen(confirmed -> {
                    VFPScreen.setScreen(this);
                    if (confirmed) {
                        this.acquireItem(account, this.category, item);
                    }
                }, Component.translatable("bedrock_character_slots.viafabricplus.buy_confirm", item.name()),
                    Component.translatable("bedrock_character_slots.viafabricplus.buy_explanation", item.price())));
            } else if (item.price() == 0) {
                this.acquireItem(account, this.category, item);
            }
            return;
        }
        final var operation = this.category == Category.EMOTES
            ? BedrockCharacterProfiles.changeEmote(account, slot.number(), slot.profileHash(),
                this.items, item, this.selectedEmoteSlot, remove)
            : this.category == Category.CAPES
                ? BedrockCharacterProfiles.changeCape(account, slot.number(), slot.profileHash(), this.items, item, remove)
            : this.isLimbCategory()
                ? BedrockCharacterProfiles.changeLimb(account, slot.number(), slot.profileHash(), this.items, item, this.limbSide, remove)
                : BedrockCharacterProfiles.changePiece(account, slot.number(), slot.profileHash(), this.items, item, remove);
        this.saveCharacterEdit(account, slot, operation);
    }

    private void resetLimb() {
        final BedrockAuthManager account = ViaFabricPlusBedrock.impl().account().get();
        if (account == null || this.wardrobe == null || this.items == null || this.saving
            || this.loading || this.itemsLoading || this.loadedCategory != this.category) {
            return;
        }
        final Slot slot = this.wardrobe.slots().get(this.selectedSlot);
        if (!BedrockCharacterProfiles.canResetLimb(slot, this.category, this.items, this.limbSide)) {
            return;
        }
        this.saveCharacterEdit(account, slot, BedrockCharacterProfiles.resetLimb(account, slot.number(),
            slot.profileHash(), this.category, this.items, this.limbSide));
    }

    private void saveCharacterEdit(final BedrockAuthManager account, final Slot slot,
                                 final CompletableFuture<AccountWardrobe> operation) {
        this.saving = true;
        this.editFailed = false;
        this.acquisitionFailed = false;
        this.updateControls();
        operation
            .whenComplete((loaded, error) -> this.minecraft.execute(() -> {
                if (this.minecraft.gui.screen() != this) {
                    return;
                }
                this.saving = false;
                if (error != null) {
                    this.editFailed = true;
                    ViaFabricPlusBedrock.impl().logger().warn("Could not edit Bedrock character piece", error);
                } else {
                    this.wardrobe = loaded;
                    if (loaded.activeSlot() == slot.number()) {
                        this.loadAvatar(account);
                        if (this.characterSelected) {
                            this.refreshCharacter(account);
                            return;
                        }
                    }
                }
                this.updateControls();
            }));
    }

    private void acquireItem(final BedrockAuthManager account, final Category category, final WardrobeItem item) {
        if (this.saving || this.loading || ViaFabricPlusBedrock.impl().account().get() != account) {
            return;
        }
        this.saving = true;
        this.acquiring = true;
        this.acquisitionFailed = false;
        this.editFailed = false;
        this.updateControls();
        BedrockMarketplaceTransactions.acquire(account, category, item).whenComplete((loaded, error) ->
            this.minecraft.execute(() -> {
                this.saving = false;
                this.acquiring = false;
                this.wallet.refresh();
                if (ViaFabricPlusBedrock.impl().account().get() != account) {
                    return;
                }
                if (error != null) {
                    this.acquisitionFailed = true;
                    ViaFabricPlusBedrock.impl().logger().warn("Could not acquire Bedrock wardrobe item", error);
                } else if (this.category == category) {
                    this.items = loaded;
                    this.loadedCategory = category;
                    for (int index = 0; index < loaded.size(); index++) {
                        if (loaded.get(index).id().equals(item.id())) {
                            this.selectedItem = index;
                            this.itemPage = index / this.pageSize();
                            break;
                        }
                    }
                }
                if (this.minecraft.gui.screen() == this) {
                    this.updateControls();
                }
            }));
    }

    private void applyColor() {
        final BedrockAuthManager account = ViaFabricPlusBedrock.impl().account().get();
        if (account == null || this.wardrobe == null || this.saving || this.selectedColor < 0
            || !this.availableColors.contains(this.colorTarget)) {
            return;
        }
        final Slot slot = this.wardrobe.slots().get(this.selectedSlot);
        this.saving = true;
        this.editFailed = false;
        this.acquisitionFailed = false;
        this.updateControls();
        BedrockCharacterProfiles.changeColor(account, slot.number(), slot.profileHash(), this.colorTarget,
            this.palette().get(this.selectedColor), this.colorTarget == ColorTarget.SKIN ? List.of() : this.items)
            .whenComplete((loaded, error) -> this.minecraft.execute(() -> {
                if (this.minecraft.gui.screen() != this) {
                    return;
                }
                this.saving = false;
                if (error != null) {
                    this.editFailed = true;
                    ViaFabricPlusBedrock.impl().logger().warn("Could not change Bedrock character color", error);
                } else {
                    this.wardrobe = loaded;
                    if (loaded.activeSlot() == slot.number()) {
                        this.loadAvatar(account);
                        if (this.characterSelected) {
                            this.refreshCharacter(account);
                            return;
                        }
                    }
                }
                this.updateControls();
            }));
    }

    private void selectSlot() {
        final BedrockAuthManager account = ViaFabricPlusBedrock.impl().account().get();
        if (account == null || this.wardrobe == null || this.saving) {
            return;
        }
        final int slotNumber = this.selectedSlot + 1;
        this.saving = true;
        this.selectionFailed = false;
        this.updateControls();
        BedrockCharacterProfiles.selectSlot(account, slotNumber).whenComplete((loaded, error) -> this.minecraft.execute(() -> {
            if (this.minecraft.gui.screen() != this) {
                return;
            }
            if (error != null) {
                this.saving = false;
                this.selectionFailed = true;
                ViaFabricPlusBedrock.impl().logger().warn("Could not select Bedrock character slot", error);
            } else {
                this.wardrobe = loaded;
                this.loadAvatar(account);
                if (this.characterSelected) {
                    this.refreshCharacter(account);
                    return;
                }
                this.saving = false;
            }
            this.updateControls();
        }));
    }

    private void useSelectedSlot() {
        if (this.wardrobe != null && !this.wardrobe.slots().get(this.selectedSlot).occupied()) {
            this.changeView(View.PRESETS);
            return;
        }
        if (this.wardrobe != null && this.wardrobe.activeSlot() == this.selectedSlot + 1) {
            final BedrockAuthManager account = ViaFabricPlusBedrock.impl().account().get();
            if (account != null) {
                this.prepareCharacter(account);
            }
        } else {
            this.selectSlot();
        }
    }

    private void createCharacter(final boolean copyActive, final Starter starter) {
        final BedrockAuthManager account = ViaFabricPlusBedrock.impl().account().get();
        if (account == null || this.wardrobe == null || this.saving) {
            return;
        }
        final Slot target = this.wardrobe.slots().get(this.selectedSlot);
        this.saving = true;
        this.selectionFailed = false;
        this.updateControls();
        final var operation = copyActive
            ? BedrockCharacterProfiles.copyActiveToSlot(account, target.number(), target.profileHash())
            : BedrockCharacterProfiles.createStarterCharacter(account, target.number(), target.profileHash(), starter);
        operation
            .whenComplete((loaded, error) -> this.minecraft.execute(() -> {
                if (this.minecraft.gui.screen() != this) {
                    return;
                }
                if (error != null) {
                    this.saving = false;
                    this.selectionFailed = true;
                    ViaFabricPlusBedrock.impl().logger().warn("Could not create Bedrock character", error);
                } else {
                    this.wardrobe = loaded;
                    this.view = View.SLOTS;
                    this.loadAvatar(account);
                    if (this.characterSelected) {
                        this.refreshCharacter(account);
                        return;
                    }
                    this.saving = false;
                }
                this.updateControls();
            }));
    }

    private void deleteSelectedSlot() {
        if (this.wardrobe != null && !this.wardrobe.slots().get(this.selectedSlot).occupied()) {
            this.createCharacter(true, null);
            return;
        }
        if (!this.confirmDelete) {
            this.confirmDelete = true;
            this.updateControls();
            return;
        }
        final BedrockAuthManager account = ViaFabricPlusBedrock.impl().account().get();
        if (account == null || this.wardrobe == null || this.saving) {
            return;
        }
        final Slot target = this.wardrobe.slots().get(this.selectedSlot);
        final boolean deletingActive = this.wardrobe.activeSlot() == target.number();
        this.confirmDelete = false;
        this.saving = true;
        this.selectionFailed = false;
        this.updateControls();
        BedrockCharacterProfiles.deleteSlot(account, target.number(), target.profileHash())
            .whenComplete((loaded, error) -> this.minecraft.execute(() -> {
                if (this.minecraft.gui.screen() != this) {
                    return;
                }
                if (error != null) {
                    this.saving = false;
                    this.selectionFailed = true;
                    ViaFabricPlusBedrock.impl().logger().warn("Could not delete Bedrock character", error);
                } else {
                    this.wardrobe = loaded;
                    if (deletingActive) {
                        this.loadAvatar(account);
                        if (this.characterSelected) {
                            this.refreshCharacter(account);
                            return;
                        }
                    }
                    this.saving = false;
                }
                this.updateControls();
            }));
    }

    private void refreshCharacter(final BedrockAuthManager account) {
        try {
            ViaFabricPlusBedrock.impl().appearances()
                .select(BedrockAppearanceStore.accountId(account), Selection.STEVE);
            this.characterSelected = false;
            this.prepareCharacter(account);
        } catch (final IOException e) {
            this.saving = false;
            this.modelFailed = true;
            ViaFabricPlusBedrock.impl().logger().warn("Could not retire the previous account character", e);
            this.updateControls();
        }
    }

    private void prepareCharacter(final BedrockAuthManager account) {
        this.saving = true;
        this.modelFailed = false;
        this.liveFailed = false;
        this.liveRequestGeneration++;
        this.updateControls();
        final BedrockAppearanceStore store = ViaFabricPlusBedrock.impl().appearances();
        final String accountId = BedrockAppearanceStore.accountId(account);
        final var model = this.loadingPreview != null ? this.loadingPreview : BedrockCharacterProfiles.loadActiveModel(account);
        model.whenComplete((prepared, error) -> this.minecraft.execute(() -> {
            if (this.minecraft.gui.screen() != this || !accountId.equals(BedrockAppearanceStore.accountId(
                    ViaFabricPlusBedrock.impl().account().get()))) {
                return;
            }
            this.saving = false;
            if (error != null) {
                this.modelFailed = true;
                ViaFabricPlusBedrock.impl().logger().warn("Could not use Bedrock account character in worlds", error);
            } else {
                try {
                    final var appearance = prepared.importInto(store, accountId);
                    this.characterSelected = true;
                    final int liveGeneration = this.liveRequestGeneration;
                    final var confirmation = BedrockSkinChange.request(appearance);
                    if (confirmation != null) {
                        confirmation.whenComplete((confirmed, liveError) -> this.minecraft.execute(() -> {
                            if (this.minecraft.gui.screen() == this && this.liveRequestGeneration == liveGeneration
                                    && (liveError != null || !Boolean.TRUE.equals(confirmed))) {
                                this.liveFailed = true;
                            }
                        }));
                    }
                } catch (final IOException e) {
                    this.modelFailed = true;
                    ViaFabricPlusBedrock.impl().logger().warn("Could not save the account character", e);
                } catch (final RuntimeException e) {
                    this.liveFailed = true;
                    ViaFabricPlusBedrock.impl().logger().warn("Could not request live Bedrock character skin", e);
                }
            }
            this.updateControls();
        }));
    }

    private void refresh() {
        final BedrockAuthManager account = ViaFabricPlusBedrock.impl().account().get();
        if (account == null || this.loading || this.saving) {
            return;
        }
        this.loading = true;
        this.purchaseStatus = Component.translatable("bedrock_marketplace.viafabricplus.synchronizing");
        this.colorContext = null;
        this.availableColors = List.of();
        this.colorsLoading = false;
        this.colorRequest++;
        this.updateControls();
        this.failed = false;
        this.selectionFailed = false;
        this.modelFailed = false;
        this.confirmDelete = false;
        this.liveFailed = false;
        this.liveRequestGeneration++;
        BedrockMarketplaceTransactions.redeemXbox(account).whenComplete((result, error) -> this.minecraft.execute(() -> {
            if (ViaFabricPlusBedrock.impl().account().get() != account || this.minecraft.gui.screen() != this) {
                this.loading = false;
                this.purchaseStatus = null;
                return;
            }
            if (error != null) {
                this.purchaseStatus = Component.translatable("bedrock_marketplace.viafabricplus.sync_failed");
                ViaFabricPlusBedrock.impl().logger().warn("Could not synchronize Microsoft Store purchases", error);
            } else {
                this.purchaseStatus = result.failed() == 0 ? null
                    : Component.translatable("bedrock_marketplace.viafabricplus.sync_partial", result.failed());
            }
            this.wallet.refresh();
            this.loadWardrobe(account);
        }));
    }

    private void loadWardrobe(final BedrockAuthManager account) {
        BedrockCharacterProfiles.load(account).whenComplete((loaded, error) -> this.minecraft.execute(() -> {
            this.loading = false;
            if (this.minecraft.gui.screen() != this || ViaFabricPlusBedrock.impl().account().get() != account) {
                return;
            }
            if (error != null) {
                this.failed = true;
                ViaFabricPlusBedrock.impl().logger().warn("Could not load Bedrock character slots", error);
            } else {
                if (this.wardrobe == null && loaded.activeSlot() > 0
                    && loaded.activeSlot() <= loaded.slots().size()) {
                    this.selectedSlot = loaded.activeSlot() - 1;
                }
                this.wardrobe = loaded;
                try {
                    final var appearance = ViaFabricPlusBedrock.impl().appearances()
                        .load(BedrockAppearanceStore.accountId(account));
                    this.characterSelected = loaded.activeSlot() > 0
                        && ViaFabricPlusBedrock.impl().appearances().usesAccountCharacter(
                            BedrockAppearanceStore.accountId(account), loaded.slots().get(loaded.activeSlot() - 1));
                    if (appearance.selection() == Selection.PERSONA && !this.characterSelected) {
                        ViaFabricPlusBedrock.impl().appearances()
                            .select(BedrockAppearanceStore.accountId(account), Selection.STEVE);
                        this.modelFailed = true;
                    }
                } catch (final IOException e) {
                    this.characterSelected = false;
                    ViaFabricPlusBedrock.impl().logger().warn("Could not load selected Bedrock character model", e);
                }
                this.items = null;
                this.loadedCategory = null;
                this.itemsFailed = false;
                this.updateControls();
                this.loadAvatar(account);
                if (this.view == View.WARDROBE) {
                    this.loadCategory();
                }
            }
        }));
    }

    private enum View {
        SLOTS, WARDROBE, SIZE, COLORS, PRESETS
    }

    private final class ColorSwatch extends AbstractButton {

        private final int index;

        private ColorSwatch(final int index) {
            super(0, 0, 18, 18, Component.empty());
            this.index = index;
        }

        @Override
        public void onPress(final InputWithModifiers event) {
            BedrockCharacterSlotsScreen.this.selectedColor = this.index;
            BedrockCharacterSlotsScreen.this.updateControls();
        }

        @Override
        protected void extractContents(final GuiGraphicsExtractor graphics) {
            final BedrockCharacterSlotsScreen screen = BedrockCharacterSlotsScreen.this;
            final int border = this.index == screen.selectedColor ? 0xFFFFFFFF
                : (this.isHovered() || this.isFocused()) ? 0xFFA0A0A0 : 0xFF000000;
            graphics.fill(this.getX(), this.getY(), this.getRight(), this.getBottom(), border);
            graphics.fill(this.getX() + 2, this.getY() + 2, this.getRight() - 2, this.getBottom() - 2,
                (int) Long.parseLong(this.getMessage().getString().substring(1), 16));
            // Mark the color the character wears now, so a new choice is easy to compare.
            if (this.index == screen.colorTarget.paletteIndex(screen.currentColor())) {
                final int centerX = (this.getX() + this.getRight()) / 2;
                final int centerY = (this.getY() + this.getBottom()) / 2;
                graphics.fill(centerX - 3, centerY - 3, centerX + 3, centerY + 3, 0xFF000000);
                graphics.fill(centerX - 2, centerY - 2, centerX + 2, centerY + 2, 0xFFFFFFFF);
            }
        }

        @Override
        protected void updateWidgetNarration(final NarrationElementOutput output) {
            this.defaultButtonNarrationText(output);
        }
    }

    private final class CategoryList extends ObjectSelectionList<CategoryRow> {
        private CategoryList() {
            super(BedrockCharacterSlotsScreen.this.minecraft, BedrockCharacterSlotsScreen.this.categoryWidth(),
                BedrockCharacterSlotsScreen.this.contentBottom() - BedrockCharacterSlotsScreen.this.contentTop(View.WARDROBE),
                BedrockCharacterSlotsScreen.this.contentTop(View.WARDROBE), 14);
            this.setX(BedrockCharacterSlotsScreen.this.wardrobeLeft());
            for (final Category category : Category.values()) {
                this.addEntry(new CategoryRow(category));
            }
        }

        @Override
        public int getRowWidth() {
            return this.getWidth() - 10;
        }

        @Override
        protected int scrollBarX() {
            return this.getRight() - 6;
        }

        private void show(final Category category) {
            for (final CategoryRow row : this.children()) {
                if (row.category == category && this.getSelected() != row) {
                    super.setSelected(row);
                    this.scrollToEntry(row);
                }
            }
        }

        @Override
        public void setSelected(final CategoryRow row) {
            super.setSelected(row);
            if (row != null) {
                BedrockCharacterSlotsScreen.this.selectCategory(row.category);
            }
        }
    }

    private final class CategoryRow extends ObjectSelectionList.Entry<CategoryRow> {
        private final Category category;

        private CategoryRow(final Category category) {
            this.category = category;
        }

        @Override
        public void extractContent(final GuiGraphicsExtractor graphics, final boolean hovered) {
            final CategoryList list = BedrockCharacterSlotsScreen.this.categories;
            graphics.text(BedrockCharacterSlotsScreen.this.font, BedrockScreenLayout.ellipsize(BedrockCharacterSlotsScreen.this.font,
                    Component.literal(this.category.label()), list.getRowWidth() - 6),
                list.getRowLeft() + 3, this.getY() + 2, list.getSelected() == this ? -1 : 0xFFD0D0D0);
        }

        @Override
        public boolean mouseClicked(final MouseButtonEvent click, final boolean doubled) {
            if (BedrockCharacterSlotsScreen.this.saving) {
                return false;
            }
            BedrockCharacterSlotsScreen.this.categories.setSelected(this);
            return true;
        }

        @Override
        public Component getNarration() {
            return Component.translatable("narrator.select", this.category.label());
        }
    }

    private record ColorContext(BedrockAuthManager account, String profileHash, String pieceId, List<ColorTarget> targets) {
    }

}
