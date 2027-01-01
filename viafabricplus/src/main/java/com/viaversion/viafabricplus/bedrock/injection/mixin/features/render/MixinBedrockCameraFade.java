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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.render;

import com.viaversion.viafabricplus.bedrock.camera.BedrockCameraFade;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public abstract class MixinBedrockCameraFade {

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void fadeHiddenHud(final GuiGraphicsExtractor graphics, final CallbackInfo ci) {
        if (((Hud) (Object) this).isHidden()) {
            BedrockCameraFade.extract(graphics);
        }
    }

    // Fade the world and inverted crosshair together, leaving the hotbar and chat above the fade.
    @Inject(method = "extractRenderState", at = @At(value = "INVOKE", ordinal = 0, shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;nextStratum()V"))
    private void extractCameraFade(final GuiGraphicsExtractor graphics, final CallbackInfo ci) {
        BedrockCameraFade.extract(graphics);
    }

}
