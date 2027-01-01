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

import net.pistonmaster.stackanvil.realms.BedrockRealmStories;
import com.viaversion.viafabricplus.bedrock.features.realms.BedrockRealmsError;
import com.viaversion.viafabricplus.bedrock.visual.BedrockImageCache;
import com.viaversion.viafabricplus.screen.base.VFPScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.network.chat.Component;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** Drafts are isolated by account and Realm and cleared only after a successful post. */
public final class BedrockRealmComposeScreen extends VFPScreen {

    private static final Map<DraftKey, Draft> DRAFTS = new HashMap<>();
    private final BedrockRealmStories stories;
    private final BedrockAuthManager account;
    private final DraftKey key;
    private final Runnable changed;
    private MultiLineEditBox text;
    private Button post;
    private boolean busy;
    private Path screenshot;

    public BedrockRealmComposeScreen(
            final long realmId,
            final BedrockRealmStories stories,
            final BedrockAuthManager account,
            final Runnable changed) {
        super(Component.literal("Add story"), true);
        this.stories = stories;
        this.account = account;
        this.key = new DraftKey(account, realmId);
        this.changed = changed;
        this.screenshot = DRAFTS.getOrDefault(this.key, new Draft("", null)).screenshot();
    }

    @Override
    protected void init() {
        final int width = Math.min(560, this.width - 24);
        final int inputTop = this.screenshot == null ? 80 : 144;
        this.text =
                this.addRenderableWidget(
                        MultiLineEditBox.builder()
                                .setX((this.width - width) / 2)
                                .setY(inputTop)
                                .setPlaceholder(Component.literal("Write a story..."))
                                .build(
                                        this.font,
                                        width,
                                        Math.max(40, this.height - inputTop - 85),
                                        Component.literal("Story")));
        this.text.setCharacterLimit(350);
        this.text.setLineLimit(10);
        this.text.setValue(DRAFTS.getOrDefault(this.key, new Draft("", null)).text());
        this.text.setValueListener(
                value -> {
                    this.remember(value);
                });
        this.post = Button.builder(Component.literal("Post story"), _ -> this.post()).build();
        this.addFooter(
                this.post,
                Button.builder(
                                Component.literal("Screenshot"),
                                _ -> {
                                    if (!this.busy) {
                                        new BedrockScreenshotGalleryScreen(
                                                        path -> {
                                                            this.screenshot = path;
                                                            this.remember(this.text.getValue());
                                                            this.rebuildWidgets();
                                                        })
                                                .open(this);
                                    }
                                })
                        .build(),
                Button.builder(
                                Component.literal("Remove screenshot"),
                                _ -> {
                                    if (!this.busy) {
                                        this.screenshot = null;
                                        this.remember(this.text.getValue());
                                        this.rebuildWidgets();
                                    }
                                })
                        .build(),
                Button.builder(
                                Component.literal("Discard draft"),
                                _ -> {
                                    if (!this.busy) {
                                        this.screenshot = null;
                                        this.text.setValue("");
                                        this.remember("");
                                        this.rebuildWidgets();
                                    }
                                })
                        .build());
        super.init();
    }

    @Override
    public void tick() {
        super.tick();
        this.post.active =
                !this.busy && (!this.text.getValue().isBlank() || this.screenshot != null);
        this.text.active = !this.busy;
    }

    @Override
    public void renderTitle(final GuiGraphicsExtractor graphics) {
        super.renderTitle(graphics);
        graphics.centeredText(this.font, this.title, this.width / 2, 32, -1);
        graphics.centeredText(
                this.font,
                Component.literal(
                        this.screenshot == null
                                ? "Up to 350 characters and 10 lines"
                                : "Screenshot: " + this.screenshot.getFileName()),
                this.width / 2,
                60,
                -1);
        if (this.screenshot != null) {
            BedrockImageCache.drawScreenshot(
                    graphics, this.screenshot, this.width / 2 - 56, 74, 112, 63, true);
        }
    }

    private void post() {
        final var profile = this.account.getXboxUserProfile().getCached();
        if (this.busy
                || profile == null
                || this.text.getValue().isBlank() && this.screenshot == null) {
            return;
        }
        this.busy = true;
        this.stories
                .post(profile.getId(), this.text.getValue(), this.screenshot)
                .whenComplete(
                        (_, error) ->
                                Minecraft.getInstance()
                                        .execute(
                                                () -> {
                                                    this.busy = false;
                                                    if (error != null) {
                                                        showToast(
                                                                BedrockRealmsError.describe(error));
                                                    } else {
                                                        DRAFTS.remove(this.key);
                                                        this.changed.run();
                                                        this.onClose();
                                                    }
                                                }));
    }

    private void remember(final String value) {
        if (value.isEmpty() && this.screenshot == null) {
            DRAFTS.remove(this.key);
        } else {
            DRAFTS.put(this.key, new Draft(value, this.screenshot));
        }
    }

    private record Draft(String text, Path screenshot) {
    }

    private record DraftKey(BedrockAuthManager account, long realmId) {
    }

}
