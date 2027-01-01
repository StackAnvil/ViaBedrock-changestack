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

import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.viaversion.viafabricplus.bedrock.render.BedrockShaderPipelines;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.resources.Identifier;

public final class BedrockCloudPipelines {

    private static final Map<RenderPipeline, RenderPipeline> VARIANTS = variants();
    public static final List<RenderPipeline> PIPELINES = List.copyOf(VARIANTS.values());

    private BedrockCloudPipelines() {
    }

    public static RenderPipeline select(final RenderPipeline pipeline, final boolean nativeContext) {
        return nativeContext ? VARIANTS.getOrDefault(pipeline, pipeline) : pipeline;
    }

    private static Map<RenderPipeline, RenderPipeline> variants() {
        final List<RenderPipeline> originals = List.of(RenderPipelines.clouds(new RenderPipelines.CloudParameters(false)),
            RenderPipelines.clouds(new RenderPipelines.CloudParameters(true)));
        final Map<RenderPipeline, RenderPipeline> variants = new LinkedHashMap<>();
        for (final RenderPipeline original : originals) {
            variants.put(original, copy(original));
        }
        return Map.copyOf(variants);
    }

    static RenderPipeline copy(final RenderPipeline original) {
        final ColorTargetState[] colors = original.getColorTargetStates().toArray(ColorTargetState[]::new);
        final RenderPipeline.Snippet snippet = new RenderPipeline.Snippet(original.getShaders(),
            Optional.of(original.getShaderDefines()), Optional.of(original.getBindGroupLayouts()), colors, colors.length,
            Optional.ofNullable(original.getDepthStencilState()), Optional.of(original.getPolygonMode()),
            Optional.of(original.isCull()), original.getVertexFormatBindings().toArray(VertexFormat[]::new),
            Optional.of(original.getPrimitiveTopology()), original.pushConstantSize());
        final var pipeline = RenderPipeline.builder(snippet)
            .withLocation(Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "pipeline/clouds/" + original.getLocation().getPath()))
            .withVertexShader(Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "core/bedrock_clouds"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "core/bedrock_clouds"))
            .build();
        // Iris uses the forward cloud pass while shader packs are active.
        return BedrockShaderPipelines.register(pipeline, original);
    }

}
