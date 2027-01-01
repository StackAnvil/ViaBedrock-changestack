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

import com.viaversion.viafabricplus.bedrock.features.realms.BedrockRealmsError;
import com.viaversion.viafabricplus.screen.base.VFPScreen;
import com.viaversion.viafabricplus.screen.base.list.VFPListEntry;
import com.viaversion.viafabricplus.screen.base.list.VFPTextEntry;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.Component;

import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NonNull;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** Keeps panel navigation mounted while its independent rows load. */
abstract class BedrockRealmPanelScreen extends VFPScreen {

    @Nullable
    private List<Row> rows;
    private boolean loading;
    private boolean failed;
    private boolean busy;
    private PanelList list;
    private final Button[] controls = new Button[3];
    private Button refresh;
    @Nullable
    private Control global;
    @Nullable
    private Button globalButton;

    BedrockRealmPanelScreen(final String title) {
        super(Component.literal(title), true);
    }

    protected abstract CompletableFuture<List<Row>> fetch();

    protected void global(final Control control) {
        this.global = control;
    }

    protected Row row(
            final String id, final String title, final String detail, final Control... controls) {
        return new Row(id, title, detail, List.of(controls));
    }

    @Override
    protected void init() {
        this.list = this.addRenderableWidget(new PanelList());
        for (int i = 0; i < this.controls.length; i++) {
            final int index = i;
            this.controls[i] = Button.builder(Component.empty(), _ -> this.activate(index)).build();
        }
        this.refresh = Button.builder(Component.literal("Refresh"), _ -> this.reload()).build();
        this.addFooter(this.controls[0], this.controls[1], this.controls[2], this.refresh);
        this.globalButton =
                this.global == null
                        ? null
                        : this.addRenderableWidget(
                                Button.builder(
                                                Component.literal(this.global.label()),
                                                _ -> {
                                                    if (!this.busy
                                                            && this.global != null
                                                            && this.global.enabled()) {
                                                        this.global.run().run();
                                                    }
                                                })
                                        .pos(this.width / 2 - 100, 56)
                                        .size(200, 20)
                                        .build());
        this.populate();
        super.init();
        if (this.rows == null && !this.loading && !this.failed) {
            this.reload();
        }
    }

    @Override
    public void tick() {
        super.tick();
        final Row selected = this.list.getFocused() instanceof Entry entry ? entry.row : null;
        for (int i = 0; i < this.controls.length; i++) {
            final Control control =
                    selected != null && selected.controls().size() > i
                            ? selected.controls().get(i)
                            : null;
            this.controls[i].setVisible(control != null);
            this.controls[i].active = control != null && control.enabled() && !this.busy;
            if (control != null) {
                this.controls[i].setMessage(Component.literal(control.label()));
            }
        }
        this.refresh.active = !this.loading && !this.busy;
        if (this.globalButton != null && this.global != null) {
            this.globalButton.active = this.global.enabled() && !this.busy;
            this.globalButton.setMessage(Component.literal(this.global.label()));
        }
    }

    @Override
    public void renderTitle(final GuiGraphicsExtractor graphics) {
        super.renderTitle(graphics);
        graphics.centeredText(this.font, this.title, this.width / 2, 32, -1);
    }

    protected final void reload() {
        if (this.loading || this.busy) {
            return;
        }
        this.loading = true;
        this.populate();
        final CompletableFuture<List<Row>> request;
        try {
            request = this.fetch();
        } catch (final RuntimeException error) {
            this.loading = false;
            this.failed = true;
            showToast(BedrockRealmsError.describe(error));
            this.populate();
            return;
        }
        request.whenComplete(
                (_, error) ->
                        Minecraft.getInstance()
                                .execute(
                                        () -> {
                                            this.loading = false;
                                            this.failed = error != null;
                                            if (error != null) {
                                                showToast(BedrockRealmsError.describe(error));
                                            } else {
                                                this.rows = this.rows;
                                            }
                                            this.populate();
                                        }));
    }

    protected final void mutate(
            final Supplier<CompletableFuture<?>> operation, final Runnable success) {
        if (this.busy) {
            return;
        }
        this.busy = true;
        try {
            operation
                    .get()
                    .whenComplete(
                            (_, error) ->
                                    Minecraft.getInstance()
                                            .execute(
                                                    () -> {
                                                        this.busy = false;
                                                        if (error != null) {
                                                            showToast(
                                                                    BedrockRealmsError.describe(
                                                                            error));
                                                        } else {
                                                            success.run();
                                                            this.reload();
                                                        }
                                                    }));
        } catch (final RuntimeException error) {
            this.busy = false;
            showToast(BedrockRealmsError.describe(error));
        }
    }

    protected final void confirm(
            final String title,
            final String description,
            final Supplier<CompletableFuture<?>> operation,
            final Runnable success) {
        this.minecraft.gui.setScreen(
                new ConfirmScreen(
                        confirmed -> {
                            this.minecraft.gui.setScreen(this);
                            if (confirmed) {
                                this.mutate(operation, success);
                            }
                        },
                        Component.literal(title),
                        Component.literal(description)));
    }

    private void activate(final int index) {
        if (this.busy
                || !(this.list.getFocused() instanceof Entry entry)
                || entry.row.controls().size() <= index) {
            return;
        }
        final Control control = entry.row.controls().get(index);
        if (control.enabled()) {
            control.run().run();
        }
    }

    private void populate() {
        if (this.list == null) {
            return;
        }
        final String selected = this.list.getFocused() instanceof Entry entry ? entry.row.id() : "";
        final double scroll = this.list.scrollAmount();
        this.list.clear();
        if (this.rows == null) {
            this.list.append(
                    new VFPTextEntry(
                            Component.literal(
                                    this.loading ? "Loading..." : "Select Refresh to retry.")));
        } else if (this.rows.isEmpty()) {
            this.list.append(new VFPTextEntry(Component.literal("No entries yet.")));
        } else {
            for (final Row row : this.rows) {
                final Entry entry = new Entry(row);
                this.list.append(entry);
                if (row.id().equals(selected)) {
                    this.list.setFocused(entry);
                }
            }
        }
        this.list.setScrollAmount(scroll);
    }

    record Control(String label, boolean enabled, Runnable run) {
    }

    record Row(String id, String title, String detail, List<Control> controls) {
    }

    private final class PanelList extends ActionList {
        PanelList() {
            super(
                    BedrockRealmPanelScreen.this.minecraft,
                    BedrockRealmPanelScreen.this.width,
                    BedrockRealmPanelScreen.this.height,
                    84,
                    FOOTER_HEIGHT,
                    40);
        }

        void clear() {
            this.clearEntries();
        }

        void append(final VFPListEntry entry) {
            this.addEntry(entry);
        }

        @Override
        public int getRowWidth() {
            return Math.min(600, this.width - 20);
        }

        @Override
        protected boolean activate(final VFPListEntry entry) {
            BedrockRealmPanelScreen.this.activate(0);
            return true;
        }
    }

    private final class Entry extends VFPListEntry {
        private final Row row;

        Entry(final Row row) {
            this.row = row;
        }

        @Override
        @NonNull
        public Component getNarration() {
            return Component.literal(this.row.title() + ": " + this.row.detail());
        }

        @Override
        public void mappedRender(
                final GuiGraphicsExtractor graphics, final int width, final int height) {
            graphics.text(
                    Minecraft.getInstance().font,
                    this.row.title(),
                    7,
                    5,
                    BedrockRealmPanelScreen.this.list.getFocused() == this ? ACCENT_COLOR : -1);
            graphics.text(
                    Minecraft.getInstance().font,
                    Minecraft.getInstance().font.plainSubstrByWidth(this.row.detail(), width - 14),
                    7,
                    19,
                    0xFFC9C9C9);
        }
    }

}
