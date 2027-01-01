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

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockActorDynamicData;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorGlint;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorTint;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorPattern;
import net.minecraft.client.renderer.DynamicGpuData;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DynamicGpuData.class)
public abstract class MixinBedrockActorDynamicData implements IBedrockActorDynamicData {

    @Unique
    private DynamicGpuDataStorageMapped<BedrockActorGlint> viaFabricPlusBedrock$glint;

    @Unique
    private DynamicGpuDataStorageMapped<BedrockActorTint> viaFabricPlusBedrock$tint;

    @Unique
    private DynamicGpuDataStorageMapped<BedrockActorPattern> viaFabricPlusBedrock$pattern;

    @Override
    public GpuBufferSlice viaFabricPlusBedrock$writePattern(final BedrockActorPattern pattern) {
        if (this.viaFabricPlusBedrock$pattern == null) {
            this.viaFabricPlusBedrock$pattern = new DynamicGpuDataStorageMapped<>("Bedrock actor pattern", BedrockActorPattern.UNIFORM_SIZE,
                    GpuBuffer.USAGE_UNIFORM, 2);
        }
        return this.viaFabricPlusBedrock$pattern.writeData(pattern);
    }

    @Override
    public GpuBufferSlice viaFabricPlusBedrock$writeTint(final BedrockActorTint tint) {
        if (this.viaFabricPlusBedrock$tint == null) {
            // A full actor sweep can tint dozens of draws in one frame; resizing invalidates prepared slices.
            this.viaFabricPlusBedrock$tint = new DynamicGpuDataStorageMapped<>("Bedrock actor tint", BedrockActorTint.UNIFORM_SIZE,
                    GpuBuffer.USAGE_UNIFORM, 64);
        }
        return this.viaFabricPlusBedrock$tint.writeData(tint);
    }

    @Override
    public GpuBufferSlice viaFabricPlusBedrock$writeGlint(final BedrockActorGlint glint) {
        if (this.viaFabricPlusBedrock$glint == null) {
            this.viaFabricPlusBedrock$glint = new DynamicGpuDataStorageMapped<>("Bedrock actor glint", BedrockActorGlint.UNIFORM_SIZE,
                    GpuBuffer.USAGE_UNIFORM, 2);
        }
        return this.viaFabricPlusBedrock$glint.writeData(glint);
    }

    @Inject(method = "reset", at = @At("RETURN"))
    private void viaFabricPlusBedrock$endFrame(final CallbackInfo ci) {
        if (this.viaFabricPlusBedrock$glint != null) {
            this.viaFabricPlusBedrock$glint.endFrame();
        }
        if (this.viaFabricPlusBedrock$tint != null) {
            this.viaFabricPlusBedrock$tint.endFrame();
        }
        if (this.viaFabricPlusBedrock$pattern != null) {
            this.viaFabricPlusBedrock$pattern.endFrame();
        }
    }

    @Inject(method = "close", at = @At("RETURN"))
    private void viaFabricPlusBedrock$close(final CallbackInfo ci) {
        if (this.viaFabricPlusBedrock$pattern != null) {
            this.viaFabricPlusBedrock$pattern.close();
            this.viaFabricPlusBedrock$pattern = null;
        }
        if (this.viaFabricPlusBedrock$tint != null) {
            this.viaFabricPlusBedrock$tint.close();
            this.viaFabricPlusBedrock$tint = null;
        }
        if (this.viaFabricPlusBedrock$glint != null) {
            this.viaFabricPlusBedrock$glint.close();
            this.viaFabricPlusBedrock$glint = null;
        }
    }

}
