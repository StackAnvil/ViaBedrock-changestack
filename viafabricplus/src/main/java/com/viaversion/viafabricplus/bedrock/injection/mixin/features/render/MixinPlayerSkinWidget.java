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
import com.viaversion.viafabricplus.bedrock.render.BedrockPlayerSkins;
import com.viaversion.viafabricplus.bedrock.screen.BedrockPausePreview;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerSkinWidget;
import net.minecraft.client.model.Model;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PlayerSkinWidget.class)
public abstract class MixinPlayerSkinWidget {

    @WrapOperation(method = "extractWidgetRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;skin(Lnet/minecraft/client/model/Model$Simple;Lnet/minecraft/resources/Identifier;FFFFIIII)V"))
    private void bedrockPreviewModel(final GuiGraphicsExtractor graphics, final Model.Simple model,
                                    final Identifier texture, final float scale, float rotationX,
                                    float rotationY, final float pivotY, final int left, final int top,
                                    final int right, final int bottom, final Operation<Void> original) {
        final Model.Simple custom = BedrockPlayerSkins.previewModel(texture);
        if ((Object) this instanceof BedrockPausePreview preview) {
            rotationX = -10F;
            rotationY = preview.rotation();
        }
        original.call(graphics, custom == null ? model : custom, texture, scale, rotationX, rotationY, pivotY, left, top, right, bottom);
    }

}
