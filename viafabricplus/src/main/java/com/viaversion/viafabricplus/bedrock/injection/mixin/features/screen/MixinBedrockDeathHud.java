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

import com.viaversion.viafabricplus.bedrock.screen.death.BedrockDeathScreenView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The vanilla Bedrock HUD hides its boss health grid, chat items and subtitles with {@code (not #on_new_death_screen)}
 * while the death route is open. The hearts, hunger, experience and hotbar stay visible.
 */
@Mixin(Hud.class)
public abstract class MixinBedrockDeathHud {

    @Inject(method = "extractBossOverlay", at = @At("HEAD"), cancellable = true, require = 1)
    private void hideBossBars(final GuiGraphicsExtractor graphics, final CallbackInfo ci) {
        if (BedrockDeathScreenView.coversHud()) {
            ci.cancel();
        }
    }

    @Inject(method = "extractChat", at = @At("HEAD"), cancellable = true, require = 1)
    private void hideChat(final GuiGraphicsExtractor graphics, final CallbackInfo ci) {
        if (BedrockDeathScreenView.coversHud()) {
            ci.cancel();
        }
    }

    @Inject(method = "extractSubtitleOverlay", at = @At("HEAD"), cancellable = true, require = 1)
    private void hideSubtitles(final GuiGraphicsExtractor graphics, final boolean deferred, final CallbackInfo ci) {
        if (BedrockDeathScreenView.coversHud()) {
            ci.cancel();
        }
    }

}
