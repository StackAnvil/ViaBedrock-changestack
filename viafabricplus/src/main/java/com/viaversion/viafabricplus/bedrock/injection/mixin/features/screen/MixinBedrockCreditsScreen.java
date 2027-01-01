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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.viaversion.viafabricplus.bedrock.screen.ui.BedrockCreditsVignette;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiImages;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiViewport;
import com.viaversion.viafabricplus.injection.access.core.IConnection;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.WinScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Locale;

@Mixin(WinScreen.class)
public abstract class MixinBedrockCreditsScreen extends Screen {

    @Unique
    private static final String BEDROCK_DIRT = JsonUiProgram.textureId("textures/ui/bg32.png");
    @Unique
    private static final long BEDROCK_FADE_NANOS = 3_000_000_000L;

    @Unique
    private Button bedrockSkip;
    @Unique
    private NativeUiImages bedrockBackground;
    @Unique
    private long bedrockStart;
    @Unique
    private long bedrockSkipUntil;
    @Unique
    private long bedrockFadeOutStart;

    protected MixinBedrockCreditsScreen(final Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("RETURN"))
    private void addBedrockSkipButton(final CallbackInfo ci) {
        this.bedrockSkip = null;
        final var listener = this.minecraft.getConnection();
        if (listener == null || !(listener.getConnection() instanceof IConnection connection)) {
            return;
        }
        final var user = connection.viaFabricPlus$getUserConnection();
        if (user == null) {
            return;
        }
        final var entities = user.get(EntityTracker.class);
        final var player = entities == null ? null : entities.getClientPlayer();
        if (player == null || !player.showingCredits()) {
            return;
        }

        final var packs = user.get(ResourcePackStorage.class);
        if (packs == null) {
            return;
        }
        if (this.bedrockBackground == null) {
            this.bedrockBackground = new NativeUiImages();
            this.bedrockStart = System.nanoTime();
        }
        final String locale = Locale.forLanguageTag(this.minecraft.options.languageCode.replace('_', '-')).toString();
        final var label = Component.literal(packs.resources().language(locale).translate("credits.skip"));
        final int width = Math.min(this.width - 8, this.font.width(label) + 12);
        this.bedrockSkip = this.addWidget(Button.builder(label, _ -> this.onClose())
                .bounds(this.width - width - 4, this.height - 24, width, 20).build());
        this.bedrockSkip.setVisible(this.bedrockSkipShown());
    }

    @Unique
    private boolean bedrockSkipShown() {
        return this.bedrockSkipUntil != 0 && this.bedrockSkipUntil - System.nanoTime() > 0;
    }

    @Unique
    private void revealBedrockSkip() {
        this.bedrockSkipUntil = System.nanoTime() + 5_000_000_000L;
        this.bedrockSkip.setVisible(true);
    }

    @Override
    public boolean mouseClicked(final MouseButtonEvent event, final boolean doubleClick) {
        if (this.bedrockSkip != null && event.button() == InputConstants.MOUSE_BUTTON_LEFT && !this.bedrockSkipShown()) {
            this.revealBedrockSkip();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void showBedrockSkip(final KeyEvent event, final CallbackInfoReturnable<Boolean> cir) {
        if (this.bedrockSkip != null && (event.isEscape() || event.isConfirmation()) && !this.bedrockSkipShown()) {
            this.revealBedrockSkip();
            cir.setReturnValue(true);
        }
    }

    // Only natural completion goes through scroll_end. Skip still uses WinScreen.onClose directly.
    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/WinScreen;respawn()V"), cancellable = true)
    private void startBedrockFadeOut(final CallbackInfo ci) {
        if (this.bedrockSkip == null) {
            return;
        }
        this.bedrockFadeOutStart = System.nanoTime();
        ci.cancel();
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void finishBedrockFadeOut(final CallbackInfo ci) {
        if (this.bedrockFadeOutStart == 0) {
            return;
        }
        ci.cancel();
        if (System.nanoTime() - this.bedrockFadeOutStart >= BEDROCK_FADE_NANOS) {
            this.onClose();
        }
    }

    @Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
    private void drawBedrockBackground(final GuiGraphicsExtractor graphics, final CallbackInfo ci) {
        if (this.bedrockSkip == null) {
            return;
        }
        final var image = this.bedrockBackground.optionalImage(BEDROCK_DIRT);
        if (image == null) {
            return;
        }
        // The credits background is twenty screens tall and scrolls a quarter of its height in 503 seconds.
        final float seconds = (System.nanoTime() - this.bedrockStart) / 1_000_000_000F;
        final int tile = Math.max(1, Math.round(64 * NativeUiViewport.current().renderScale()));
        final int offset = Math.round(this.height * 5 * Math.min(1, seconds / 503)) % tile;
        for (int y = -offset; y < this.height; y += tile) {
            for (int x = 0; x < this.width; x += tile) {
                graphics.innerBlit(GuiPipeline.TEXTURED, image.id(), x, x + tile, y, y + tile, 0, 1, 0, 1, -1);
            }
        }
        ci.cancel();
    }

    @Inject(method = "extractVignette", at = @At("HEAD"), cancellable = true)
    private void drawBedrockVignette(final GuiGraphicsExtractor graphics, final CallbackInfo ci) {
        if (this.bedrockSkip == null) {
            return;
        }
        final float fade = 1 - (System.nanoTime() - this.bedrockStart) / (float) BEDROCK_FADE_NANOS;
        if (fade > 0) {
            graphics.fill(0, 0, this.width, this.height, Math.round(fade * 255) << 24);
        }
        BedrockCreditsVignette.draw(graphics, this.width, this.height);
        ci.cancel();
    }

    @Inject(method = "removed", at = @At("HEAD"))
    private void releaseBedrockBackground(final CallbackInfo ci) {
        if (this.bedrockBackground != null) {
            this.bedrockBackground.close();
            this.bedrockBackground = null;
            this.bedrockSkipUntil = 0;
            this.bedrockFadeOutStart = 0;
        }
    }

    // WinScreen draws its vignette after ordinary widgets.
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void drawBedrockSkipButton(final GuiGraphicsExtractor graphics, final CallbackInfo ci) {
        if (this.bedrockSkip == null) {
            return;
        }
        if (this.bedrockFadeOutStart != 0) {
            final float progress = Math.clamp((System.nanoTime() - this.bedrockFadeOutStart) / (float) BEDROCK_FADE_NANOS, 0F, 1F);
            graphics.fill(0, 0, this.width, this.height, Math.round(progress * 255) << 24);
        }
        if (!this.bedrockSkipShown()) {
            if (this.getFocused() == this.bedrockSkip) {
                this.setFocused(null);
            }
            this.bedrockSkip.setVisible(false);
            return;
        }
        this.bedrockSkip.extractRenderState(graphics);
    }

}
