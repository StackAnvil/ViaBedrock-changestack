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

import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.viaversion.viafabricplus.bedrock.render.BedrockShaderPipelines;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.TerrainRenderPipelineVariant;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BedrockTerrainPipelinesTest {

    // The varying lines of Sodium 0.9.2's chunk shader after Sodium Extra's fog transform adds locations 4 and 5.
    private static final String VERTEX = """
        layout(location = 0) out vec4 v_Color;
        layout(location = 1) out vec2 v_TexCoord;
        layout(location = 4) out float v_PlanarDistance;
        layout(location = 5) out vec2 v_SodiumExtraCylindricalDistance;
        void main() {
            vec3 position = _vert_position + translation;
        #ifndef OIT_ALPHA_ONLY
            v_Color = _vert_color * texture(u_LightTex, _vert_tex_light_coord);
        #else
            v_Color = _vert_color;
        #endif
        }
        """;
    private static final String FRAGMENT = """
        layout(location = 0) in vec4 v_Color;
        layout(location = 1) in vec2 v_TexCoord;
        layout(location = 4) in float v_PlanarDistance;
        layout(location = 5) in vec2 v_SodiumExtraCylindricalDistance;
        layout(location = 0) out vec4 fragColor;
        void main() {
            vec4 color = texture(u_BlockTex, v_TexCoord);
            color *= v_Color;
        }
        """;

    @Test
    void pixelLightKeepsTheOriginalTerrainShaderForWorldAndShadowDraws() {
        final var original = RenderPipelines.terrain(new RenderPipelines.TerrainParameters(
                TerrainRenderPipelineVariant.CUTOUT, false, false, false, false, null, false));
        final var lit = BedrockTerrainPipelines.variant(original);
        assertNotSame(original, lit);
        assertSame(original, BedrockShaderPipelines.equivalent(lit));
    }

    @Test
    void sodiumLightCoordinateTakesTheSameFreeLocationInBothStagesAfterOtherModsVaryings() {
        final String vertex = BedrockTerrainPipelines.sodiumSource(VERTEX, ShaderType.VERTEX);
        final String fragment = BedrockTerrainPipelines.sodiumSource(FRAGMENT, ShaderType.FRAGMENT);
        assertTrue(vertex.contains("layout(location = 6) out vec2 bedrock_LightCoord;"), vertex);
        assertTrue(vertex.contains("bedrock_LightCoord = _vert_tex_light_coord;"), vertex);
        assertTrue(fragment.contains("layout(location = 6) in vec2 bedrock_LightCoord;"), fragment);
        assertTrue(fragment.contains("color *= texture(u_LightTex, bedrock_LightCoord);"), fragment);
    }

    @Test
    void sodiumWaterTakesTheNativeDistanceAlphaInTheLightAndAlphaOnlyPasses() {
        final String vertex = BedrockTerrainPipelines.sodiumSource(VERTEX, ShaderType.VERTEX);
        assertTrue(vertex.contains("#include <viafabricplus-bedrock:bedrock_water.glsl>"), vertex);
        assertEquals(2, vertex.split("v_Color = bedrock_water_color\\(_vert_color, length\\(position\\), u_RenderFog.y\\);", -1).length - 1, vertex);
    }

    @Test
    void changedSodiumSourceKeepsPerVertexLight() {
        final String changed = VERTEX.replace("texture(u_LightTex, _vert_tex_light_coord)", "light(_vert_tex_light_coord)");
        assertEquals(changed, BedrockTerrainPipelines.sodiumSource(changed, ShaderType.VERTEX));
    }

}
