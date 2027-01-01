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
package com.viaversion.viafabricplus.bedrock.render.fog;

import net.minecraft.client.renderer.SkyRenderer;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.viaversion.viafabricplus.bedrock.render.BedrockShaderPipelines;
import java.util.Optional;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.resources.Identifier;

public final class BedrockEndSkyPipeline {

    public static final RenderPipeline PIPELINE = create();

    private BedrockEndSkyPipeline() {
    }

    private static RenderPipeline create() {
        final RenderPipeline original = RenderPipelines.sky(new RenderPipelines.SkyParameters(SkyRenderer.SkyElement.END_SKY));
        final ColorTargetState[] colors = original.getColorTargetStates().toArray(ColorTargetState[]::new);
        final var snippet = new RenderPipeline.Snippet(original.getShaders(), Optional.of(original.getShaderDefines()),
            Optional.of(original.getBindGroupLayouts()), colors, colors.length, Optional.ofNullable(original.getDepthStencilState()),
            Optional.of(original.getPolygonMode()), Optional.of(original.isCull()),
            original.getVertexFormatBindings().toArray(VertexFormat[]::new), Optional.of(original.getPrimitiveTopology()),
            original.pushConstantSize());
        final var builder = RenderPipeline.builder(snippet)
            .withLocation(Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "pipeline/end_sky"))
            .withVertexShader(Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "core/bedrock_end_sky"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "core/bedrock_end_sky"));
        if (!original.getBindGroupLayouts().contains(BindGroupLayouts.FOG)) {
            builder.withBindGroupLayout(BindGroupLayouts.FOG);
        }
        return BedrockShaderPipelines.register(builder.build(), original);
    }

}
