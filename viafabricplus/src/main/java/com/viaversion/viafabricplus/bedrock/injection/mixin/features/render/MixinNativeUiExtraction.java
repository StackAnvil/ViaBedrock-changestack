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

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiGraphics;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Gui.class)
public abstract class MixinNativeUiExtraction {

    @Shadow
    @Final
    private Minecraft minecraft;
    @Shadow
    @Final
    private GuiRenderState guiRenderState;

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target =
        "Lnet/minecraft/client/gui/screens/Screen;extractRenderStateWithTooltipAndSubtitles(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))
    private void nativeExtraction(final Screen screen, final GuiGraphicsExtractor graphics, final Operation<Void> original) {
        if (!(screen instanceof NativeUiScreen nativeScreen)) {
            original.call(screen, graphics);
            return;
        }
        final var viewport = nativeScreen.nativeViewport();
        final var window = this.minecraft.getWindow();
        // Preserve host pointer precision until conversion to native units.
        final double nativeX = viewport.pointerX(this.minecraft.mouseHandler.getScaledXPos(window));
        final double nativeY = viewport.pointerY(this.minecraft.mouseHandler.getScaledYPos(window));
        original.call(screen, new NativeUiGraphics(this.minecraft, this.guiRenderState, graphics, viewport, nativeX, nativeY));
    }

}
