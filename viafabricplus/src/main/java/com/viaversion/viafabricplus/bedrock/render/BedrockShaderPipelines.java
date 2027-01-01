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
package com.viaversion.viafabricplus.bedrock.render;

import java.util.Optional;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Shader-pack equivalents for native pipelines, independent of an installed shader mod. */
public final class BedrockShaderPipelines {

    private static final Map<RenderPipeline, Material> MATERIALS = Collections.synchronizedMap(new IdentityHashMap<>());

    private static final ThreadLocal<RenderPipeline> COMPILING = new ThreadLocal<>();

    private BedrockShaderPipelines() {
    }

    public static RenderPipeline entity(final EntityRenderPipelineVariant variant) {
        return RenderPipelines.entity(new RenderPipelines.EntityParameters(variant, null));
    }

    public static RenderPipeline.Snippet entitySnippet(final EntityRenderPipelineVariant variant) {
        final RenderPipeline original = entity(variant);
        final var colors = original.getColorTargetStates().toArray(ColorTargetState[]::new);
        return new RenderPipeline.Snippet(original.getShaders(), Optional.of(original.getShaderDefines()),
            Optional.of(original.getBindGroupLayouts()), colors, colors.length, Optional.ofNullable(original.getDepthStencilState()),
            Optional.of(original.getPolygonMode()), Optional.of(original.isCull()),
            original.getVertexFormatBindings().toArray(VertexFormat[]::new), Optional.of(original.getPrimitiveTopology()), original.pushConstantSize());
    }

    public static RenderPipeline register(final RenderPipeline nativePipeline, final RenderPipeline shaderPipeline) {
        return register(nativePipeline, shaderPipeline, Float.NaN);
    }

    public static RenderPipeline register(final RenderPipeline nativePipeline, final RenderPipeline shaderPipeline, final float alphaReference) {
        MATERIALS.put(nativePipeline, new Material(shaderPipeline, alphaReference));
        return nativePipeline;
    }

    /** Scope nested program lookups to their actual native pipeline, including cached Iris overrides. */
    public static <T> T compiling(final RenderPipeline pipeline, final Supplier<T> action) {
        final RenderPipeline previous = COMPILING.get();
        COMPILING.set(pipeline);
        try {
            return action.get();
        } finally {
            if (previous == null) {
                COMPILING.remove();
            } else {
                COMPILING.set(previous);
            }
        }
    }

    public static RenderPipeline compiling() {
        return COMPILING.get();
    }

    public static RenderPipeline equivalent(final RenderPipeline pipeline) {
        final Material material = MATERIALS.get(pipeline);
        return material == null ? pipeline : material.pipeline();
    }

    public static float alphaReference(final RenderPipeline pipeline) {
        final Material material = MATERIALS.get(pipeline);
        return material == null ? Float.NaN : material.alphaReference();
    }

    private record Material(RenderPipeline pipeline, float alphaReference) {
    }

}
