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

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.viaversion.viafabricplus.bedrock.render.BedrockShaderEmission;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorRenderTypes;
import com.viaversion.viafabricplus.bedrock.render.BedrockGuiActorContext;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.util.LightCoordsUtil;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(SubmitNodeCollection.class)
public abstract class MixinBedrockActorSubmission {

    @WrapMethod(method = "submitModel")
    private <S> void retainNativeEmission(final Model<? super S> model, final S state, final PoseStack poses,
                                        final RenderType type, final int light, final int overlay,
                                        final int color, final UvMapping uv, final int outline,
                                        final Operation<Void> original) {
        if (BedrockGuiActorContext.inPicture()) {
            original.call(model, state, poses, BedrockActorRenderTypes.forGui(type), light, overlay, color, uv, outline);
            return;
        }
        for (final var pass : BedrockShaderEmission.passes(type)) {
            original.call(model, state, poses, pass.type(), pass.emission() ? LightCoordsUtil.FULL_BRIGHT : light,
                    pass.emission() ? OverlayTexture.NO_OVERLAY : overlay, pass.emission() ? -1 : color,
                    uv, pass.emission() ? 0 : outline);
        }
    }

}
