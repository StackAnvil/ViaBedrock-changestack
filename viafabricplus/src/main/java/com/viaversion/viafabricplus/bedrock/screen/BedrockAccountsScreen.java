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
import com.viaversion.viafabricplus.bedrock.features.global.BedrockAccount;
import com.viaversion.viafabricplus.bedrock.render.BedrockPlayerSkins;
import com.viaversion.viafabricplus.screen.base.VFPScreen;
import java.io.IOException;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerSkinWidget;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.Component;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;
import org.jspecify.annotations.NonNull;

public final class BedrockAccountsScreen extends VFPScreen {

    private final BedrockAccount accounts = ViaFabricPlusBedrock.impl().account();
    private BedrockAuthManager selected;
    private BedrockPlayerSkins.Preview preview;
    private PlayerSkinWidget widget;
    private Button use;
    private Component status;

    public BedrockAccountsScreen() {
        super(label("title"), true);
    }

    private static Component label(final String key, final Object... args) {
        return Component.translatable("bedrock_accounts.viafabricplus." + key, args);
    }

    private static String name(final BedrockAuthManager account) {
        return account.getMinecraftMultiplayerToken().getCached().getDisplayName();
    }

    @Override
    protected void init() {
        super.init();
        final var split = BedrockScreenLayout.split(this.width, this.height, true, 280);
        final var entries = this.accounts.accounts();
        final var list = this.addRenderableWidget(new BedrockSkinList(this.minecraft, split.contentX(), split.top(),
            split.contentWidth(), split.height(), index -> this.select(entries.get(index)), _ -> this.activate()));
        final var active = this.accounts.get();
        final int index = active == null ? 0 : entries.indexOf(active);
        list.show(entries.stream().map(account -> new BedrockSkinList.Entry(Component.literal(name(account)),
            label(account == active ? "active" : "saved"))).toList(), index);
        list.setVisible(!entries.isEmpty());
        this.widget = this.addRenderableWidget(new PlayerSkinWidget(split.previewWidth() - 8, split.height() - 8,
            this.minecraft.getEntityModels(), () -> this.preview == null ? null : this.preview.skin()));
        this.widget.setX(split.previewX() + 4);
        this.widget.setY(split.top() + 4);
        this.use = Button.builder(label("use"), _ -> this.activate()).build();
        final var add = Button.builder(label("add"), _ -> this.accounts.login()).build();
        final var remove = Button.builder(label("remove"), _ -> this.removeSelected()).build();
        final var servers = Button.builder(label("servers"), _ -> new Servers(this.selected).open(this)).build();
        add.active = this.accounts.canChange();
        remove.active = servers.active = add.active && !entries.isEmpty();
        this.addFooter(this.use, add, servers, remove);
        this.select(entries.isEmpty() ? null : entries.get(index));
    }

    private void select(final BedrockAuthManager account) {
        this.releasePreview();
        this.selected = account;
        this.use.active = this.accounts.canChange() && account != null && account != this.accounts.get();
        this.status = !this.accounts.loaded() ? label("failed") : !this.accounts.canChange() ? label("locked")
            : account == null ? label("empty") : null;
        if (account != null) {
            try {
                final var appearance = ViaFabricPlusBedrock.impl().appearances().load(BedrockAppearanceStore.accountId(account));
                this.preview = BedrockPlayerSkins.preview(appearance.skinData(""));
            } catch (final IOException _) {
                if (this.status == null) {
                    this.status = label("no_preview");
                }
            }
        }
        this.widget.setVisible(this.preview != null && this.preview.skin() != null);
    }

    private void activate() {
        if (!this.use.active) {
            return;
        }
        this.accounts.select(this.selected);
        this.rebuildWidgets();
    }

    private void removeSelected() {
        final var account = this.selected;
        this.minecraft.gui.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
                this.accounts.remove(account);
            }
            this.minecraft.gui.setScreen(this);
        }, label("forget", name(account)), label("confirm")));
    }

    @Override
    public void renderTitle(final GuiGraphicsExtractor graphics) {
        BedrockScreenLayout.title(graphics, this.font, this.width, this.title);
    }

    @Override
    public void extractRenderState(final @NonNull GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        if (this.selected == null && this.status != null) {
            final int width = Math.min(260, this.width - 32);
            graphics.textWithWordWrap(this.font, this.status, (this.width - width) / 2, this.height / 2 - 10, width, -1);
        } else {
            BedrockScreenLayout.status(graphics, this.font, this.width, this.height, true, this.status);
        }
    }

    @Override
    public void removed() {
        this.releasePreview();
        super.removed();
    }

    private void releasePreview() {
        if (this.preview != null) {
            this.preview.close();
        }
        this.preview = null;
    }

    private static final class Servers extends VFPScreen {
        private final BedrockAccount accounts = ViaFabricPlusBedrock.impl().account();
        private final BedrockAuthManager target;
        private SubmitEditBox address;
        private Button assign;
        private Button clear;

        Servers(final BedrockAuthManager target) {
            super(label("for", name(target)), true);
            this.target = target;
        }

        @Override
        protected void init() {
            super.init();
            final int width = Math.min(340, this.width - 24);
            final int left = (this.width - width) / 2;
            this.address = this.addRenderableWidget(new SubmitEditBox(this.font, left, 34, width, 20, label("address"), () -> this.save(false)));
            this.address.setMaxLength(260);
            this.address.setHint(label("address"));
            final List<String> keys = this.accounts.servers();
            final var list = this.addRenderableWidget(new BedrockSkinList(this.minecraft, left, 60, width,
                BedrockScreenLayout.contentBottom(this.height, true) - 60, index -> this.address.setValue(keys.get(index)), _ -> {
                }));
            list.show(keys.stream().map(key -> new BedrockSkinList.Entry(Component.literal(key),
                Component.literal(name(this.accounts.forServer(key))))).toList(), -1);
            this.assign = Button.builder(label("assign"), _ -> this.save(false)).build();
            this.clear = Button.builder(label("clear"), _ -> this.save(true)).build();
            this.addFooter(this.assign, this.clear);
            this.address.setResponder(this::update);
            this.update("");
            this.setInitialFocus(this.address);
        }

        private void update(final String input) {
            final String key = this.accounts.serverKey(input);
            final var current = key == null ? null : this.accounts.forServer(key);
            this.assign.active = key != null && current != this.target;
            this.clear.active = current != null;
        }

        private void save(final boolean remove) {
            final String key = this.accounts.serverKey(this.address.getValue());
            if (key == null) {
                return;
            }
            this.accounts.bind(key, remove ? null : this.target);
            this.rebuildWidgets();
        }

        @Override
        public void renderTitle(final GuiGraphicsExtractor graphics) {
            BedrockScreenLayout.title(graphics, this.font, this.width, this.title);
        }

        @Override
        public void extractRenderState(final @NonNull GuiGraphicsExtractor graphics) {
            super.extractRenderState(graphics);
            BedrockScreenLayout.status(graphics, this.font, this.width, this.height, true, label("hint", name(this.target)));
        }
    }

}
