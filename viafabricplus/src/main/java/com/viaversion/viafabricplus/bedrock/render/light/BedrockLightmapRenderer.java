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
package com.viaversion.viafabricplus.bedrock.render.light;

import net.pistonmaster.stackanvil.environment.BedrockLightmapParameters;
import net.minecraft.client.renderer.RenderPassLayouts;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.resources.Identifier;

import java.util.Optional;

public final class BedrockLightmapRenderer implements AutoCloseable {

    public static final RenderPipeline PIPELINE = RenderPipeline.builder()
        .withLocation(Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "pipeline/bedrock_lightmap"))
        .withVertexShader("core/screentriangle")
        .withFragmentShader(Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "core/bedrock_lightmap"))
        .withBindGroupLayout(BindGroupLayouts.GLOBALS)
        .withBindGroupLayout(BindGroupLayout.builder().withUniform("BedrockLightmapInfo", UniformType.UNIFORM_BUFFER).build())
        .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
        .withColorTargetState(ColorTargetState.DEFAULT)
        .build();

    private final MappableRingBuffer uniforms = new MappableRingBuffer(() -> "Bedrock lightmap UBO",
        GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, LightmapUniform.UNIFORM_SIZE);

    public void render(final GpuTextureView texture, final BedrockLightmapParameters parameters) {
        try (var mapped = this.uniforms.currentBuffer().map(false, true)) {
            LightmapUniform.write(parameters, mapped.data());
        }
        final var encoder = RenderSystem.getDevice().createCommandEncoder();
        try (RenderPass pass = encoder.createRenderPass(() -> "Update Bedrock light", RenderPassLayouts.COLOR_ONLY, texture, Optional.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE, RenderPassLayouts.COLOR_ONLY.subpass(0)));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("BedrockLightmapInfo", this.uniforms.currentBuffer());
            pass.draw(3, 1, 0, 0);
        }
        this.uniforms.rotate();
    }

    @Override
    public void close() {
        this.uniforms.close();
    }

}
