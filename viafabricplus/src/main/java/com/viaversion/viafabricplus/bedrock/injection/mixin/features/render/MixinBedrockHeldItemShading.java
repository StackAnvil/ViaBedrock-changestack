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

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.viaversion.viafabricplus.bedrock.render.BedrockHeldItemShading;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Draws held items through the native actor shading and item glint; see {@link BedrockHeldItemShading}. */
@Mixin(ItemFeatureRenderer.class)
public abstract class MixinBedrockHeldItemShading {

    @ModifyExpressionValue(method = "prepareMainSubmit", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/resources/model/geometry/BakedQuad$MaterialInfo;itemRenderType()Lnet/minecraft/client/renderer/rendertype/RenderType;"),
        require = 1)
    private RenderType shadeHeldItemLikeNative(final RenderType type, @Local(argsOnly = true) final ItemFeatureRenderer.Submit submit) {
        return BedrockHeldItemShading.renderType(type, submit.displayContext());
    }

    @ModifyExpressionValue(method = "prepareMainSubmit", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/resources/model/geometry/BakedQuad$MaterialInfo;itemGlintRenderType()Lnet/minecraft/client/renderer/rendertype/RenderType;"),
        require = 1)
    private RenderType glintHeldItemLikeNative(final RenderType type, @Local(argsOnly = true) final ItemFeatureRenderer.Submit submit,
                                               @Local final BakedQuad.MaterialInfo material) {
        return BedrockHeldItemShading.glintRenderType(type, submit.displayContext(), material.sprite());
    }

}
