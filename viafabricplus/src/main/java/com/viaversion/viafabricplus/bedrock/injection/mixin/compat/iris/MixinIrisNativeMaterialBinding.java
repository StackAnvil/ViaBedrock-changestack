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

import it.unimi.dsi.fastutil.ints.Int2ReferenceMap;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.backend.opengl.Uniform;
import com.viaversion.viafabricplus.bedrock.render.compat.iris.BedrockIrisSamplers;
import com.viaversion.viafabricplus.bedrock.render.compat.iris.BedrockIrisGlint;
import java.util.List;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GlProgram.class, priority = 900, remap = false)
public abstract class MixinIrisNativeMaterialBinding {

    @Shadow
    @Final
    private Int2ReferenceMap<Uniform> uniforms;

    @Unique
    private int viaFabricPlusBedrock$glintBinding = -1;

    @Inject(method = "iris$setupBindings", at = @At("RETURN"))
    private void viaFabricPlusBedrock$nativeMaterial(final List<BindGroupLayout.UniformDescription> descriptions, final int pushConstants,
                              final CallbackInfo ci) {
        for (int index = 0; index < descriptions.size(); index++) {
            final Integer unit = BedrockIrisSamplers.EXTERNAL.get(descriptions.get(index).name());
            if (unit != null) {
                this.uniforms.put(index, new Uniform.Sampler(unit));
            }
            if (descriptions.get(index).name().equals(BedrockIrisGlint.UNIFORM)) {
                if (this.viaFabricPlusBedrock$glintBinding == -1) {
                    this.viaFabricPlusBedrock$glintBinding = BedrockIrisGlint.bindUniform(((GlProgram) (Object) this).getProgramId());
                    if (this.viaFabricPlusBedrock$glintBinding < 0) {
                        this.viaFabricPlusBedrock$glintBinding = -2;
                    }
                }
                if (this.viaFabricPlusBedrock$glintBinding >= 0) {
                    this.uniforms.put(index, new Uniform.Ubo(this.viaFabricPlusBedrock$glintBinding));
                }
            }
        }
    }

}
