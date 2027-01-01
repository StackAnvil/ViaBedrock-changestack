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

import net.minecraft.client.renderer.RenderPassLayouts;
import com.mojang.blaze3d.pipeline.PipelineCache;
import java.util.stream.Stream;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.viaversion.viafabricplus.bedrock.render.light.BedrockLightmapRenderer;
import com.viaversion.viafabricplus.bedrock.render.light.BedrockTerrainPipelines;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;

@Mixin(RenderPipelines.class)
public abstract class MixinBedrockLightmapPipelines {

    @ModifyReturnValue(method = "staticPipelinesToPrecompile", at = @At("RETURN"))
    private static Stream<PipelineCache.Key> includeNative(final Stream<PipelineCache.Key> pipelines) {
        final var result = new ArrayList<RenderPipeline>();
        result.addAll(BedrockTerrainPipelines.required());
        final var lightmap = new PipelineCache.Key(BedrockLightmapRenderer.PIPELINE, RenderPassLayouts.COLOR_ONLY.subpass(0));
        return Stream.concat(Stream.concat(pipelines, Stream.of(lightmap)), result.stream().map(pipeline ->
                new PipelineCache.Key(pipeline, RenderPassLayouts.COLOR_DEPTH.subpass(0))));
    }

}
