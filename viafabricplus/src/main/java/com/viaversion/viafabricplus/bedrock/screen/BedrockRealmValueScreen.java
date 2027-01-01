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

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.Component;

import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Predicate;

/** Shared native text and numeric editors retain their input across resize and failed requests. */
final class BedrockRealmValueScreen extends VFPScreen {

    private final Predicate<String> valid;
    private final Function<String, CompletableFuture<?>> save;
    private final Runnable saved;
    private final String hint;
    private final int limit;
    private String draft;
    private EditBox value;
    private Button submit;
    private boolean busy;
    private String confirmation;

    BedrockRealmValueScreen(
            final String title,
            final String initial,
            final String hint,
            final int limit,
            final Predicate<String> valid,
            final Function<String, CompletableFuture<?>> save,
            final Runnable saved) {
        super(Component.literal(title), true);
        this.draft = initial;
        this.hint = hint;
        this.limit = limit;
        this.valid = valid;
        this.save = save;
        this.saved = saved;
    }

    BedrockRealmValueScreen confirmation(final String message) {
        this.confirmation = message;
        return this;
    }

    @Override
    protected void init() {
        final int width = Math.min(400, this.width - 30);
        this.value =
                this.addRenderableWidget(
                        new SubmitEditBox(
                                this.font,
                                (this.width - width) / 2,
                                this.height / 2,
                                width,
                                20,
                                this.title,
                                this::save));
        this.value.setMaxLength(this.limit);
        this.value.setValue(this.draft);
        this.value.setResponder(text -> this.draft = text);
        this.submit = Button.builder(Component.literal("Save"), _ -> this.save()).build();
        this.addFooter(
                this.submit,
                Button.builder(Component.literal("Cancel"), _ -> this.onClose()).build());
        super.init();
    }

    @Override
    public void tick() {
        super.tick();
        this.submit.active = !this.busy && this.valid.test(this.draft);
        this.value.active = !this.busy;
    }

    @Override
    public void renderTitle(final GuiGraphicsExtractor graphics) {
        super.renderTitle(graphics);
        graphics.centeredText(this.font, this.title, this.width / 2, 32, -1);
        final var lines =
                this.font.split(Component.literal(this.hint), Math.min(400, this.width - 30));
        int y = this.height / 2 - 10 - lines.size() * this.font.lineHeight;
        for (final var line : lines) {
            graphics.centeredText(this.font, line, this.width / 2, y, -1);
            y += this.font.lineHeight;
        }
    }

    private void save() {
        if (this.busy || !this.valid.test(this.draft)) {
            return;
        }
        if (this.confirmation != null) {
            this.minecraft.gui.setScreen(
                    new ConfirmScreen(
                            confirmed -> {
                                this.minecraft.gui.setScreen(this);
                                if (confirmed) {
                                    this.submit();
                                }
                            },
                            this.title,
                            Component.literal(this.confirmation)));
        } else {
            this.submit();
        }
    }

    private void submit() {
        if (this.busy) {
            return;
        }
        this.busy = true;
        try {
            this.save
                    .apply(this.draft)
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
                                                            this.onClose();
                                                            this.saved.run();
                                                        }
                                                    }));
        } catch (final RuntimeException error) {
            this.busy = false;
            showToast(BedrockRealmsError.describe(error));
        }
    }

}
