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
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockActorDynamicData;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockActorPreparedRenderType;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockActorRenderType;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorGlint;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorTint;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorPattern;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorUvTransform;
import net.minecraft.client.renderer.DynamicGpuData;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RenderType.class)
public abstract class MixinBedrockActorRenderType implements IBedrockActorRenderType {

    @Unique
    private float viaFabricPlusBedrock$multiplier = 1F;

    @Unique
    private BedrockActorUvTransform viaFabricPlusBedrock$uv = BedrockActorUvTransform.IDENTITY;

    @Unique
    private BedrockActorGlint viaFabricPlusBedrock$glint;

    @Unique
    private BedrockActorTint viaFabricPlusBedrock$tint;

    @Unique
    private BedrockActorPattern viaFabricPlusBedrock$pattern;

    @Override
    public void viaFabricPlusBedrock$pattern(final BedrockActorPattern pattern) {
        this.viaFabricPlusBedrock$pattern = pattern;
    }

    @Override
    public void viaFabricPlusBedrock$tint(final BedrockActorTint tint) {
        this.viaFabricPlusBedrock$tint = tint;
    }

    @Override
    public void viaFabricPlusBedrock$glint(final BedrockActorGlint glint) {
        this.viaFabricPlusBedrock$glint = glint;
    }

    @Inject(method = "prepare", at = @At("RETURN"))
    private void viaFabricPlusBedrock$prepareMaterialUniforms(final CallbackInfoReturnable<PreparedRenderType> cir) {
        if (this.viaFabricPlusBedrock$pattern != null) {
            final var slice = ((IBedrockActorDynamicData) RenderSystem.getDynamicUniforms()).viaFabricPlusBedrock$writePattern(this.viaFabricPlusBedrock$pattern);
            ((IBedrockActorPreparedRenderType) (Object) cir.getReturnValue()).viaFabricPlusBedrock$pattern(slice, this.viaFabricPlusBedrock$pattern);
        }
        if (this.viaFabricPlusBedrock$tint != null) {
            final var slice = ((IBedrockActorDynamicData) RenderSystem.getDynamicUniforms()).viaFabricPlusBedrock$writeTint(this.viaFabricPlusBedrock$tint);
            ((IBedrockActorPreparedRenderType) (Object) cir.getReturnValue()).viaFabricPlusBedrock$tint(slice, this.viaFabricPlusBedrock$tint);
        }
        if (this.viaFabricPlusBedrock$glint != null) {
            final var slice = ((IBedrockActorDynamicData) RenderSystem.getDynamicUniforms()).viaFabricPlusBedrock$writeGlint(this.viaFabricPlusBedrock$glint);
            ((IBedrockActorPreparedRenderType) (Object) cir.getReturnValue()).viaFabricPlusBedrock$glint(slice);
        }
    }

    @Override
    public void viaFabricPlusBedrock$uvTransform(final BedrockActorUvTransform transform) {
        this.viaFabricPlusBedrock$uv = transform;
    }

    @Override
    public void viaFabricPlusBedrock$lightColorMultiplier(final float multiplier) {
        this.viaFabricPlusBedrock$multiplier = multiplier;
    }

    @WrapOperation(method = "writeDynamicTransforms", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/DynamicGpuData;writeTransform(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"))
    private GpuBufferSlice actorMultiplier(final DynamicGpuData data, final Matrix4f modelView, final Matrix4f texture, final Operation<GpuBufferSlice> original) {
        if (this.viaFabricPlusBedrock$multiplier == 1F && this.viaFabricPlusBedrock$uv.equals(BedrockActorUvTransform.IDENTITY)) {
            return original.call(data, modelView, texture);
        }
        return data.writeTransform(modelView, new Vector4f(this.viaFabricPlusBedrock$multiplier, this.viaFabricPlusBedrock$multiplier, this.viaFabricPlusBedrock$multiplier, 1F), new Vector3f(), this.viaFabricPlusBedrock$uv.apply(texture));
    }

}
