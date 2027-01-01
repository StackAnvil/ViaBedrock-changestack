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

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockShaderPipelinesTest {

    @Test
    void requiresExplicitFrameOwnershipForGlintInsteadOfCreatingTheBaseOnlyPipeline() {
        final var definitions = BedrockActorMaterialDefinitions.read(List.of());
        final var material = definitions.heldItemMaterial("entity_alphatest_glint").orElseThrow();
        assertThrows(IllegalArgumentException.class, () -> BedrockActorRenderTypes.selectPipeline(material, false, false));
        assertThrows(IllegalArgumentException.class, () -> BedrockActorRenderTypes.selectGuiPipeline(material, false));
        assertDoesNotThrow(() -> BedrockActorRenderTypes.selectGlintPipeline(material, false, false,
                BedrockActorRenderTypes.GlintLighting.LIGHTMAP));
    }

    @Test
    void mapsEveryActorMaterialToTheMatchingShaderFamilyWithoutChangingNativeState() {
        for (final boolean alphaTest : new boolean[] {false, true}) {
            for (final boolean cull : new boolean[] {false, true}) {
                for (final boolean unlit : new boolean[] {false, true}) {
                    for (final boolean emissive : new boolean[] {false, true}) {
                        for (final boolean nether : new boolean[] {false, true}) {
                            final var material = new BedrockActorMaterialDefinitions.Material(alphaTest, cull, emissive, false, false, false, BedrockActorDepth.DEFAULT);
                            final var actor = BedrockActorRenderTypes.selectPipeline(material, unlit, nether);
                            final var expected = emissive ? BedrockShaderPipelines.entity(EntityRenderPipelineVariant.EYES)
                                : !alphaTest ? BedrockShaderPipelines.entity(EntityRenderPipelineVariant.SOLID)
                                : unlit ? BedrockShaderPipelines.entity(EntityRenderPipelineVariant.CUTOUT)
                                : cull ? BedrockShaderPipelines.entity(EntityRenderPipelineVariant.CUTOUT_CULL) : BedrockShaderPipelines.entity(EntityRenderPipelineVariant.CUTOUT);
                            assertSame(expected, BedrockShaderPipelines.equivalent(actor));
                            if (!alphaTest) {
                                assertEquals(BedrockShaderAlpha.OPAQUE_REFERENCE, BedrockShaderPipelines.alphaReference(actor));
                            } else if (emissive) {
                                assertTrue(Float.isNaN(BedrockShaderPipelines.alphaReference(actor)));
                            } else {
                                assertEquals(0.5F, BedrockShaderPipelines.alphaReference(actor));
                            }
                            assertEquals(expected.getVertexFormatBindings(), actor.getVertexFormatBindings());
                            assertEquals(cull, actor.isCull());
                            assertTrue(actor.getDepthStencilState().writeDepth());
                            // Native's undeclared depthFunc is Less, stricter than Java's entity pipelines.
                            assertEquals(CompareOp.GREATER_THAN, actor.getDepthStencilState().depthTest());
                            assertTrue(actor.getColorTargetStates().getFirst().blendFunction().isEmpty());
                            assertSame(actor, BedrockActorRenderTypes.selectPipeline(material, unlit, nether));
                        }
                    }
                }
            }
        }
    }

    @Test
    void mapsPlainAlphaBlendingToTranslucentPackProgramsWithoutOpaqueAlpha() {
        for (final boolean alphaTest : new boolean[] {false, true}) {
            for (final boolean cull : new boolean[] {false, true}) {
                final var material = new BedrockActorMaterialDefinitions.Material(alphaTest, cull, false, false,
                        false, false, BedrockActorDepth.DEFAULT, false, true, false, false, true, true);
                final var actor = BedrockActorRenderTypes.selectPipeline(material, false, false);
                assertSame(cull ? BedrockShaderPipelines.entity(EntityRenderPipelineVariant.TRANSLUCENT_CULL) : BedrockShaderPipelines.entity(EntityRenderPipelineVariant.TRANSLUCENT),
                        BedrockShaderPipelines.equivalent(actor));
                assertEquals(BlendFunction.TRANSLUCENT,
                        actor.getColorTargetStates().getFirst().blendFunction().orElseThrow());
                if (alphaTest) {
                    assertEquals(0.5F, BedrockShaderPipelines.alphaReference(actor));
                } else {
                    assertTrue(Float.isNaN(BedrockShaderPipelines.alphaReference(actor)));
                }
                assertSame(actor, BedrockActorRenderTypes.selectPipeline(material, false, false));
                assertEquals(material, material.withoutEmission());
            }
        }
    }

    @Test
    void keepsDynamicEmissionDepthStateAndShaderFamilyPairedWithItsBody() {
        for (String function : List.of("Always", "Equal", "LessEqual", "GreaterEqual", "Less", "NotEqual")) {
            final var depth = BedrockActorDepth.read(function, Set.of("DisableDepthWrite")).orElseThrow();
            final var material = new BedrockActorMaterialDefinitions.Material(true, false, true, false, false, false, depth);
            final var body = BedrockActorRenderTypes.selectPipeline(material.withoutEmission(), false, false);
            final var emission = BedrockShaderEmission.emissionPipeline(body);
            assertEquals(depth.state().orElseThrow(), body.getDepthStencilState());
            assertEquals(body.getDepthStencilState().depthTest(), emission.getDepthStencilState().depthTest());
            assertFalse(emission.getDepthStencilState().writeDepth());
            assertSame(BedrockShaderPipelines.entity(EntityRenderPipelineVariant.EYES), BedrockShaderPipelines.equivalent(emission));
            assertSame(body, BedrockShaderEmission.bodyPipeline(emission));
            assertSame(emission, BedrockShaderEmission.emissionPipeline(body));
        }
        // A depth-writing strict body leaves its own depth in the buffer; the additive pass must still land on it.
        final var strict = new BedrockActorMaterialDefinitions.Material(true, false, true, false, false, false, BedrockActorDepth.DEFAULT);
        final var strictBody = BedrockActorRenderTypes.selectPipeline(strict.withoutEmission(), false, false);
        assertEquals(CompareOp.GREATER_THAN, strictBody.getDepthStencilState().depthTest());
        assertEquals(CompareOp.GREATER_THAN_OR_EQUAL,
                BedrockShaderEmission.emissionPipeline(strictBody).getDepthStencilState().depthTest());
        final var disabled = new BedrockActorMaterialDefinitions.Material(true, false, true, false, false, false, BedrockActorDepth.DISABLED);
        final var body = BedrockActorRenderTypes.selectPipeline(disabled.withoutEmission(), false, false);
        assertNull(body.getDepthStencilState());
        assertNull(BedrockShaderEmission.emissionPipeline(body).getDepthStencilState());
    }

    @Test
    void guiPortraitsBlendWithoutChangingWorldMaterialPipelines() {
        for (final boolean alphaTest : new boolean[] {false, true}) {
            for (final boolean cull : new boolean[] {false, true}) {
                for (final boolean unlit : new boolean[] {false, true}) {
                    for (final boolean emissive : new boolean[] {false, true}) {
                        for (final var depth : List.of(BedrockActorDepth.DEFAULT, BedrockActorDepth.DISABLED,
                                BedrockActorDepth.read("Equal", Set.of("DisableDepthWrite")).orElseThrow())) {
                            final var material = new BedrockActorMaterialDefinitions.Material(alphaTest, cull, emissive, false, false, false, depth);
                            final var gui = BedrockActorRenderTypes.selectGuiPipeline(material, unlit);
                            final var world = BedrockActorRenderTypes.selectPipeline(material, unlit, false);
                            assertSame(alphaTest ? BedrockShaderPipelines.entity(EntityRenderPipelineVariant.TRANSLUCENT) : BedrockShaderPipelines.entity(EntityRenderPipelineVariant.SOLID),
                                    BedrockShaderPipelines.equivalent(gui));
                            assertEquals(cull, gui.isCull());
                            assertEquals(depth.state().orElse(null), gui.getDepthStencilState());
                            assertEquals(world.getDepthStencilState(), gui.getDepthStencilState());
                            assertEquals(world.getVertexFormatBindings(), gui.getVertexFormatBindings());
                            assertNotEquals(world.getColorTargetStates(), gui.getColorTargetStates());
                            assertEquals(depth.equals(BedrockActorDepth.DEFAULT), BedrockActorRenderTypes.PIPELINES.contains(gui));
                            assertNotSame(gui, world);
                        }
                    }
                }
            }
        }
    }

    @Test
    void bypassesWorldLightWithoutChangingOrdinaryActorLight() {
        for (final int light : new int[] {0, 0x80, 0x900050, LightCoordsUtil.FULL_BRIGHT}) {
            assertEquals(light, BedrockActorRenderTypes.lightCoords(light, false));
            assertEquals(LightCoordsUtil.FULL_BRIGHT, BedrockActorRenderTypes.lightCoords(light, true));
        }
    }

    @Test
    void associatesEveryWorldEmissionPipelineWithItsExactBody() {
        final var bodies = Collections.newSetFromMap(new IdentityHashMap<RenderPipeline, Boolean>());
        for (final var emission : BedrockShaderEmission.PIPELINES) {
            final var body = BedrockShaderEmission.bodyPipeline(emission);
            assertNotNull(body);
            assertTrue(bodies.add(body));
            assertFalse(body.getShaderDefines().flags().contains("USE_EMISSIVE"));
            assertFalse(body.getShaderDefines().flags().contains("GUI_PORTRAIT"));
            assertEquals(body.isCull(), emission.isCull());
            assertFalse(emission.getDepthStencilState().writeDepth());
            assertTrue(emission.getColorTargetStates().getFirst().blendFunction().isPresent());
            assertNull(BedrockShaderEmission.bodyPipeline(body));
        }
        assertEquals(12, bodies.size());
        assertNull(BedrockShaderEmission.bodyPipeline(null));
    }

    @Test
    void restoresCompilationContextAfterNestedLookupsAndFailures() {
        assertNull(BedrockShaderPipelines.compiling());
        final var body = BedrockActorRenderTypes.PIPELINES.getFirst();
        final var emission = BedrockShaderEmission.PIPELINES.getFirst();
        BedrockShaderPipelines.compiling(body, () -> {
            assertSame(body, BedrockShaderPipelines.compiling());
            assertThrows(IllegalStateException.class, () -> BedrockShaderPipelines.compiling(emission, () -> {
                assertSame(emission, BedrockShaderPipelines.compiling());
                throw new IllegalStateException();
            }));
            assertSame(body, BedrockShaderPipelines.compiling());
            return null;
        });
        assertNull(BedrockShaderPipelines.compiling());
    }

    @Test
    void leavesUnregisteredPipelinesAndSeparatelyBuiltPipelinesUnchanged() {
        assertSame(BedrockShaderPipelines.entity(EntityRenderPipelineVariant.CUTOUT), BedrockShaderPipelines.equivalent(BedrockShaderPipelines.entity(EntityRenderPipelineVariant.CUTOUT)));
        final var custom = RenderPipeline.builder(BedrockShaderPipelines.entitySnippet(EntityRenderPipelineVariant.SOLID))
            .withLocation(Identifier.fromNamespaceAndPath("test", "shader_equivalent")).build();
        assertSame(custom, BedrockShaderPipelines.equivalent(custom));
        assertTrue(Float.isNaN(BedrockShaderPipelines.alphaReference(custom)));
        assertSame(custom, BedrockShaderPipelines.register(custom, BedrockShaderPipelines.entity(EntityRenderPipelineVariant.EYES)));
        assertSame(BedrockShaderPipelines.entity(EntityRenderPipelineVariant.EYES), BedrockShaderPipelines.equivalent(custom));
    }

}
