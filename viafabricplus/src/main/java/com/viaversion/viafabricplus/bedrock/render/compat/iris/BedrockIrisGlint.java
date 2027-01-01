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
package com.viaversion.viafabricplus.bedrock.render.compat.iris;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import io.github.douira.glsl_transformer.ast.node.TranslationUnit;
import io.github.douira.glsl_transformer.ast.node.abstract_node.ASTNode;
import io.github.douira.glsl_transformer.ast.node.external_declaration.FunctionDefinition;
import io.github.douira.glsl_transformer.ast.node.statement.CompoundStatement;
import io.github.douira.glsl_transformer.ast.node.type.qualifier.StorageQualifier.StorageType;
import io.github.douira.glsl_transformer.ast.transform.ASTInjectionPoint;
import io.github.douira.glsl_transformer.ast.transform.ASTParser;
import io.github.douira.glsl_transformer.util.Type;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.BitSet;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.pipeline.transform.parameter.Parameters;
import net.irisshaders.iris.pipeline.transform.parameter.VanillaParameters;
import net.irisshaders.iris.pipeline.transform.transformer.VaryingTransformer;
import net.irisshaders.iris.pipeline.transform.transformer.CommonTransformer;
import org.lwjgl.opengl.GL33C;

/** Supplies native radiance through Iris's combined-glint API, retaining pack composition. */
public final class BedrockIrisGlint {

    public static final String SAMPLER = "BedrockGlintTexture";
    public static final int UNIT = 4;
    public static final String UNIFORM = "BedrockGlintInfo";
    // Iris owns slots zero through six, including Minecraft push constants.
    public static final int FIRST_UNIFORM_BINDING = 7;
    public static final String LIGHTMAP = "BedrockGlintLightmap";
    public static final int LIGHTMAP_UNIT = 2;
    private static final String LIGHTING = "vfpb_GlintLighting";
    private static final String UV = "iris_bedrock_GlintUv";
    private static final String LIGHT = "iris_bedrock_GlintLight";
    private static final String LIBRARY = library();

    private BedrockIrisGlint() {
    }

    public static Lighting lighting(final RenderPipeline pipeline) {
        final var flags = pipeline.getShaderDefines().flags();
        return !flags.contains("GLINT_LIGHTMAP") ? Lighting.EXPLICIT
                : flags.contains("IGNORE_LIGHTING") ? Lighting.UNLIT : Lighting.LIGHTMAP;
    }

    /** Iris ignores unknown uniform-buffer descriptions unless both sides receive an explicit binding. */
    public static int bindUniform(final int program) {
        final int block = GL33C.glGetUniformBlockIndex(program, UNIFORM);
        if (block == GL33C.GL_INVALID_INDEX) {
            return -1;
        }
        final var used = new BitSet();
        used.set(0, FIRST_UNIFORM_BINDING);
        final int blocks = GL33C.glGetProgrami(program, GL33C.GL_ACTIVE_UNIFORM_BLOCKS);
        for (int index = 0; index < blocks; index++) {
            if (index != block) {
                used.set(GL33C.glGetActiveUniformBlocki(
                    program, index, GL33C.GL_UNIFORM_BLOCK_BINDING));
            }
        }
        final int binding = used.nextClearBit(FIRST_UNIFORM_BINDING);
        if (binding >= GL33C.glGetInteger(GL33C.GL_MAX_UNIFORM_BUFFER_BINDINGS)) {
            throw new IllegalStateException("No free native glint uniform-buffer binding");
        }
        GL33C.glUniformBlockBinding(program, block, binding);
        return binding;
    }

    /** A source specialization is part of Iris's transform-cache identity, not thread-local compile state. */
    public static String specialize(final String source, final Lighting lighting) {
        if (source == null) {
            return null;
        }
        return source + "\nconst int " + LIGHTING + " = " + lighting.shaderValue + ";\n";
    }

    public static void transform(final ASTParser parser, final TranslationUnit tree, final Parameters parameters) {
        if (!(parameters instanceof VanillaParameters vanilla)
                || !tree.getRoot().identifierIndex.has(LIGHTING)) {
            return;
        }
        if (parameters.type == PatchShaderType.VERTEX || parameters.type == PatchShaderType.FRAGMENT) {
            final var library = parser.parseTranslationUnit(tree.getRoot(), "#version 330 core\n" + LIBRARY);
            final var declarations = new ArrayList<>(library.getChildren());
            declarations.forEach(ASTNode::detach);
            tree.injectNodes(ASTInjectionPoint.BEFORE_DECLARATIONS, declarations);
        }
        if (parameters.type == PatchShaderType.VERTEX) {
            CommonTransformer.addIfNotExists(tree.getRoot(), parser, tree, "iris_UV2", Type.I32VEC2, StorageType.IN);
            tree.parseAndInjectNode(parser, ASTInjectionPoint.BEFORE_DECLARATIONS, "uniform sampler2D " + LIGHTMAP + ";");
            tree.parseAndInjectNode(parser, ASTInjectionPoint.BEFORE_DECLARATIONS, "void iris_bedrock_CaptureGlint();");
            tree.prependMainFunctionBody(parser, "iris_bedrock_CaptureGlint();");
            tree.parseAndInjectNode(parser, ASTInjectionPoint.END, """
                void iris_bedrock_CaptureGlint() {
                    iris_bedrock_GlintUv = vec4(
                        bedrock_glint_uv(iris_UV0, BedrockGlintAnimation.x, BedrockGlintAnimation.z),
                        bedrock_glint_uv(iris_UV0, BedrockGlintAnimation.y, BedrockGlintAnimation.w));
                    iris_bedrock_GlintLight = vec3(1.0);
                    if (vfpb_GlintLighting != 0) {
                        iris_bedrock_GlintLight = iris_transforms.ColorModulator.rgb;
                        if (vfpb_GlintLighting == 1) {
                            iris_bedrock_GlintLight *= texture(BedrockGlintLightmap,
                                clamp(vec2(iris_UV2) / 256.0 + 0.5 / 16.0,
                                      vec2(0.5 / 16.0), vec2(15.5 / 16.0))).rgb;
                        }
                    }
                }
                """);
        } else if (parameters.type == PatchShaderType.FRAGMENT) {
            tree.parseAndInjectNodes(parser, ASTInjectionPoint.BEFORE_DECLARATIONS,
                    "uniform sampler2D " + SAMPLER + ";", "vec3 iris_bedrock_SampleGlint();");
            for (final var function : tree.getRoot().nodeIndex.getStream(FunctionDefinition.class).toList()) {
                final String name = function.getFunctionPrototype().getName().getName();
                if (name.equals("mc_sampleGlint") || name.equals("mc_hasGlint")) {
                    function.setBody((CompoundStatement) parser.parseStatement(tree.getRoot(),
                            name.equals("mc_hasGlint") ? "{ return true; }" : "{ return iris_bedrock_SampleGlint(); }"));
                }
            }
            tree.parseAndInjectNode(parser, ASTInjectionPoint.END, """
                vec3 iris_bedrock_SampleGlint() {
                    vec3 first = texture(BedrockGlintTexture, fract(iris_bedrock_GlintUv.xy)).rgb;
                    vec3 second = texture(BedrockGlintTexture, fract(iris_bedrock_GlintUv.zw)).rgb;
                    vec3 light = BedrockGlintTileLight.rgb;
                    if (vfpb_GlintLighting != 0) light *= iris_bedrock_GlintLight;
                    vec3 radiance = (first + second) * BedrockGlintColor.rgb * light;
                    return radiance * radiance;
                }
                """);
        }
        VaryingTransformer.add(parser, tree, vanilla, Type.F32VEC4, UV);
        VaryingTransformer.add(parser, tree, vanilla, Type.F32VEC3, LIGHT);
    }

    private static String library() {
        try (var stream = BedrockIrisGlint.class.getResourceAsStream(
                "/assets/viafabricplus-bedrock/shaders/include/bedrock_glint.glsl")) {
            if (stream == null) {
                throw new IOException("Missing native glint shader library");
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (final IOException failure) {
            throw new ExceptionInInitializerError(failure);
        }
    }

    public enum Lighting {
        EXPLICIT(0), LIGHTMAP(1), UNLIT(2);

        private final int shaderValue;

        Lighting(final int shaderValue) {
            this.shaderValue = shaderValue;
        }
    }

}
