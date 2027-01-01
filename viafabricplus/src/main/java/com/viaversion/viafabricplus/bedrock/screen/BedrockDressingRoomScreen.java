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

import com.viaversion.viafabricplus.bedrock.render.BedrockPlayerSkins;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockAppearanceStore;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockAppearanceStore.Appearance;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockAppearanceStore.Selection;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockClassicSkinPack;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockClassicAssets;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockCharacterProfiles;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockSkinChange;
import com.viaversion.viafabricplus.screen.base.VFPScreen;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerSkinWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerSkin;
import org.jspecify.annotations.NonNull;
import org.lwjgl.sdl.SDLDialog;
import org.lwjgl.sdl.SDLError;
import org.lwjgl.sdl.SDL_DialogFileCallback;
import org.lwjgl.sdl.SDL_DialogFileFilter;
import org.lwjgl.system.MemoryUtil;

/** Selects a classic Bedrock skin and cape for the next connection. */
public final class BedrockDressingRoomScreen extends VFPScreen {

    public static final Component TITLE = Component.translatable("screen.viafabricplus.bedrock_dressing_room");
    private static final ByteBuffer PNG_FILTER_NAME = MemoryUtil.memUTF8("PNG images");
    private static final ByteBuffer PNG_FILTER_PATTERN = MemoryUtil.memUTF8("png");
    private static final SDL_DialogFileFilter.Buffer PNG_FILTER = SDL_DialogFileFilter.calloc(1);
    private static final ByteBuffer PACK_FILTER_NAME = MemoryUtil.memUTF8("Bedrock skin packs");
    private static final ByteBuffer PACK_FILTER_PATTERN = MemoryUtil.memUTF8("mcpack;zip");
    private static final SDL_DialogFileFilter.Buffer PACK_FILTER = SDL_DialogFileFilter.calloc(1);
    private static final AtomicLong NEXT_DIALOG_ID = new AtomicLong();
    private static final Map<Long, FileDialogRequest> OPEN_DIALOGS = new ConcurrentHashMap<>();
    private static final SDL_DialogFileCallback FILE_DIALOG_CALLBACK = SDL_DialogFileCallback.create((dialogId, files, _) -> {
        final FileDialogRequest request = OPEN_DIALOGS.remove(dialogId);
        if (request == null) {
            return;
        }
        final String error = files == 0 ? SDLError.SDL_GetError() : null;
        final long firstFile = files == 0 ? 0 : MemoryUtil.memGetAddress(files);
        final String selected = firstFile == 0 ? null : MemoryUtil.memUTF8(firstFile);
        request.screen.minecraft.schedule(() -> request.screen.finishFileDialog(request.cape, request.pack, selected, error));
    });

    static {
        // SDL keeps the filter until the asynchronous file dialog callback completes.
        PNG_FILTER.get(0).name(PNG_FILTER_NAME).pattern(PNG_FILTER_PATTERN);
        PACK_FILTER.get(0).name(PACK_FILTER_NAME).pattern(PACK_FILTER_PATTERN);
    }

    private final BedrockAppearanceStore store = ViaFabricPlusBedrock.impl().appearances();
    private final String accountId = BedrockAppearanceStore.accountId(ViaFabricPlusBedrock.impl().account().get());
    private Appearance appearance;
    private Component status = Component.translatable("bedrock_dressing_room.viafabricplus.reconnect");
    private PlayerSkin previewSkin;
    private PlayerSkinWidget previewWidget;
    private Button customButton;
    private Button modelButton;
    private Button removeCapeButton;
    private BedrockPlayerSkins.Preview preview;
    private boolean filePickerOpen;
    private boolean packImportPending;
    private boolean accountCharacterRequested;
    private BedrockMinecoinWallet wallet;

    public BedrockDressingRoomScreen() {
        super(TITLE, true);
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
        final BedrockScreenLayout.Split split = BedrockScreenLayout.split(this.width, this.height, false, 220);
        final Button steve = this.choice(Selection.STEVE);
        final Button alex = this.choice(Selection.ALEX);
        this.customButton = this.choice(Selection.CUSTOM);
        this.customButton.setTooltip(Tooltip.create(Component.translatable("bedrock_dressing_room.viafabricplus.custom_hint")));
        this.modelButton = this.addRenderableWidget(Button.builder(Component.empty(), _ -> this.toggleModel()).build());
        final Button importSkin = this.addRenderableWidget(Button.builder(
            Component.translatable("bedrock_dressing_room.viafabricplus.import_skin"), _ -> this.chooseFile(false)).build());
        final Button importPack = this.addRenderableWidget(Button.builder(
            Component.translatable("bedrock_dressing_room.viafabricplus.import_pack"), _ -> this.choosePack()).build());
        final Button ownedPacks = this.addRenderableWidget(Button.builder(
            Component.translatable("bedrock_owned_skin_packs.viafabricplus.title"),
            _ -> new BedrockOwnedSkinPacksScreen(this).open(this)).build());
        ownedPacks.active = ViaFabricPlusBedrock.impl().account().get() != null;
        final Button savedSkins = this.addRenderableWidget(Button.builder(
            Component.translatable("bedrock_saved_skins.viafabricplus.title"), _ -> new BedrockSavedSkinsScreen(this).open(this)).build());
        final Button importCape = this.addRenderableWidget(Button.builder(
            Component.translatable("bedrock_dressing_room.viafabricplus.import_cape"), _ -> this.chooseFile(true)).build());
        this.removeCapeButton = this.addRenderableWidget(Button.builder(
            Component.translatable("bedrock_dressing_room.viafabricplus.remove_cape"), _ -> this.removeCape()).build());
        final Button characters = this.addRenderableWidget(Button.builder(
            Component.translatable("bedrock_dressing_room.viafabricplus.character_creator"),
            _ -> new BedrockCharacterSlotsScreen().open(this)).build());

        // Four groups: the worn skin, other skins, the cape, and the account character.
        final int x = split.contentX();
        final int width = split.contentWidth();
        final int rows = 6;
        final int groupGap = 6;
        final int blockHeight = rows * BedrockScreenLayout.ROW - BedrockScreenLayout.GAP + 3 * groupGap;
        int y = split.top() + Math.max(0, (split.height() - blockHeight) / 2);
        BedrockScreenLayout.row(x, y, width, steve, alex, this.customButton);
        BedrockScreenLayout.row(x, y += BedrockScreenLayout.ROW, width, this.modelButton);
        BedrockScreenLayout.row(x, y += BedrockScreenLayout.ROW + groupGap, width, importSkin, importPack);
        BedrockScreenLayout.row(x, y += BedrockScreenLayout.ROW, width, ownedPacks, savedSkins);
        BedrockScreenLayout.row(x, y += BedrockScreenLayout.ROW + groupGap, width, importCape, this.removeCapeButton);
        BedrockScreenLayout.row(x, y + BedrockScreenLayout.ROW + groupGap, width, characters);

        this.previewWidget = this.addRenderableWidget(new PlayerSkinWidget(split.previewWidth() - 8, split.height() - 20,
            this.minecraft.getEntityModels(), () -> this.previewSkin));
        this.previewWidget.setX(split.previewX() + 4);
        this.previewWidget.setY(split.top() + 4);
        this.previewWidget.setVisible(false);
        try {
            this.showAppearance(this.store.load(this.accountId));
            this.loadAccountCharacter();
        } catch (final IOException e) {
            ViaFabricPlusBedrock.impl().logger().warn("Could not load the selected Bedrock appearance", e);
            this.status = Component.translatable("bedrock_dressing_room.viafabricplus.load_failed");
        }
    }

    private Button choice(final Selection selection) {
        return this.addRenderableWidget(BedrockScreenLayout.selectable(Button.builder(
            Component.translatable("bedrock_dressing_room.viafabricplus." + selection.name().toLowerCase(Locale.ROOT)),
            _ -> this.select(selection)).build(), () -> this.appearance != null && this.appearance.selection() == selection));
    }

    private void loadAccountCharacter() {
        final var account = ViaFabricPlusBedrock.impl().account().get();
        if (this.accountCharacterRequested || account == null || this.store.hasSavedAppearance(this.accountId)) {
            return;
        }
        this.accountCharacterRequested = true;
        this.status = Component.translatable("bedrock_dressing_room.viafabricplus.loading_account");
        BedrockCharacterProfiles.loadActiveModel(account).whenComplete((character, error) -> this.minecraft.execute(() -> {
            if (ViaFabricPlusBedrock.impl().account().get() != account || this.store.hasSavedAppearance(this.accountId)) {
                return;
            }
            try {
                if (error != null) {
                    throw new IOException("Could not load the selected account character", error);
                }
                final var initialized = this.store.initializeAccountCharacter(this.accountId, character);
                if (initialized.isPresent() && this.minecraft.gui.screen() == this) {
                    this.applyAppearance(initialized.get());
                }
            } catch (final IOException e) {
                ViaFabricPlusBedrock.impl().logger().warn("Could not initialize the Dressing Room account character", e);
                if (this.minecraft.gui.screen() == this) {
                    this.status = Component.translatable("bedrock_dressing_room.viafabricplus.account_failed", reason(e));
                }
            }
        }));
    }

    /** The innermost message, which names what was missing rather than the wrapping task. */
    private static String reason(final Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
    }

    @Override
    public void renderTitle(final GuiGraphicsExtractor graphics) {
        BedrockScreenLayout.title(graphics, this.font, this.width, this.title);
    }

    @Override
    public void extractRenderState(final @NonNull GuiGraphicsExtractor graphics) {
        final BedrockScreenLayout.Split split = BedrockScreenLayout.split(this.width, this.height, false, 220);
        BedrockScreenLayout.panel(graphics, split.previewX(), split.top(), split.previewWidth(), split.height());
        super.extractRenderState(graphics);
        if (this.appearance != null) {
            final Component worn = Component.translatable("bedrock_dressing_room.viafabricplus."
                + this.appearance.selection().name().toLowerCase(Locale.ROOT));
            graphics.centeredText(this.font, BedrockScreenLayout.ellipsize(this.font, this.appearance.cape() == null ? worn
                    : Component.translatable("bedrock_dressing_room.viafabricplus.with_cape", worn), split.previewWidth() - 8),
                split.previewX() + split.previewWidth() / 2, split.bottom() - 13, BedrockScreenLayout.MUTED);
        }
        BedrockScreenLayout.status(graphics, this.font, this.width, this.height, false, this.status);
    }

    @Override
    public void onFilesDrop(final List<Path> paths) {
        if (paths.size() == 1) {
            this.importFile(paths.getFirst(), false);
        } else {
            this.status = Component.translatable("bedrock_dressing_room.viafabricplus.one_file");
        }
    }

    @Override
    public void removed() {
        this.releasePreview();
        super.removed();
    }

    private void select(final Selection selection) {
        try {
            this.applyAppearance(this.store.select(this.accountId, selection));
        } catch (final IOException e) {
            this.failed(e);
        }
    }

    private void toggleModel() {
        if (this.appearance == null || this.appearance.selection() != Selection.CUSTOM) {
            return;
        }
        try {
            this.applyAppearance(this.store.setSlim(this.accountId, !this.appearance.slim()));
        } catch (final IOException e) {
            this.failed(e);
        }
    }

    private void removeCape() {
        try {
            this.applyAppearance(this.store.removeCape(this.accountId));
        } catch (final IOException e) {
            this.failed(e);
        }
    }

    private void chooseFile(final boolean cape) {
        this.chooseFile(cape, false);
    }

    private void choosePack() {
        this.chooseFile(false, true);
    }

    private void chooseFile(final boolean cape, final boolean pack) {
        if (this.filePickerOpen) {
            return;
        }
        this.filePickerOpen = true;
        final long dialogId = NEXT_DIALOG_ID.incrementAndGet();
        OPEN_DIALOGS.put(dialogId, new FileDialogRequest(this, cape, pack));
        try {
            SDLDialog.SDL_ShowOpenFileDialog(FILE_DIALOG_CALLBACK, dialogId, this.minecraft.getWindow().handle(),
                pack ? PACK_FILTER : PNG_FILTER, (CharSequence) null, false);
        } catch (RuntimeException | LinkageError e) {
            OPEN_DIALOGS.remove(dialogId);
            this.filePickerOpen = false;
            this.failed(new IOException("Could not open the file picker", e));
        }
    }

    private void finishFileDialog(final boolean cape, final boolean pack, final String selected, final String error) {
        this.filePickerOpen = false;
        if (this.minecraft.gui.screen() != this) {
            return;
        }
        if (error != null) {
            this.failed(new IOException("Could not open the file picker: " + error));
        } else if (selected != null) {
            this.importFile(Path.of(selected), cape, pack);
        }
    }

    private void importFile(final Path path, final boolean cape) {
        final String filename = path.getFileName().toString().toLowerCase(Locale.ROOT);
        this.importFile(path, cape, !cape && (filename.endsWith(".mcpack") || filename.endsWith(".zip")));
    }

    private void importFile(final Path path, final boolean cape, final boolean pack) {
        try {
            if (pack) {
                if (this.packImportPending) {
                    return;
                }
                this.packImportPending = true;
                this.status = Component.translatable("bedrock_dressing_room.viafabricplus.loading_pack");
                ViaFabricPlusBedrock.impl().account().get();
                BedrockClassicAssets.load(path).whenComplete((loaded, error) -> this.minecraft.schedule(() -> {
                    this.packImportPending = false;
                    if (this.minecraft.gui.screen() != this
                        || !this.accountId.equals(BedrockAppearanceStore.accountId(ViaFabricPlusBedrock.impl().account().get()))) {
                        return;
                    }
                    if (error != null) {
                        final Throwable cause = error.getCause() == null ? error : error.getCause();
                        this.failed(cause instanceof IOException io ? io : new IOException("Could not load the skin pack", cause));
                    } else {
                        new BedrockClassicSkinPackScreen(this, loaded, null).open(this);
                    }
                }));
            } else {
                final Appearance imported = cape ? this.store.importCape(this.accountId, path) : this.store.importSkin(this.accountId, path);
                if (!cape) {
                    this.saveImportedSkin(path.getFileName().toString().replaceFirst("(?i)\\.png$", ""));
                }
                this.applyAppearance(imported);
            }
        } catch (final IOException e) {
            this.failed(e);
        }
    }

    void importSkinPackSkin(final BedrockClassicSkinPack pack, final BedrockClassicSkinPack.Skin skin) {
        try {
            final Appearance imported = this.store.importPackSkin(this.accountId, pack, skin, skin.slim());
            this.saveImportedSkin(skin.name());
            this.applyAppearance(imported);
        } catch (final IOException e) {
            this.failed(e);
        }
    }

    void wearSavedSkin(final String id) {
        try {
            this.applyAppearance(this.store.wearSavedSkin(this.accountId, id));
        } catch (final IOException e) {
            this.failed(e);
        }
    }

    /** A failed copy must not undo the import the player just made. */
    private void saveImportedSkin(final String name) {
        try {
            this.store.saveCustomSkin(this.accountId, name);
        } catch (final IOException e) {
            ViaFabricPlusBedrock.impl().logger().warn("Could not add the imported skin to saved skins", e);
        }
    }

    private void showAppearance(final Appearance appearance) throws IOException {
        this.appearance = appearance;
        this.releasePreview();
        this.preview = BedrockPlayerSkins.preview(appearance.skinData(""));
        this.previewSkin = this.preview.skin();
        this.previewWidget.setVisible(this.previewSkin != null);
        this.customButton.active = appearance.selection() == Selection.CUSTOM || this.store.hasCustomSkin(this.accountId);
        this.modelButton.active = appearance.selection() == Selection.CUSTOM && appearance.classicModel() == null;
        this.modelButton.setTooltip(this.modelButton.active ? null
            : Tooltip.create(Component.translatable("bedrock_dressing_room.viafabricplus.model_hint")));
        this.modelButton.setMessage(Component.translatable(appearance.effectiveSlim()
            ? "bedrock_dressing_room.viafabricplus.slim" : "bedrock_dressing_room.viafabricplus.wide"));
        this.removeCapeButton.active = appearance.cape() != null;
        this.status = Component.translatable("bedrock_dressing_room.viafabricplus.reconnect");
    }

    private void applyAppearance(final Appearance appearance) throws IOException {
        this.showAppearance(appearance);
        final CompletableFuture<Boolean> confirmation = BedrockSkinChange.request(appearance);
        if (confirmation != null) {
            this.status = Component.translatable("bedrock_dressing_room.viafabricplus.live_request");
            confirmation.whenComplete((confirmed, error) -> this.minecraft.execute(() -> {
                if (this.minecraft.gui.screen() == this && this.appearance == appearance) {
                    this.status = Component.translatable(error == null && confirmed
                        ? "bedrock_dressing_room.viafabricplus.live_confirmed"
                        : "bedrock_dressing_room.viafabricplus.live_unconfirmed");
                }
            }));
        }
    }

    private void releasePreview() {
        if (this.preview != null) {
            this.preview.close();
            this.preview = null;
        }
    }

    private void failed(final IOException e) {
        ViaFabricPlusBedrock.impl().logger().warn("Could not update the Bedrock appearance", e);
        this.status = Component.literal(e.getMessage());
    }

    private record FileDialogRequest(BedrockDressingRoomScreen screen, boolean cape, boolean pack) {
    }

}
