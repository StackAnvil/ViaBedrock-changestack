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
package com.viaversion.viafabricplus.bedrock.resourcepack;

import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.raphimc.viabedrock.protocol.provider.ResourcePackDownloadProvider.Choice;
import net.raphimc.viabedrock.protocol.provider.ResourcePackDownloadProvider.Offer;
import org.jspecify.annotations.Nullable;

/** Asks which server packs to download while the connection waits, then returns to the connecting screen. */
public final class BedrockResourcePackPromptScreen extends ConfirmScreen {

    private static final int BUTTON_WIDTH = 260;

    private final BedrockResourcePackPrompt prompt;
    private final Offer offer;
    @Nullable
    private final Screen previous;
    private final CompletableFuture<Choice> choice;

    private BedrockResourcePackPromptScreen(final BedrockResourcePackPrompt prompt, final Offer offer, final @Nullable Screen previous,
                                            final CompletableFuture<Choice> choice) {
        super(_ -> {
        }, Component.translatable("bedrock_resource_packs.viafabricplus.title"), message(prompt, offer));
        this.prompt = prompt;
        this.offer = offer;
        this.previous = previous;
        this.choice = choice;
    }

    private static Component message(final BedrockResourcePackPrompt prompt, final Offer offer) {
        final var message = Component.translatable(prompt.messageKey());
        // The Java renderer cannot apply Bedrock ray-tracing materials.
        final String warning = BedrockResourcePackPrompt.rayTracingWarningKey(offer);
        return warning == null ? message : message.append("\n\n").append(Component.translatable(warning));
    }

    /** Must run on the client thread. */
    public static void open(final Offer offer, final CompletableFuture<Choice> choice) {
        final Minecraft minecraft = Minecraft.getInstance();
        minecraft.gui.setScreen(new BedrockResourcePackPromptScreen(BedrockResourcePackPrompt.of(offer), offer, minecraft.gui.screen(), choice));
    }

    @Override
    protected void addButtons(final LinearLayout layout) {
        final LinearLayout buttons = layout.addChild(LinearLayout.vertical().spacing(4));
        for (final Choice button : this.prompt.buttons()) {
            buttons.addChild(Button.builder(this.label(button), _ -> this.choose(button)).width(BUTTON_WIDTH).build());
        }
    }

    private Component label(final Choice button) {
        return switch (button) {
            case DOWNLOAD_ALL -> Component.translatable("bedrock_resource_packs.viafabricplus.download_everything",
                    BedrockResourcePackPrompt.formatSize(this.offer.size()));
            case DOWNLOAD_REQUIRED -> Component.translatable("bedrock_resource_packs.viafabricplus.download_required",
                    BedrockResourcePackPrompt.formatSize(this.offer.requiredSize()));
            case DOWNLOAD_NONE -> Component.translatable("bedrock_resource_packs.viafabricplus.join");
            case LEAVE -> Component.translatable("bedrock_resource_packs.viafabricplus.leave");
        };
    }

    private void choose(final Choice button) {
        // A disconnect can replace this screen first. Only restore the connecting screen over this prompt.
        if (this.minecraft.gui.screen() == this) {
            this.minecraft.gui.setScreen(this.previous);
        }
        this.choice.complete(button);
    }

    @Override
    public boolean keyPressed(final KeyEvent event) {
        // The Bedrock dialog only closes through its buttons. ConfirmScreen would treat Escape as a refusal.
        return event.isEscape() || super.keyPressed(event);
    }

}
