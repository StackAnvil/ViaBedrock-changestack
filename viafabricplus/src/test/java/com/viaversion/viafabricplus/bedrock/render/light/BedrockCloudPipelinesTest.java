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

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.viaversion.viafabricplus.bedrock.render.BedrockShaderPipelines;
import java.util.HashSet;
import java.util.stream.Stream;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

class BedrockCloudPipelinesTest {

    @ParameterizedTest
    @MethodSource("cloudPipelines")
    void preservesRenderStateAndLeavesUnsupportedContextUnchanged(final RenderPipeline original) {
        final RenderPipeline nativePipeline = BedrockCloudPipelines.select(original, true);
        assertNotSame(original, nativePipeline);
        assertSame(original, BedrockShaderPipelines.equivalent(nativePipeline));
        assertSame(original, BedrockCloudPipelines.select(original, false));
        assertEquals(original.getShaderDefines(), nativePipeline.getShaderDefines());
        // The public builder stores layouts as a set; shader bindings are resolved by uniform name.
        assertEquals(new HashSet<>(original.getBindGroupLayouts()), new HashSet<>(nativePipeline.getBindGroupLayouts()));
        assertEquals(original.getColorTargetStates(), nativePipeline.getColorTargetStates());
        assertEquals(original.getDepthStencilState(), nativePipeline.getDepthStencilState());
        assertEquals(original.getPolygonMode(), nativePipeline.getPolygonMode());
        assertEquals(original.isCull(), nativePipeline.isCull());
        assertEquals(original.getVertexFormatBindings(), nativePipeline.getVertexFormatBindings());
        assertEquals(original.getPrimitiveTopology(), nativePipeline.getPrimitiveTopology());
        assertEquals(original.pushConstantSize(), nativePipeline.pushConstantSize());
        assertSame(RenderPipelines.LEASH, BedrockCloudPipelines.select(RenderPipelines.LEASH, true));
        assertEquals(2, BedrockCloudPipelines.PIPELINES.size());
    }

    private static Stream<RenderPipeline> cloudPipelines() {
        return Stream.of(false, true).map(cull -> RenderPipelines.clouds(new RenderPipelines.CloudParameters(cull)));
    }

}
