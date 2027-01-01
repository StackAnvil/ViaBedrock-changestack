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

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.lwjgl.system.MemoryStack;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL33C.*;

/** Runs the production GLSL against independently executed target vertex and fragment controls. */
@EnabledIfEnvironmentVariable(named = "STACKANVIL_IRIS_ALPHA_GPU_TESTS", matches = "1")
final class BedrockActorGlintGpuTest {

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_GLINT_SHADER_CASES", matches = ".+")
    void matchesNativeDualUvAndPostFogGlintIncludingAbsoluteUnboundedAlpha() throws IOException {
        final var reference = JsonParser.parseString(Files.readString(
                Path.of(System.getenv("STACKANVIL_NATIVE_GLINT_SHADER_CASES")))).getAsJsonObject();
        final var cases = reference.getAsJsonArray("cases");
        EglTestContext.run(() -> {
            final int vao = glGenVertexArrays();
            glBindVertexArray(vao);
            try {
                assertEquals(648, verifyVertices(cases));
                assertEquals(960, verifyFragments(cases));
            } finally {
                glBindVertexArray(0);
                glDeleteVertexArrays(vao);
            }
        });
    }

    @Test
    void samplesEachVerticesLightWithoutFaceShadingOrVertexTint() {
        EglTestContext.run(() -> {
            final int vao = glGenVertexArrays();
            final int texture = glGenTextures();
            final int dynamic = glGenBuffers();
            final int output = glGenBuffers();
            glBindVertexArray(vao);
            try {
                glBindTexture(GL_TEXTURE_2D, texture);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
                try (var stack = MemoryStack.stackPush()) {
                    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, 2, 2, 0, GL_RGBA, GL_UNSIGNED_BYTE,
                            stack.bytes((byte) 31, (byte) 82, (byte) 204, (byte) 255,
                                    (byte) 199, (byte) 51, (byte) 12, (byte) 255,
                                    (byte) 55, (byte) 220, (byte) 71, (byte) 255,
                                    (byte) 241, (byte) 181, (byte) 99, (byte) 255));
                }
                for (int mode = 0; mode < 3; mode++) {
                    final boolean unlit = mode == 2;
                    final var pipeline = BedrockActorRenderTypes.selectGlintPipeline(BedrockActorMaterialDefinitions.Material.CUTOUT,
                            unlit, mode == 1, BedrockActorRenderTypes.GlintLighting.LIGHTMAP);
                    final String vertex = expand(resource("/assets/viafabricplus-bedrock/shaders/core/bedrock_actor.vsh"))
                            .replace("#version 330", "#version 330\n" + pipeline.getShaderDefines().asSourceDirectives());
                    final String[] outputs = unlit ? new String[] {"glintTileLight", "vertexColor"}
                            : new String[] {"glintTileLight", "vertexColor", "lightMapColor"};
                    final int program = program(vertex, "#version 330\nout vec4 color; void main(){color=vec4(1);}", outputs);
                    try (var stack = MemoryStack.stackPush()) {
                        glUseProgram(program);
                        final var transforms = stack.calloc(160);
                        transforms.putFloat(128, .2F).putFloat(132, .6F).putFloat(136, 1.5F).putFloat(140, 1F);
                        uniform(program, "DynamicTransforms", dynamic, 1, transforms);
                        glUniform1i(glGetUniformLocation(program, "Sampler1"), 0);
                        glUniform1i(glGetUniformLocation(program, "Sampler2"), 0);
                        glVertexAttribI2i(3, 0, 0);
                        glBindBuffer(GL_TRANSFORM_FEEDBACK_BUFFER, output);
                        glBufferData(GL_TRANSFORM_FEEDBACK_BUFFER, 44, GL_STREAM_READ);
                        glBindBufferBase(GL_TRANSFORM_FEEDBACK_BUFFER, 0, output);
                        final var result = stack.mallocFloat(11);
                        final var shades = new HashSet<Float>();
                        final var lights = new HashSet<Float>();
                        glEnable(GL_RASTERIZER_DISCARD);
                        for (final int[] uv : new int[][] {{0, 0}, {8, 8}, {16, 24}, {31, 55}, {120, 200}, {240, 240}, {-8, 8}, {248, 256}}) {
                            glVertexAttribI2i(4, uv[0], uv[1]);
                            float[] first = null;
                            for (final float[] normal : new float[][] {{0, 1, 0}, {0, -1, 0}, {1, 0, 0}, {0, 0, 1}}) {
                                glVertexAttrib3f(5, normal[0], normal[1], normal[2]);
                                for (float tint : new float[] {1F, .25F}) {
                                    glVertexAttrib4f(1, tint, tint, tint, 1F);
                                    glBeginTransformFeedback(GL_POINTS);
                                    glDrawArrays(GL_POINTS, 0, 1);
                                    glEndTransformFeedback();
                                    glBindBuffer(GL_TRANSFORM_FEEDBACK_BUFFER, output);
                                    glGetBufferSubData(GL_TRANSFORM_FEEDBACK_BUFFER, 0, result);
                                    final float[] value = {result.get(0), result.get(1), result.get(2)};
                                    if (first == null) {
                                        first = value;
                                    }
                                    for (int channel = 0; channel < 3; channel++) {
                                        assertEquals(first[channel], value[channel], .000002F);
                                        final float light = unlit ? 1F : result.get(7 + channel);
                                        assertEquals(light * new float[] {.2F, .6F, 1.5F}[channel], value[channel], .000002F);
                                    }
                                    shades.add(result.get(3));
                                    lights.add(result.get(0));
                                }
                            }
                        }
                        assertTrue(shades.size() > 2, "Face shading and vertex tint must vary in this control");
                        if (unlit) {
                            assertEquals(1, lights.size());
                        } else {
                            assertTrue(lights.size() > 1, "Different packed light must reach independent glint lighting");
                        }
                    } finally {
                        glDisable(GL_RASTERIZER_DISCARD);
                        glUseProgram(0);
                        glDeleteProgram(program);
                    }
                }
                assertEquals(GL_NO_ERROR, glGetError());
            } finally {
                glBindBufferBase(GL_TRANSFORM_FEEDBACK_BUFFER, 0, 0);
                glBindVertexArray(0);
                glDeleteVertexArrays(vao);
                glDeleteTextures(texture);
                glDeleteBuffers(dynamic);
                glDeleteBuffers(output);
            }
        });
    }

    private static int verifyVertices(final JsonArray cases) {
        final int program = program(source("/assets/viafabricplus-bedrock/shaders/core/bedrock_actor.vsh", true),
                "#version 330\nout vec4 color; void main(){color=vec4(1);}", "glintTexCoords", "texCoord0");
        final int constants = glGenBuffers();
        final int dynamic = glGenBuffers();
        final int output = glGenBuffers();
        int count = 0;
        try (var stack = MemoryStack.stackPush()) {
            glUseProgram(program);
            final var transforms = stack.calloc(160);
            // Deliberately nonidentity: GLINT must retain the original base UV.
            transforms.putFloat(64, 9F).putFloat(84, 7F).putFloat(112, 4F).putFloat(116, -3F);
            uniform(program, "DynamicTransforms", dynamic, 1, transforms);
            glBindBuffer(GL_TRANSFORM_FEEDBACK_BUFFER, output);
            glBufferData(GL_TRANSFORM_FEEDBACK_BUFFER, 24, GL_STREAM_READ);
            glBindBufferBase(GL_TRANSFORM_FEEDBACK_BUFFER, 0, output);
            glEnable(GL_RASTERIZER_DISCARD);
            for (final var entry : cases) {
                final var control = entry.getAsJsonObject();
                if (!control.get("stage").getAsString().equals("Vertex")) {
                    continue;
                }
                final float[] uv = floats(control, "uv");
                final float[] animation = floats(control, "animation");
                final float[] scale = floats(control, "scale");
                final var state = new BedrockActorGlint(animation[0], animation[1], animation[2], animation[3], scale[0], scale[1],
                        1, 1, 1, 0, 1, 1, 1, 1);
                try (var sample = MemoryStack.stackPush()) {
                    final var bytes = sample.malloc(BedrockActorGlint.UNIFORM_SIZE);
                    state.write(bytes);
                    bytes.flip();
                    uniform(program, "BedrockGlintInfo", constants, 2, bytes);
                    glVertexAttrib2f(2, uv[0], uv[1]);
                    glBeginTransformFeedback(GL_POINTS);
                    glDrawArrays(GL_POINTS, 0, 1);
                    glEndTransformFeedback();
                    final var actual = sample.mallocFloat(6);
                    glBindBuffer(GL_TRANSFORM_FEEDBACK_BUFFER, output);
                    glGetBufferSubData(GL_TRANSFORM_FEEDBACK_BUFFER, 0, actual);
                    final float[] expected = floats(control, "expected");
                    for (int i = 0; i < 4; i++) {
                        assertEquals(expected[i], actual.get(i), .000003F, control::toString);
                    }
                    assertEquals(uv[0], actual.get(4), .000001F);
                    assertEquals(uv[1], actual.get(5), .000001F);
                }
                count++;
            }
        } finally {
            glDisable(GL_RASTERIZER_DISCARD);
            glUseProgram(0);
            glBindBufferBase(GL_TRANSFORM_FEEDBACK_BUFFER, 0, 0);
            glDeleteBuffers(constants);
            glDeleteBuffers(dynamic);
            glDeleteBuffers(output);
            glDeleteProgram(program);
        }
        return count;
    }

    private static int verifyFragments(final JsonArray cases) {
        final String vertex = """
            #version 330
            #extension GL_ARB_separate_shader_objects : require
            uniform vec4 InputLighting, InputOverlay;
            uniform float InputDistance;
            uniform vec3 InputTileLight;
            layout(location=0) out float sphericalVertexDistance;
            layout(location=1) out float cylindricalVertexDistance;
            layout(location=2) out vec4 vertexColor;
            layout(location=4) out vec4 lightMapColor;
            layout(location=5) out vec4 overlayColor;
            layout(location=6) out vec2 texCoord0;
            layout(location=7) out vec4 glintTexCoords;
            layout(location=8) out vec3 glintTileLight;
            void main() {
                vec2 position=vec2((gl_VertexID<<1)&2,gl_VertexID&2);
                gl_Position=vec4(position*2.0-1.0,0.0,1.0);
                sphericalVertexDistance=InputDistance; cylindricalVertexDistance=InputDistance;
                vertexColor=InputLighting; lightMapColor=vec4(1); overlayColor=InputOverlay;
                texCoord0=vec2(0.5); glintTexCoords=vec4(-0.75,1.5,2.75,-0.5); glintTileLight=InputTileLight;
            }
            """;
        final int opaque = program(vertex, source("/assets/viafabricplus-bedrock/shaders/core/bedrock_actor.fsh", false));
        final int cutout = program(vertex, source("/assets/viafabricplus-bedrock/shaders/core/bedrock_actor.fsh", true));
        final int mappedOpaque = program(vertex, source("/assets/viafabricplus-bedrock/shaders/core/bedrock_actor.fsh", false, BedrockActorRenderTypes.GlintLighting.LIGHTMAP));
        final int mappedCutout = program(vertex, source("/assets/viafabricplus-bedrock/shaders/core/bedrock_actor.fsh", true, BedrockActorRenderTypes.GlintLighting.LIGHTMAP));
        final int framebuffer = glGenFramebuffers();
        final int color = glGenTextures();
        final int depth = glGenTextures();
        final int base = glGenTextures();
        final int glint = glGenTextures();
        final int constants = glGenBuffers();
        final int dynamic = glGenBuffers();
        final int fog = glGenBuffers();
        int count = 0;
        try {
            glBindTexture(GL_TEXTURE_2D, color);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, 1, 1, 0, GL_RGBA, GL_FLOAT, 0L);
            glBindTexture(GL_TEXTURE_2D, depth);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_DEPTH_COMPONENT32F, 1, 1, 0, GL_DEPTH_COMPONENT, GL_FLOAT, 0L);
            glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color, 0);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, depth, 0);
            assertEquals(GL_FRAMEBUFFER_COMPLETE, glCheckFramebufferStatus(GL_FRAMEBUFFER));
            glViewport(0, 0, 1, 1);
            glDisable(GL_BLEND);
            glEnable(GL_DEPTH_TEST);
            glDepthFunc(GL_LESS);
            glDepthMask(true);
            for (final boolean mapped : new boolean[] {false, true}) {
                for (final var entry : cases) {
                    final var control = entry.getAsJsonObject();
                    if (!control.get("stage").getAsString().equals("Fragment")) {
                        continue;
                    }
                    try (var stack = MemoryStack.stackPush()) {
                        final int program = control.get("family").getAsString().equals("AlphaTestGlint")
                                ? mapped ? mappedCutout : cutout : mapped ? mappedOpaque : opaque;
                        glUseProgram(program);
                        final float[] lighting = floats(control, "lighting");
                        final float[] overlay = floats(control, "overlay");
                        glUniform4f(glGetUniformLocation(program, "InputLighting"), lighting[0], lighting[1], lighting[2], 1);
                        // Java's hurt overlay uses inverse alpha relative to the native supplied overlay.
                        glUniform4f(glGetUniformLocation(program, "InputOverlay"), overlay[0], overlay[1], overlay[2], 1 - overlay[3]);
                        final float[] nativeFog = floats(control, "fog");
                        final float[] tint = floats(control, "glintColor");
                        final float[] tile = floats(control, "tileLight");
                        glUniform1f(glGetUniformLocation(program, "InputDistance"), nativeFog[3]);
                        final var fogBytes = stack.calloc(48);
                        for (int i = 0; i < 3; i++) {
                            fogBytes.putFloat(i * 4, nativeFog[i]);
                        }
                        fogBytes.putFloat(12, 1).putFloat(20, 1).putFloat(28, 1);
                        uniform(program, "Fog", fog, 0, fogBytes);
                        final var dynamicBytes = stack.calloc(160);
                        for (int i = 0; i < 4; i++) {
                            dynamicBytes.putFloat(128 + i * 4, 1);
                        }
                        uniform(program, "DynamicTransforms", dynamic, 1, dynamicBytes);
                        glUniform3f(glGetUniformLocation(program, "InputTileLight"), tile[0], tile[1], tile[2]);
                        final var state = new BedrockActorGlint(0, 0, 0, 0, 1, 1,
                                tint[0], tint[1], tint[2], tint[3], mapped ? 1F : tile[0], mapped ? 1F : tile[1], mapped ? 1F : tile[2], tile[3]);
                        final var bytes = stack.malloc(BedrockActorGlint.UNIFORM_SIZE);
                        state.write(bytes);
                        bytes.flip();
                        uniform(program, "BedrockGlintInfo", constants, 2, bytes);
                        texture(program, "Sampler0", base, 0, stack.floats(floats(control, "base")), 1);
                        final var samples = control.getAsJsonArray("samples");
                        final var texels = stack.mallocFloat(8);
                        for (int i = 0; i < 8; i++) {
                            texels.put(i, samples.get(i / 4).getAsJsonArray().get(i % 4).getAsFloat());
                        }
                        texture(program, "BedrockGlintTexture", glint, 1, texels, 2);
                        glClearColor(.8F, .6F, .4F, 1);
                        glClearDepth(1);
                        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
                        glDrawArrays(GL_TRIANGLES, 0, 3);
                        final var pixel = stack.mallocFloat(4);
                        final var depthPixel = stack.mallocFloat(1);
                        glReadPixels(0, 0, 1, 1, GL_RGBA, GL_FLOAT, pixel);
                        glReadPixels(0, 0, 1, 1, GL_DEPTH_COMPONENT, GL_FLOAT, depthPixel);
                        final boolean discarded = control.get("discarded").getAsBoolean();
                        final float[] expected = discarded ? new float[] {.8F, .6F, .4F, 1} : floats(control, "expected");
                        for (int i = 0; i < 4; i++) {
                            assertEquals(expected[i], pixel.get(i), .000003F, control::toString);
                        }
                        assertEquals(discarded ? 1 : .5F, depthPixel.get(0), .000001F, control::toString);
                        assertEquals(GL_NO_ERROR, glGetError());
                        count++;
                    }
                }
            }
        } finally {
            glUseProgram(0);
            glBindFramebuffer(GL_FRAMEBUFFER, 0);
            glDeleteFramebuffers(framebuffer);
            glDeleteTextures(color);
            glDeleteTextures(depth);
            glDeleteTextures(base);
            glDeleteTextures(glint);
            glDeleteBuffers(constants);
            glDeleteBuffers(dynamic);
            glDeleteBuffers(fog);
            glDeleteProgram(opaque);
            glDeleteProgram(cutout);
            glDeleteProgram(mappedOpaque);
            glDeleteProgram(mappedCutout);
        }
        return count;
    }

    private static void texture(final int program, final String name, final int texture, final int unit,
                                final FloatBuffer pixels, final int width) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, texture);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, width, 1, 0, GL_RGBA, GL_FLOAT, pixels);
        glUniform1i(glGetUniformLocation(program, name), unit);
    }

    private static void uniform(final int program, final String name, final int buffer, final int binding, final ByteBuffer bytes) {
        final int index = glGetUniformBlockIndex(program, name);
        if (index == GL_INVALID_INDEX) {
            return;
        }
        glBindBuffer(GL_UNIFORM_BUFFER, buffer);
        glBufferData(GL_UNIFORM_BUFFER, bytes, GL_STREAM_DRAW);
        glBindBufferBase(GL_UNIFORM_BUFFER, binding, buffer);
        glUniformBlockBinding(program, index, binding);
    }

    private static float[] floats(final JsonObject control, final String name) {
        final var values = control.getAsJsonArray(name);
        final float[] result = new float[values.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = values.get(i).getAsFloat();
        }
        return result;
    }

    private static String source(final String path, final boolean cutout) {
        return source(path, cutout, BedrockActorRenderTypes.GlintLighting.EXPLICIT);
    }

    private static String source(final String path, final boolean cutout, final BedrockActorRenderTypes.GlintLighting lighting) {
        final var material = new BedrockActorMaterialDefinitions.Material(cutout, false, false, false, false, false, BedrockActorDepth.DEFAULT);
        final var pipeline = BedrockActorRenderTypes.selectGlintPipeline(material, false, false, lighting);
        return expand(resource(path)).replace("#version 330", "#version 330\n" + pipeline.getShaderDefines().asSourceDirectives());
    }

    private static String expand(final String source) {
        final var pattern = Pattern.compile("#include <([^:>]+):([^>]+)>");
        final var matcher = pattern.matcher(source);
        return matcher.replaceAll(match -> Matcher.quoteReplacement(expand(resource(
                "/assets/" + match.group(1) + "/shaders/include/" + match.group(2)))));
    }

    private static String resource(final String path) {
        try (var input = BedrockActorGlintGpuTest.class.getResourceAsStream(path)) {
            assertNotNull(input, path);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (final IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private static int program(final String vertex, final String fragment, final String... outputs) {
        final int vs = shader(GL_VERTEX_SHADER, vertex);
        final int fs = shader(GL_FRAGMENT_SHADER, fragment);
        final int program = glCreateProgram();
        try {
            glAttachShader(program, vs);
            glAttachShader(program, fs);
            if (outputs.length != 0) {
                glTransformFeedbackVaryings(program, outputs, GL_INTERLEAVED_ATTRIBS);
            }
            glLinkProgram(program);
            assertEquals(GL_TRUE, glGetProgrami(program, GL_LINK_STATUS), glGetProgramInfoLog(program));
            return program;
        } finally {
            glDeleteShader(vs);
            glDeleteShader(fs);
        }
    }

    private static int shader(final int type, final String source) {
        final int shader = glCreateShader(type);
        glShaderSource(shader, source);
        glCompileShader(shader);
        assertEquals(GL_TRUE, glGetShaderi(shader, GL_COMPILE_STATUS), glGetShaderInfoLog(shader));
        return shader;
    }

}
