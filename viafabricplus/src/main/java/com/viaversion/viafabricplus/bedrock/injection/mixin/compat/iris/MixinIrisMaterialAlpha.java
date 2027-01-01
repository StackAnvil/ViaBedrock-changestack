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
package com.viaversion.viafabricplus.bedrock.injection.mixin.compat.iris;

import org.spongepowered.asm.mixin.Shadow;
import com.mojang.renderpearl.backend.opengl.GlRenderPipeline;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.viaversion.viafabricplus.bedrock.render.compat.iris.BedrockIrisAlphaUniforms;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Both generated and pack shaders now bind through the RenderPearl GL pipeline.
@Mixin(GlRenderPipeline.class)
public abstract class MixinIrisMaterialAlpha {

    @Unique
    private BedrockIrisAlphaUniforms viaFabricPlusBedrock$sourceAlpha;

    @Shadow
    public abstract GlProgram program();

    @Inject(method = "bind", at = @At("RETURN"))
    private void viaFabricPlusBedrock$bindSourceAlpha(final CallbackInfo ci) {
        if (this.viaFabricPlusBedrock$sourceAlpha == null) {
            this.viaFabricPlusBedrock$sourceAlpha = new BedrockIrisAlphaUniforms(this.program().getProgramId());
        }
        this.viaFabricPlusBedrock$sourceAlpha.bind();
    }

}
