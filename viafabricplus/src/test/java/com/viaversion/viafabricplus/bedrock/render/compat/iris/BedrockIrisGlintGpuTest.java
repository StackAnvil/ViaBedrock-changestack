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

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorGlint;
import com.viaversion.viafabricplus.bedrock.render.EglTestContext;
import io.github.douira.glsl_transformer.ast.transform.JobParameters;
import io.github.douira.glsl_transformer.ast.query.RootSupplier;
import io.github.douira.glsl_transformer.ast.transform.SingleASTTransformer;
import io.github.douira.glsl_transformer.util.Type;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import net.irisshaders.iris.gl.blending.AlphaTest;
import net.irisshaders.iris.gl.state.ShaderAttributeInputs;
import net.irisshaders.iris.pipeline.transform.Patch;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.pipeline.transform.parameter.VanillaParameters;
import net.irisshaders.iris.pipeline.transform.transformer.GlintTransformer;
import net.irisshaders.iris.pipeline.transform.transformer.VaryingTransformer;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.lwjgl.system.MemoryStack;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL33C.*;

@EnabledIfEnvironmentVariable(named = "STACKANVIL_IRIS_ALPHA_GPU_TESTS", matches = "1")
@EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_GLINT_SHADER_CASES", matches = ".+")
final class BedrockIrisGlintGpuTest {

    @Test
    void retainsBothNativeUvTransformsIndependentlyOfShaderPackCoordinates() throws IOException {
        final var cases = JsonParser.parseString(Files.readString(
                Path.of(System.getenv("STACKANVIL_NATIVE_GLINT_SHADER_CASES")))).getAsJsonObject().getAsJsonArray("cases");
        EglTestContext.run(() -> {
            final int vao = glGenVertexArrays();
            final int constants = glGenBuffers();
            final int output = glGenBuffers();
            final int packConstants = glGenBuffers();
            glBindVertexArray(vao);
            final int program = program(0, "iris_bedrock_GlintUv", "packUv");
            try {
                glUseProgram(program);
                try (var stack = MemoryStack.stackPush()) {
                    final var extras = stack.malloc(16);
                    extras.asFloatBuffer().put(new float[] {.01F, .02F, .03F, 1F});
                    uniform(program, "PackExtras", packConstants, 7, extras);
                }
                glBindBuffer(GL_TRANSFORM_FEEDBACK_BUFFER, output);
                glBufferData(GL_TRANSFORM_FEEDBACK_BUFFER, 24, GL_STREAM_READ);
                glBindBufferBase(GL_TRANSFORM_FEEDBACK_BUFFER, 0, output);
                glEnable(GL_RASTERIZER_DISCARD);
                int compared = 0;
                for (final var entry : cases) {
                    final var control = entry.getAsJsonObject();
                    if (!control.get("stage").getAsString().equals("Vertex")) {
                        continue;
                    }
                    try (var stack = MemoryStack.stackPush()) {
                        final float[] uv = floats(control, "uv");
                        final float[] animation = floats(control, "animation");
                        final float[] scale = floats(control, "scale");
                        final float[] expected = floats(control, "expected");
                        glVertexAttrib2f(0, uv[0], uv[1]);
                        final var state = new BedrockActorGlint(animation[0], animation[1], animation[2], animation[3],
                                scale[0], scale[1], 1, 1, 1, 1, 1, 1, 1, 1);
                        final var bytes = stack.malloc(BedrockActorGlint.UNIFORM_SIZE);
                        state.write(bytes);
                        bytes.flip();
                        uniform(program, "BedrockGlintInfo", constants, 2, bytes);
                        glBeginTransformFeedback(GL_POINTS);
                        glDrawArrays(GL_POINTS, 0, 1);
                        glEndTransformFeedback();
                        final var actual = stack.mallocFloat(6);
                        glBindBuffer(GL_TRANSFORM_FEEDBACK_BUFFER, output);
                        glGetBufferSubData(GL_TRANSFORM_FEEDBACK_BUFFER, 0, actual);
                        for (int i = 0; i < 4; i++) {
                            assertEquals(expected[i], actual.get(i), .000003F, control::toString);
                        }
                        assertEquals(.75F, actual.get(4), .000001F);
                        assertEquals(.5F, actual.get(5), .000001F);
                        compared++;
                    }
                }
                assertEquals(648, compared);
                assertEquals(GL_NO_ERROR, glGetError());
            } finally {
                glDisable(GL_RASTERIZER_DISCARD);
                glBindBufferBase(GL_TRANSFORM_FEEDBACK_BUFFER, 0, 0);
                glUseProgram(0);
                glDeleteProgram(program);
                glBindVertexArray(0);
                glDeleteVertexArrays(vao);
                glDeleteBuffers(constants);
                glDeleteBuffers(output);
                glDeleteBuffers(packConstants);
            }
        });
    }

    @Test
    void suppliesNativeRadianceThroughThePackApiAndKeepsJavaGlintIndependent() throws IOException {
        final var cases = JsonParser.parseString(Files.readString(
                Path.of(System.getenv("STACKANVIL_NATIVE_GLINT_SHADER_CASES")))).getAsJsonObject().getAsJsonArray("cases");
        EglTestContext.run(() -> {
            final int vao = glGenVertexArrays();
            final int glint = glGenTextures();
            final int lightmap = glGenTextures();
            final int packLight = glGenTextures();
            final int target = glGenTextures();
            final int framebuffer = glGenFramebuffers();
            final int dynamic = glGenBuffers();
            final int constants = glGenBuffers();
            final int packConstants = glGenBuffers();
            glBindVertexArray(vao);
            glVertexAttrib2f(0, .25F, .5F);
            glVertexAttribI2i(1, 120, 200);
            glBindTexture(GL_TEXTURE_2D, target);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, 1, 1, 0, GL_RGBA, GL_FLOAT, 0L);
            glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, target, 0);
            assertEquals(GL_FRAMEBUFFER_COMPLETE, glCheckFramebufferStatus(GL_FRAMEBUFFER));
            glViewport(0, 0, 1, 1);
            glDisable(GL_DEPTH_TEST);
            glDisable(GL_BLEND);
            try {
                for (int mode : new int[] {-1, 0, 1, 2, -1}) {
                    final int program = program(mode);
                    try (var stack = MemoryStack.stackPush()) {
                        glUseProgram(program);
                        final var extras = stack.malloc(16);
                        extras.asFloatBuffer().put(new float[] {.01F, .02F, .03F, 1F});
                        uniform(program, "PackExtras", packConstants, 7, extras);
                        glUniform1i(glGetUniformLocation(program, BedrockIrisGlint.SAMPLER), BedrockIrisGlint.UNIT);
                        glUniform1i(glGetUniformLocation(program, "glintTexture"), BedrockIrisGlint.UNIT);
                        glUniform1i(glGetUniformLocation(program, "lightmap"), 1);
                        glUniform1i(glGetUniformLocation(program, BedrockIrisGlint.LIGHTMAP), BedrockIrisGlint.LIGHTMAP_UNIT);
                        texture(1, packLight, 1, stack.floats(.1F, .2F, .3F, 1F));
                        glUniform1f(glGetUniformLocation(program, "glintAlpha"), .4F);
                        int compared = 0;
                        for (final var entry : cases) {
                            final var control = entry.getAsJsonObject();
                            if (!control.get("stage").getAsString().equals("Fragment") || control.get("discarded").getAsBoolean()) {
                                continue;
                            }
                            try (var sample = MemoryStack.stackPush()) {
                                final float[] tint = floats(control, "glintColor");
                                final float[] tile = floats(control, "tileLight");
                                final var transforms = sample.calloc(160);
                                for (int i = 0; i < 4; i++) {
                                    transforms.putFloat(64 + i * 20, 1F);
                                }
                                for (int i = 0; i < 3; i++) {
                                    transforms.putFloat(128 + i * 4, mode == 2 ? tile[i] : 1F);
                                }
                                transforms.putFloat(140, 1F);
                                if (mode >= 0) {
                                    final var state = new BedrockActorGlint(0F, .5F, 0F, 0F, 1F, 1F,
                                            tint[0], tint[1], tint[2], tint[3], mode == 0 ? tile[0] : 1F,
                                            mode == 0 ? tile[1] : 1F, mode == 0 ? tile[2] : 1F, tile[3]);
                                    final var bytes = sample.malloc(BedrockActorGlint.UNIFORM_SIZE);
                                    state.write(bytes);
                                    bytes.flip();
                                    uniform(program, "BedrockGlintInfo", constants, 2, bytes);
                                }
                                final var samples = control.getAsJsonArray("samples");
                                final var texels = sample.mallocFloat(8);
                                for (int i = 0; i < 8; i++) {
                                    texels.put(i, samples.get(i / 4).getAsJsonArray().get(i % 4).getAsFloat());
                                }
                                uniform(program, "iris_DynamicTransforms", dynamic, 0, transforms);
                                texture(BedrockIrisGlint.UNIT, glint, 2, texels);
                                texture(2, lightmap, 1, sample.floats(mode == 1 ? tile[0] : .1F,
                                        mode == 1 ? tile[1] : .2F, mode == 1 ? tile[2] : .3F, 1F));
                                glDrawArrays(GL_TRIANGLES, 0, 3);
                                final var actual = sample.mallocFloat(4);
                                glReadPixels(0, 0, 1, 1, GL_RGBA, GL_FLOAT, actual);
                                final float[] base = floats(control, "base");
                                final float[] lighting = floats(control, "lighting");
                                final float[] overlay = floats(control, "overlay");
                                final float[] fog = floats(control, "fog");
                                final float[] expected = floats(control, "expected");
                                for (int channel = 0; channel < 3; channel++) {
                                    final float body = (base[channel] * (1F - overlay[3]) + overlay[channel] * overlay[3]) * lighting[channel];
                                    final float radiance = expected[channel] - (body * (1F - fog[3]) + fog[channel] * fog[3]);
                                    final float ordinary = samples.get(0).getAsJsonArray().get(channel).getAsFloat() * .4F;
                                    assertEquals((mode < 0 ? ordinary : radiance) + new float[] {.11F, .22F, .33F}[channel],
                                            actual.get(channel), .00001F, control::toString);
                                }
                                // Iris owns pack composition and alpha. The native API contributes RGB only.
                                assertEquals(.37F, actual.get(3), .000001F);
                                assertEquals(GL_NO_ERROR, glGetError());
                                compared++;
                            }
                        }
                        assertTrue(compared > 200);
                    } finally {
                        glUseProgram(0);
                        glDeleteProgram(program);
                    }
                }
            } finally {
                glBindFramebuffer(GL_FRAMEBUFFER, 0);
                glBindVertexArray(0);
                glDeleteVertexArrays(vao);
                glDeleteTextures(glint);
                glDeleteTextures(lightmap);
                glDeleteTextures(packLight);
                glDeleteTextures(target);
                glDeleteFramebuffers(framebuffer);
                glDeleteBuffers(dynamic);
                glDeleteBuffers(constants);
                glDeleteBuffers(packConstants);
            }
        });
    }

    private static int program(final int mode, final String... outputs) {
        final String vertex = """
            #version 330 core
            layout(location=0) in vec2 iris_UV0;
            layout(location=1) in ivec2 iris_UV2;
            layout(std140) uniform iris_DynamicTransforms {
                mat4 ModelViewMat; mat4 TextureMat; vec4 ColorModulator; vec3 ModelOffset;
            } iris_transforms;
            out vec2 packUv;
            void main() {
                packUv = vec2(.75, .5);
                vec2 position=vec2((gl_VertexID<<1)&2,gl_VertexID&2);
                gl_Position=vec4(position*2.0-1.0,0.0,1.0);
            }
            """;
        final String fragment = """
            #version 330 core
            uniform sampler2D lightmap;
            layout(std140) uniform PackExtras { vec4 packOffset; };
            out vec4 fragColor;
            void main() {
                vec3 glint = mc_hasGlint() ? mc_sampleGlint() : vec3(-1.0);
                fragColor=vec4(glint + texture(lightmap, vec2(.5)).rgb + packOffset.rgb, .37);
            }
            """;
        final int vs = shader(GL_VERTEX_SHADER, transformed(vertex, PatchShaderType.VERTEX, mode));
        final int fs = shader(GL_FRAGMENT_SHADER, transformed(fragment, PatchShaderType.FRAGMENT, mode));
        final int program = glCreateProgram();
        try {
            if (outputs.length != 0) {
                glTransformFeedbackVaryings(program, outputs, GL_INTERLEAVED_ATTRIBS);
            }
            glAttachShader(program, vs);
            glAttachShader(program, fs);
            glLinkProgram(program);
            assertEquals(GL_TRUE, glGetProgrami(program, GL_LINK_STATUS), glGetProgramInfoLog(program));
            return program;
        } finally {
            glDeleteShader(vs);
            glDeleteShader(fs);
        }
    }

    private static String transformed(final String source, final PatchShaderType type, final int mode) {
        final var inputs = new ShaderAttributeInputs(DefaultVertexFormat.ENTITY, false, false, true, false, false);
        assertTrue(inputs.hasOverlay() && inputs.isGlint());
        final var parameters = new VanillaParameters(Patch.VANILLA, new Object2ObjectOpenHashMap<>(), Set.of(),
                AlphaTest.ALWAYS, false, false, false, inputs, false, false);
        parameters.type = type;
        final var transformer = new SingleASTTransformer<JobParameters>();
        transformer.setTransformation(tree -> {
            GlintTransformer.transform(transformer, tree, tree.getRoot(), parameters);
            BedrockIrisGlint.transform(transformer, tree, parameters);
            VaryingTransformer.add(transformer, tree, parameters, Type.F32VEC2, "iris_glintCoord");
        });
        return transformer.transform(RootSupplier.PREFIX_UNORDERED_ED_EXACT, mode < 0 ? source : BedrockIrisGlint.specialize(source, BedrockIrisGlint.Lighting.values()[mode]));
    }

    private static int shader(final int type, final String source) {
        final int shader = glCreateShader(type);
        glShaderSource(shader, source);
        glCompileShader(shader);
        assertEquals(GL_TRUE, glGetShaderi(shader, GL_COMPILE_STATUS), glGetShaderInfoLog(shader));
        return shader;
    }

    private static void uniform(final int program, final String name, final int buffer, final int binding, final ByteBuffer bytes) {
        final int index = glGetUniformBlockIndex(program, name);
        if (index == GL_INVALID_INDEX) {
            return;
        }
        glBindBuffer(GL_UNIFORM_BUFFER, buffer);
        glBufferData(GL_UNIFORM_BUFFER, bytes, GL_STREAM_DRAW);
        if (name.equals(BedrockIrisGlint.UNIFORM)) {
            final int nativeBinding = BedrockIrisGlint.bindUniform(program);
            glBindBufferBase(GL_UNIFORM_BUFFER, nativeBinding, buffer);
        } else {
            glUniformBlockBinding(program, index, binding);
            glBindBufferBase(GL_UNIFORM_BUFFER, binding, buffer);
        }
    }

    private static void texture(final int unit, final int texture, final int width, final FloatBuffer pixels) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, texture);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, width, 1, 0, GL_RGBA, GL_FLOAT, pixels);
    }

    private static float[] floats(final JsonObject control, final String key) {
        final var values = control.getAsJsonArray(key);
        final float[] result = new float[values.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = values.get(i).getAsFloat();
        }
        return result;
    }

}
