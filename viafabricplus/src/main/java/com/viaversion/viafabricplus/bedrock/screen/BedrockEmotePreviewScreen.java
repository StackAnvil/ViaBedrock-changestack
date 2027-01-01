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
import com.viaversion.viafabricplus.bedrock.appearance.BedrockCharacterProfiles;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockEmotes;
import com.viaversion.viafabricplus.bedrock.render.BedrockPlayerSkins;
import com.viaversion.viafabricplus.screen.base.VFPScreen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerSkinWidget;
import net.minecraft.network.chat.Component;

import org.jspecify.annotations.NonNull;

import java.io.IOException;

/** Plays a catalog emote on the account's active character without changing its recipe. */
public final class BedrockEmotePreviewScreen extends VFPScreen {

    private final BedrockCharacterProfiles.WardrobeItem item;
    private BedrockPlayerSkins.Preview preview;
    private BedrockEmotes.Emote emote;
    private PlayerSkinWidget widget;
    private Button replay;
    private Button stop;
    private boolean requested;
    private boolean failed;
    private long generation;

    public BedrockEmotePreviewScreen(final BedrockCharacterProfiles.WardrobeItem item) {
        super(Component.literal(item.name()), true);
        this.item = item;
    }

    @Override
    protected void init() {
        super.init();
        this.widget =
                this.addRenderableWidget(
                        new PlayerSkinWidget(
                                180,
                                Math.max(60, this.height - 110),
                                this.minecraft.getEntityModels(),
                                () -> this.preview == null ? null : this.preview.skin()));
        this.widget.setX(this.width / 2 - 90);
        this.widget.setY(55);
        this.replay =
                Button.builder(
                                Component.translatable("bedrock_emote.viafabricplus.replay"),
                                _ -> this.play())
                        .build();
        this.stop =
                Button.builder(
                                Component.translatable("bedrock_emote.viafabricplus.stop"),
                                _ -> {
                                    if (this.preview != null) {
                                        this.preview.stop();
                                    }
                                })
                        .build();
        this.addFooter(this.replay, this.stop);
        this.updateControls();
        if (!this.requested) {
            this.load();
        }
    }

    private void load() {
        this.requested = true;
        final long generation = ++this.generation;
        final var account = ViaFabricPlusBedrock.impl().account().get();
        if (account == null) {
            this.failed = true;
            return;
        }
        BedrockEmotes.load(account, this.item)
                .whenComplete(
                        (_, error) ->
                                this.minecraft.execute(
                                        () -> {
                                            if (this.generation != generation
                                                    || this.minecraft.gui.screen() != this) {
                                                return;
                                            }
                                            if (error != null) {
                                                this.fail(error);
                                            } else {
                                                this.emote = this.emote;
                                            }
                                            this.play();
                                        }));
        BedrockCharacterProfiles.loadActiveModel(account)
                .whenComplete(
                        (character, error) ->
                                this.minecraft.execute(
                                        () -> {
                                            if (this.generation != generation
                                                    || this.minecraft.gui.screen() != this) {
                                                return;
                                            }
                                            try {
                                                if (error != null) {
                                                    this.fail(error);
                                                } else {
                                                    this.preview =
                                                            BedrockPlayerSkins.preview(
                                                                    character.skinData());
                                                }
                                            } catch (final IOException e) {
                                                this.fail(e);
                                            }
                                            this.play();
                                        }));
    }

    private void fail(final Throwable error) {
        this.failed = true;
        ViaFabricPlusBedrock.impl()
                .logger()
                .warn("Could not prepare the Bedrock emote preview", error);
    }

    private void play() {
        if (this.preview != null && this.emote != null) {
            this.preview.play(this.emote.animation());
        }
        this.updateControls();
    }

    private void updateControls() {
        this.widget.setVisible(this.preview != null);
        this.replay.active = this.preview != null && this.emote != null;
        this.stop.active = this.replay.active;
    }

    @Override
    public void renderTitle(final GuiGraphicsExtractor graphics) {
        super.renderTitle(graphics);
        graphics.centeredText(this.font, this.title, this.width / 2, 32, -1);
    }

    @Override
    public void extractRenderState(
            final @NonNull GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        if (this.failed || this.preview == null || this.emote == null) {
            graphics.centeredText(
                    this.font,
                    Component.translatable(
                            this.failed
                                    ? "bedrock_emote.viafabricplus.failed"
                                    : "bedrock_emote.viafabricplus.loading"),
                    this.width / 2,
                    this.height - 52,
                    ACCENT_COLOR);
        }
    }

    @Override
    public void removed() {
        this.generation++;
        this.requested = false;
        this.emote = null;
        if (this.preview != null) {
            this.preview.close();
            this.preview = null;
        }
        super.removed();
    }

}
