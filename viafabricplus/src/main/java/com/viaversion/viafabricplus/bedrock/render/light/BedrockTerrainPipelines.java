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

import java.util.stream.Stream;
import net.minecraft.client.renderer.pipeline.variant.TerrainRenderPipelineVariant;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.viaversion.viafabricplus.bedrock.render.BedrockShaderPipelines;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Terrain pipelines that read the light image per fragment. Native classic terrain samples the image per pixel from
 * interpolated light levels, while Java's terrain shaders sample it per vertex and interpolate the colors, which
 * darkens steep gradients. The variants keep every pipeline setting and swap only the shaders.
 */
public final class BedrockTerrainPipelines {

    private static final String NAMESPACE = "viafabricplus-bedrock";
    private static final Logger LOGGER = LogManager.getLogger("Bedrock terrain light");
    public static final Identifier SODIUM = Identifier.fromNamespaceAndPath("sodium", "blocks/block_layer_opaque");
    public static final Identifier SODIUM_PIXEL_LIGHT = Identifier.fromNamespaceAndPath(NAMESPACE, "sodium/block_layer_opaque");
    public static final Identifier TERRAIN = Identifier.withDefaultNamespace("core/terrain");
    public static final Identifier PIXEL_LIGHT = Identifier.fromNamespaceAndPath(NAMESPACE, "core/bedrock_terrain");
    private static final Map<Identifier, Identifier> SHADERS = Map.of(
        TERRAIN, PIXEL_LIGHT,
        SODIUM, SODIUM_PIXEL_LIGHT);
    private static final Pattern SODIUM_VERTEX_OUT = Pattern.compile("(?m)^(\\s*layout\\s*\\(\\s*location\\s*=\\s*\\d+\\s*\\)\\s*out\\s+vec2\\s+v_TexCoord\\s*;)");
    private static final Pattern SODIUM_FRAGMENT_IN = Pattern.compile("(?m)^(\\s*layout\\s*\\(\\s*location\\s*=\\s*\\d+\\s*\\)\\s*in\\s+vec2\\s+v_TexCoord\\s*;)");
    private static final Pattern INTERFACE_LOCATION = Pattern.compile("layout\\s*\\(\\s*location\\s*=\\s*(\\d+)\\s*\\)\\s*(in|out)\\b");
    private static final String SODIUM_VERTEX_LIGHT = "_vert_color * texture(u_LightTex, _vert_tex_light_coord)";
    private static final String SODIUM_POSITION = "vec3 position =";
    private static final String SODIUM_VERTEX_COLOR = "v_Color = _vert_color;";
    private static final String SODIUM_WATER_COLOR = "bedrock_water_color(_vert_color, length(position), u_RenderFog.y)";
    private static final String SODIUM_FRAGMENT_COLOR = "color *= v_Color;";
    private static final Map<RenderPipeline, RenderPipeline> VARIANTS = new ConcurrentHashMap<>();

    private BedrockTerrainPipelines() {
    }

    /** Returns the per-fragment variant while the native light image is active. */
    public static RenderPipeline select(final RenderPipeline pipeline) {
        return BedrockTerrainLight.active() ? variant(pipeline) : pipeline;
    }

    /** Vanilla section pipelines, compiled with the other required pipelines so a shader error shows on reload. */
    public static List<RenderPipeline> required() {
        return Stream.of(TerrainRenderPipelineVariant.SOLID, TerrainRenderPipelineVariant.CUTOUT, TerrainRenderPipelineVariant.TRANSLUCENT)
            .flatMap(layer -> Stream.of(false, true).map(multiDraw -> RenderPipelines.terrain(
                new RenderPipelines.TerrainParameters(layer, false, false, multiDraw, false, null, false))))
            .map(BedrockTerrainPipelines::variant).toList();
    }

    /** Keep the game's packed vertex decoder and pass its light coordinates to the fragment shader. */
    public static String terrainVertexSource(final String source) {
        return source.replace("#include <minecraft:sample_lightmap.glsl>", "#include <viafabricplus-bedrock:bedrock_water.glsl>")
                .replace("uniform sampler2D Sampler2;", "")
                // Java forces alpha to one. Indigo retains the water opacity and flow marker in the low byte.
                .replace("unpackUnorm(colorPacked).yzw * brightness, 1.0f", "unpackUnorm(colorPacked).yzw * brightness, unpackUnorm(colorPacked).x")
                .replace("void main() {", "layout(location = 5) out vec2 lightCoord;\nvoid main() {")
                .replace(" * sample_lightmap(Sampler2, vertexData.UV2)", "")
                .replace("vertexColor = vertexData.color;", "vertexColor = bedrock_water_color(vertexData.color, length(pos), FogRenderDistanceEnd);")
                .replace("texCoord0 = vertexData.UV0;", "lightCoord = vertexData.UV2;\n    texCoord0 = vertexData.UV0;");
    }

    /**
     * Derives the per-fragment Sodium chunk shader from Sodium's own source instead of shipping a copy: the vertex
     * stage passes the light coordinate on, and the fragment stage samples the light image with it. The new varying
     * takes the location after the last one in the source, since other mods add varyings too: Sodium Extra adds
     * locations 4 and 5 to both stages. The vertex stage also gives water the native distance alpha from
     * {@code bedrock_water.glsl}, in the light image pass and in the alpha-only pass of order-independent
     * transparency. If the source no longer has the expected lines, the original shader is kept.
     */
    public static String sodiumSource(final String source, final ShaderType type) {
        final int location = nextLocation(source, type == ShaderType.VERTEX ? "out" : "in");
        final String result = switch (type) {
            case VERTEX -> SODIUM_VERTEX_OUT.matcher(source).find() && source.contains(SODIUM_VERTEX_LIGHT) && source.contains(SODIUM_POSITION)
                ? SODIUM_VERTEX_OUT.matcher(source).replaceFirst("$1\nlayout(location = " + location + ") out vec2 bedrock_LightCoord;\n#include <viafabricplus-bedrock:bedrock_water.glsl>")
                    .replace(SODIUM_VERTEX_COLOR, "v_Color = " + SODIUM_WATER_COLOR + ";")
                    .replace(SODIUM_VERTEX_LIGHT, SODIUM_WATER_COLOR + ";\n    bedrock_LightCoord = _vert_tex_light_coord")
                : null;
            case FRAGMENT -> SODIUM_FRAGMENT_IN.matcher(source).find() && source.contains(SODIUM_FRAGMENT_COLOR)
                ? SODIUM_FRAGMENT_IN.matcher(source).replaceFirst("$1\nlayout(location = " + location + ") in vec2 bedrock_LightCoord;\n#ifndef OIT_ALPHA_ONLY\nuniform sampler2D u_LightTex;\n#endif")
                    .replace(SODIUM_FRAGMENT_COLOR, SODIUM_FRAGMENT_COLOR + "\n#ifndef OIT_ALPHA_ONLY\n    color *= texture(u_LightTex, bedrock_LightCoord);\n#endif")
                : null;
            default -> source;
        };
        if (result != null) {
            return result;
        }
        LOGGER.warn("Sodium's {} terrain shader changed; its light image stays sampled per vertex", type);
        return source;
    }

    private static int nextLocation(final String source, final String direction) {
        int next = 0;
        for (final var matcher = INTERFACE_LOCATION.matcher(source); matcher.find(); ) {
            if (matcher.group(2).equals(direction)) {
                next = Math.max(next, Integer.parseInt(matcher.group(1)) + 1);
            }
        }
        return next;
    }

    static RenderPipeline variant(final RenderPipeline pipeline) {
        return VARIANTS.computeIfAbsent(pipeline, BedrockTerrainPipelines::create);
    }

    private static RenderPipeline create(final RenderPipeline pipeline) {
        final Map<ShaderType, Identifier> shaders = new EnumMap<>(ShaderType.class);
        boolean replaced = false;
        for (final var entry : pipeline.getShaders().entrySet()) {
            final Identifier replacement = SHADERS.get(entry.getValue());
            replaced |= replacement != null;
            shaders.put(entry.getKey(), replacement != null ? replacement : entry.getValue());
        }
        if (!replaced) {
            return pipeline;
        }
        final var snippet = new RenderPipeline.Snippet(shaders, Optional.of(pipeline.getShaderDefines()), Optional.of(pipeline.getBindGroupLayouts()),
            pipeline.getColorTargetStates().toArray(ColorTargetState[]::new), pipeline.getColorTargetStates().size(),
            Optional.ofNullable(pipeline.getDepthStencilState()), Optional.of(pipeline.getPolygonMode()), Optional.of(pipeline.isCull()),
            pipeline.getVertexFormatBindings().toArray(VertexFormat[]::new), Optional.of(pipeline.getPrimitiveTopology()), pipeline.pushConstantSize());
        final Identifier location = pipeline.getLocation();
        return BedrockShaderPipelines.register(RenderPipeline.builder(snippet)
            .withLocation(Identifier.fromNamespaceAndPath(NAMESPACE, "pixel_light/" + location.getNamespace() + "/" + location.getPath()))
            .build(), pipeline);
    }

}
