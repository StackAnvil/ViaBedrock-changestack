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

import io.github.douira.glsl_transformer.ast.node.TranslationUnit;
import io.github.douira.glsl_transformer.ast.node.abstract_node.ASTNode;
import io.github.douira.glsl_transformer.ast.transform.ASTInjectionPoint;
import io.github.douira.glsl_transformer.ast.transform.ASTParser;
import io.github.douira.glsl_transformer.ast.transform.JobParameters;
import io.github.douira.glsl_transformer.ast.transform.SingleASTTransformer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.pipeline.transform.parameter.Parameters;
import net.irisshaders.iris.pipeline.transform.parameter.VanillaParameters;

/** Native coverage uses the original actor texture, before shader-pack color or UV changes. */
public final class BedrockIrisAlpha {

    public static final String ENABLED = "iris_bedrock_AlphaEnabled";
    public static final String REFERENCE = "iris_bedrock_AlphaReference";
    public static final String SAMPLER = "iris_bedrock_SourceTexture";
    public static final String PLAYER_FADE = "iris_bedrock_PlayerFade";
    private static final String DEPTH = "iris_bedrock_PlayerDepth";
    private static final String FADE_LIBRARY = fadeLibrary();
    private static final String UV = "iris_bedrock_SourceUv";

    private BedrockIrisAlpha() {
    }

    public static boolean supports(final Parameters parameters) {
        // Extra stages need their own varying transport. Do not create an unlinked interface.
        return parameters instanceof VanillaParameters vanilla && vanilla.inputs.hasTex()
            && !vanilla.isClouds() && !vanilla.hasGeometry && !vanilla.hasTesselation;
    }

    public static String javaAlphaTest(final String expression) {
        return "if (" + ENABLED + " == 0) {\n" + expression + "\n}\n";
    }

    public static void transform(final ASTParser parser, final TranslationUnit tree, final Parameters parameters) {
        if (!supports(parameters)) {
            return;
        }
        if (parameters.type == PatchShaderType.VERTEX) {
            vertex(parser, tree, "iris_UV0", "iris_Position", "iris_transforms.ModelViewMat");
        } else if (parameters.type == PatchShaderType.FRAGMENT) {
            fragment(parser, tree);
        }
    }

    public static String fallback(final String source, final boolean vertex) {
        final var transformer = new SingleASTTransformer<JobParameters>();
        transformer.setTransformation(tree -> {
            if (vertex) {
                vertex(transformer, tree, "UV0", "Position", "ModelViewMat");
            } else {
                fragment(transformer, tree);
            }
        });
        return transformer.transform(source);
    }

    private static void vertex(final ASTParser parser, final TranslationUnit tree, final String attribute,
                               final String position, final String matrix) {
        if (!tree.getRoot().identifierIndex.has(position)) {
            tree.parseAndInjectNode(parser, ASTInjectionPoint.BEFORE_DECLARATIONS, "in vec3 " + position + ";");
        }
        if (matrix.startsWith("iris_transforms.") && !tree.getRoot().identifierIndex.has("iris_transforms")) {
            tree.parseAndInjectNode(parser, ASTInjectionPoint.BEFORE_DECLARATIONS, """
                layout(std140) uniform iris_DynamicTransforms {
                    mat4 ModelViewMat; mat4 TextureMat; vec4 ColorModulator; vec3 ModelOffset;
                } iris_transforms;
                """);
        } else if (matrix.equals("ModelViewMat") && !tree.getRoot().identifierIndex.has(matrix)) {
            tree.parseAndInjectNode(parser, ASTInjectionPoint.BEFORE_DECLARATIONS, "uniform mat4 ModelViewMat;");
        }
        tree.parseAndInjectNodes(parser, ASTInjectionPoint.BEFORE_DECLARATIONS,
                "out vec2 " + UV + ";", "out float " + DEPTH + ";");
        tree.prependMainFunctionBody(parser, DEPTH + " = -(" + matrix + " * vec4(" + position + ", 1.0)).z;");
        tree.prependMainFunctionBody(parser, UV + " = " + attribute + ";");
    }

    private static void fragment(final ASTParser parser, final TranslationUnit tree) {
        BedrockIrisMaskedTexture.transform(parser, tree);
        tree.parseAndInjectNodes(parser, ASTInjectionPoint.BEFORE_DECLARATIONS,
            "in vec2 " + UV + ";",
            "in float " + DEPTH + ";",
            "uniform int " + PLAYER_FADE + ";",
            "uniform int " + ENABLED + ";",
            "uniform float " + REFERENCE + ";",
            "uniform sampler2D " + SAMPLER + ";");
        final var library = parser.parseTranslationUnit(tree.getRoot(), "#version 330 core\n" + FADE_LIBRARY);
        final var declarations = new ArrayList<>(library.getChildren());
        declarations.forEach(ASTNode::detach);
        tree.injectNodes(ASTInjectionPoint.BEFORE_DECLARATIONS, declarations);
        tree.prependMainFunctionBody(parser, "if (" + PLAYER_FADE
                + " != 0 && !bedrock_player_visible(" + DEPTH + ", gl_FragCoord.xy)) discard;");
        tree.prependMainFunctionBody(parser, "if (" + ENABLED + " != 0 && !(iris_bedrock_Compose(texture("
            + SAMPLER + ", " + UV + "), texture(" + BedrockIrisMaskedTexture.SAMPLER + ", " + UV + ")).a > " + REFERENCE + ")) { discard; }");
    }

    private static String fadeLibrary() {
        try (var input = BedrockIrisAlpha.class.getResourceAsStream(
                "/assets/viafabricplus-bedrock/shaders/include/bedrock_player_fade.glsl")) {
            if (input == null) {
                throw new IllegalStateException("Missing native player fade shader");
            }
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (final IOException failure) {
            throw new IllegalStateException(failure);
        }
    }

}
