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
package com.viaversion.viafabricplus.bedrock.appearance;

import net.minecraft.client.renderer.pipeline.variant.ParticleRenderPipelineVariant;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.viaversion.viafabricplus.bedrock.render.BedrockShaderPipelines;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Optional;

/** Native particle materials with matching forward state and Java transparency passes. */
public final class BedrockParticleRenderTypes {

    private static final RenderPipeline OPAQUE = solid(false);
    private static final RenderPipeline ALPHA = solid(true);
    private static final Translucent BLEND = translucent(false);
    private static final Translucent ADD = translucent(true);
    static final RenderPipeline OCCLUDED_HIGHLIGHT = occludedHighlight();
    public static final List<RenderPipeline> PIPELINES = List.of(OPAQUE, ALPHA, OCCLUDED_HIGHLIGHT,
            BLEND.forward, BLEND.oit.depthBoundsPipeline(), BLEND.oit.transmittancePipeline(), BLEND.oit.accumulatePipeline(),
            ADD.forward, ADD.oit.depthBoundsPipeline(), ADD.oit.transmittancePipeline(), ADD.oit.accumulatePipeline());

    private BedrockParticleRenderTypes() {
    }

    public static RenderPassLayout.Subpass subpass(final RenderPipeline pipeline) {
        if (pipeline == BLEND.oit.depthBoundsPipeline || pipeline == ADD.oit.depthBoundsPipeline) {
            return RenderPassLayouts.OIT_DEPTH_BOUNDS_SUBPASS;
        }
        if (pipeline == BLEND.oit.transmittancePipeline || pipeline == ADD.oit.transmittancePipeline) {
            return RenderPassLayouts.OIT_TRANSMITTANCE_SUBPASS;
        }
        if (pipeline == BLEND.oit.accumulatePipeline || pipeline == ADD.oit.accumulatePipeline) {
            return RenderPassLayouts.OIT_ACCUMULATE_SUBPASS;
        }
        return RenderPassLayouts.COLOR_DEPTH.subpass(0);
    }

    static RenderPipeline pipeline(final String material) {
        return switch (material) {
            case "particles_opaque" -> OPAQUE;
            case "particles_alpha" -> ALPHA;
            case "particles_blend" -> BLEND.forward;
            case "particles_add" -> ADD.forward;
            default -> throw new IllegalArgumentException("Unsupported particle material: " + material);
        };
    }

    static Optional<Stages> oit(final String material) {
        return switch (material) {
            case "particles_blend" -> Optional.of(BLEND.oit);
            case "particles_add" -> Optional.of(ADD.oit);
            default -> Optional.empty();
        };
    }

    private static RenderPipeline solid(final boolean alphaTest) {
        final var builder = copy(vanilla(ParticleRenderPipelineVariant.OPAQUE, null), alphaTest ? "alpha" : "opaque")
                .withColorTargetState(new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_COLOR))
                .withCull(true);
        if (alphaTest) {
            builder.withShaderDefine("ALPHA_TEST");
        }
        return BedrockShaderPipelines.register(builder.build(), vanilla(ParticleRenderPipelineVariant.OPAQUE, null));
    }

    private static RenderPipeline occludedHighlight() {
        // Java uses reversed depth. Draw only fragments behind a nearer surface and preserve its depth.
        final var original = vanilla(ParticleRenderPipelineVariant.OPAQUE, null);
        final var blend = new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA,
                BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA);
        return BedrockShaderPipelines.register(copy(original, "occluded_highlight")
                .withShaderDefine("TRANSLUCENT").withCull(true)
                .withColorTargetState(new ColorTargetState(blend))
                .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN, false)).build(), original);
    }

    private static Translucent translucent(final boolean additive) {
        final String name = additive ? "add" : "blend";
        final var blend = additive ? new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE)
                : new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA, BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA);
        final var forward = BedrockShaderPipelines.register(transparent(vanilla(ParticleRenderPipelineVariant.TRANSLUCENT, null), name, additive)
                .withColorTargetState(new ColorTargetState(blend)).build(), vanilla(ParticleRenderPipelineVariant.TRANSLUCENT, null));
        final var original = new Stages(vanilla(ParticleRenderPipelineVariant.TRANSLUCENT, OitStage.DEPTH_BOUNDS),
                vanilla(ParticleRenderPipelineVariant.TRANSLUCENT, OitStage.TRANSMITTANCE), vanilla(ParticleRenderPipelineVariant.TRANSLUCENT, OitStage.ACCUMULATE));
        final var oit = new Stages(
                transparent(original.depthBoundsPipeline(), name + "_depth", additive).build(),
                transparent(original.transmittancePipeline(), name + "_transmittance", additive).build(),
                transparent(original.accumulatePipeline(), name + "_accumulate", additive).build());
        return new Translucent(forward, oit);
    }

    private static RenderPipeline.Builder transparent(final RenderPipeline original, final String name, final boolean additive) {
        final var depth = original.getDepthStencilState();
        final var builder = copy(original, name).withShaderDefine("TRANSLUCENT").withCull(false)
                .withDepthStencilState(new DepthStencilState(depth.depthTest(), false, depth.depthBiasScaleFactor(), depth.depthBiasConstant()));
        if (additive) {
            builder.withShaderDefine("OIT_ADDITIVE");
        }
        return builder;
    }

    private static RenderPipeline.Builder copy(final RenderPipeline original, final String name) {
        final ColorTargetState[] colors = original.getColorTargetStates().toArray(ColorTargetState[]::new);
        final var snippet = new RenderPipeline.Snippet(original.getShaders(),
                Optional.of(original.getShaderDefines()), Optional.of(original.getBindGroupLayouts()), colors, colors.length,
                Optional.ofNullable(original.getDepthStencilState()), Optional.of(original.getPolygonMode()),
                Optional.of(original.isCull()), original.getVertexFormatBindings().toArray(VertexFormat[]::new),
                Optional.of(original.getPrimitiveTopology()), original.pushConstantSize());
        return RenderPipeline.builder(snippet)
                .withLocation(Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "pipeline/particle_" + name))
                .withFragmentShader(Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "core/bedrock_particle"));
    }

    private static RenderPipeline vanilla(final ParticleRenderPipelineVariant variant, final OitStage stage) {
        return RenderPipelines.particle(new RenderPipelines.ParticleParameters(variant, stage));
    }

    record Stages(RenderPipeline depthBoundsPipeline, RenderPipeline transmittancePipeline, RenderPipeline accumulatePipeline) {
        RenderPipeline get(final OitStage stage) {
            return switch (stage) {
                case DEPTH_BOUNDS -> this.depthBoundsPipeline;
                case TRANSMITTANCE -> this.transmittancePipeline;
                case ACCUMULATE -> this.accumulatePipeline;
            };
        }
    }

    private record Translucent(RenderPipeline forward, Stages oit) {
    }

}
