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

import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.variant.ParticleRenderPipelineVariant;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import com.viaversion.viafabricplus.bedrock.render.BedrockShaderPipelines;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockParticleRenderTypesTest {

    @Test
    void mapsForwardMaterialsToMatchingParticleShaderFamilies() {
        for (final String material : List.of("particles_opaque", "particles_alpha", "particles_blend", "particles_add")) {
            final var nativePipeline = BedrockParticleRenderTypes.pipeline(material);
            final var expected = material.equals("particles_opaque") || material.equals("particles_alpha")
                ? RenderPipelines.particle(new RenderPipelines.ParticleParameters(ParticleRenderPipelineVariant.OPAQUE, null)) : RenderPipelines.particle(new RenderPipelines.ParticleParameters(ParticleRenderPipelineVariant.TRANSLUCENT, null));
            assertSame(expected, BedrockShaderPipelines.equivalent(nativePipeline));
            assertEquals(expected.getVertexFormatBindings(), nativePipeline.getVertexFormatBindings());
        }
    }

    @Test
    void preservesNativeColorAndAlphaBlendingWithoutDepthWritesOrCulling() {
        final var blend = BedrockParticleRenderTypes.pipeline("particles_blend");
        final var additive = BedrockParticleRenderTypes.pipeline("particles_add");
        assertEquals(new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA,
                BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA), blend.getColorTargetStates().getFirst().blendFunction().orElseThrow());
        assertEquals(new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE), additive.getColorTargetStates().getFirst().blendFunction().orElseThrow());
        for (final var pipeline : List.of(blend, additive)) {
            assertFalse(pipeline.isCull());
            assertFalse(pipeline.getDepthStencilState().writeDepth());
            assertEquals(ColorTargetState.WRITE_ALL, pipeline.getColorTargetStates().getFirst().writeMask());
        }
        for (final String material : List.of("particles_opaque", "particles_alpha")) {
            final var pipeline = BedrockParticleRenderTypes.pipeline(material);
            assertTrue(pipeline.isCull());
            assertTrue(pipeline.getDepthStencilState().writeDepth());
            assertTrue(pipeline.getColorTargetStates().getFirst().blendFunction().isEmpty());
            assertEquals(ColorTargetState.WRITE_COLOR, pipeline.getColorTargetStates().getFirst().writeMask());
            assertTrue(BedrockParticleRenderTypes.oit(material).isEmpty());
        }
    }

    @Test
    void occludedHighlightsBlendBehindExistingGeometryWithoutReplacingItsDepth() {
        final var hidden = BedrockParticleRenderTypes.OCCLUDED_HIGHLIGHT;
        assertTrue(BedrockParticleRenderTypes.PIPELINES.contains(hidden));
        assertEquals(CompareOp.LESS_THAN, hidden.getDepthStencilState().depthTest());
        assertFalse(hidden.getDepthStencilState().writeDepth());
        assertEquals(BedrockParticleRenderTypes.pipeline("particles_blend").getColorTargetStates().getFirst(),
                hidden.getColorTargetStates().getFirst());
    }

    @Test
    void retainsTheTransparencyStagesTargetsAndBindingsForBothMaterials() {
        final var original = new BedrockParticleRenderTypes.Stages(RenderPipelines.particle(new RenderPipelines.ParticleParameters(ParticleRenderPipelineVariant.TRANSLUCENT, OitStage.DEPTH_BOUNDS)),
            RenderPipelines.particle(new RenderPipelines.ParticleParameters(ParticleRenderPipelineVariant.TRANSLUCENT, OitStage.TRANSMITTANCE)),
            RenderPipelines.particle(new RenderPipelines.ParticleParameters(ParticleRenderPipelineVariant.TRANSLUCENT, OitStage.ACCUMULATE)));
        final var expected = List.of(original.depthBoundsPipeline(), original.transmittancePipeline(), original.accumulatePipeline());
        for (final String material : List.of("particles_blend", "particles_add")) {
            final var oit = BedrockParticleRenderTypes.oit(material).orElseThrow();
            final var stages = List.of(oit.depthBoundsPipeline(), oit.transmittancePipeline(), oit.accumulatePipeline());
            for (int i = 0; i < stages.size(); i++) {
                final RenderPipeline stage = stages.get(i);
                final RenderPipeline template = expected.get(i);
                assertEquals(template.getColorTargetStates(), stage.getColorTargetStates());
                assertEquals(Set.copyOf(template.getBindGroupLayouts()), Set.copyOf(stage.getBindGroupLayouts()));
                assertEquals(template.getVertexFormatBindings(), stage.getVertexFormatBindings());
                assertEquals(template.getDepthStencilState().depthTest(), stage.getDepthStencilState().depthTest());
                assertFalse(stage.getDepthStencilState().writeDepth());
                assertFalse(stage.isCull());
                assertTrue(BedrockParticleRenderTypes.PIPELINES.contains(stage));
            }
        }
        assertEquals(BedrockParticleRenderTypes.PIPELINES.size(), BedrockParticleRenderTypes.PIPELINES.stream().map(RenderPipeline::getLocation).distinct().count());
    }

}
