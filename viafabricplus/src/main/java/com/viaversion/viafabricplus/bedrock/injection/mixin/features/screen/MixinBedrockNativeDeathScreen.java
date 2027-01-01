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

import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import com.mojang.blaze3d.platform.InputConstants;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.screen.death.BedrockDeathScreenView;
import com.viaversion.viafabricplus.bedrock.screen.death.BedrockDeathScreenViewHolder;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Draws the Java death screen as the native OreUI route on Bedrock connections; the Java screen keeps its state. */
@Mixin(DeathScreen.class)
public abstract class MixinBedrockNativeDeathScreen extends Screen implements BedrockDeathScreenViewHolder {

    @Unique
    private BedrockDeathScreenView bedrockView;
    @Unique
    private boolean bedrockViewUnavailable;

    protected MixinBedrockNativeDeathScreen(final Component title) {
        super(title);
    }

    @Unique
    private BedrockDeathScreenView bedrockView() {
        if (!BedrockInputPermissions.isBedrockConnection() || !FeelFeature.NATIVE_DEATH_SCREEN.enabled() || this.bedrockViewUnavailable) {
            return null;
        }
        if (this.bedrockView == null) {
            this.bedrockView = BedrockDeathScreenView.create((DeathScreen) (Object) this);
            this.bedrockViewUnavailable = this.bedrockView == null;
        }
        return this.bedrockView;
    }

    @Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
    private void drawNativeBackground(final GuiGraphicsExtractor graphics, final CallbackInfo ci) {
        final var view = this.bedrockView();
        if (view == null) {
            return;
        }
        view.drawBackground(graphics);
        ci.cancel();
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void drawNativeRoute(final GuiGraphicsExtractor graphics, final CallbackInfo ci) {
        final var view = this.bedrockView();
        if (view == null) {
            return;
        }
        view.draw(graphics, graphics.mouseX(), graphics.mouseY());
        ci.cancel();
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void pressNativeButton(final MouseButtonEvent event, final boolean doubleClick, final CallbackInfoReturnable<Boolean> cir) {
        final var view = this.bedrockView();
        if (view != null && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            cir.setReturnValue(view.mouseClicked(event));
        }
    }

    @Override
    public boolean mouseReleased(final MouseButtonEvent event) {
        final var view = this.bedrockView();
        if (view != null && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            return view.mouseReleased(event);
        }
        return super.mouseReleased(event);
    }

    /** The game menu or a respawn replaces the screen. A retained screen resumes from the background stage. */
    @Override
    public void viaFabricPlusBedrock$hideView() {
        if (this.bedrockView != null) {
            this.bedrockView.hidden();
        }
    }

}
