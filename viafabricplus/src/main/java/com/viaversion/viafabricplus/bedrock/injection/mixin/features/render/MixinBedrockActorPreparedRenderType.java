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
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockActorPreparedRenderType;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorTint;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorPattern;
import com.viaversion.viafabricplus.bedrock.render.BedrockShaderTint;
import com.viaversion.viafabricplus.bedrock.render.BedrockShaderPattern;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PreparedRenderType.class)
public abstract class MixinBedrockActorPreparedRenderType implements IBedrockActorPreparedRenderType {

    @Unique
    private GpuBufferSlice viaFabricPlusBedrock$glint;

    @Unique
    private GpuBufferSlice viaFabricPlusBedrock$tint;

    @Unique
    private BedrockActorTint viaFabricPlusBedrock$sampledTint;

    @Unique
    private GpuBufferSlice viaFabricPlusBedrock$pattern;

    @Unique
    private BedrockActorPattern viaFabricPlusBedrock$sampledPattern;

    @Override
    public void viaFabricPlusBedrock$pattern(final GpuBufferSlice slice, final BedrockActorPattern pattern) {
        this.viaFabricPlusBedrock$pattern = slice;
        this.viaFabricPlusBedrock$sampledPattern = pattern;
    }

    @Override
    public void viaFabricPlusBedrock$tint(final GpuBufferSlice slice, final BedrockActorTint tint) {
        this.viaFabricPlusBedrock$tint = slice;
        this.viaFabricPlusBedrock$sampledTint = tint;
    }

    @WrapMethod(method = "draw")
    private void viaFabricPlusBedrock$scopeTint(final StagedVertexBuffer.ExecuteInfo info, final RenderPass pass,
                                  final RenderPipeline pipeline, final Operation<Void> original) {
        BedrockShaderPattern.bind(this.viaFabricPlusBedrock$sampledPattern,
                () -> BedrockShaderTint.bind(this.viaFabricPlusBedrock$sampledTint, () -> original.call(info, pass, pipeline)));
    }

    @Override
    public void viaFabricPlusBedrock$glint(final GpuBufferSlice slice) {
        this.viaFabricPlusBedrock$glint = slice;
    }

    @Inject(method = "draw", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;bindDefaultUniforms(Lcom/mojang/renderpearl/api/commands/RenderPass;)V", shift = At.Shift.AFTER))
    private void viaFabricPlusBedrock$bindMaterialUniforms(final StagedVertexBuffer.ExecuteInfo info, final RenderPass pass,
                                  final RenderPipeline pipeline, final CallbackInfo ci) {
        if (this.viaFabricPlusBedrock$glint != null) {
            pass.setUniform("BedrockGlintInfo", this.viaFabricPlusBedrock$glint);
        }
        if (this.viaFabricPlusBedrock$tint != null) {
            pass.setUniform("BedrockTintInfo", this.viaFabricPlusBedrock$tint);
        }
        if (this.viaFabricPlusBedrock$pattern != null) {
            pass.setUniform("BedrockPatternInfo", this.viaFabricPlusBedrock$pattern);
        }
    }

}
