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
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.lwjgl.system.MemoryStack;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL33C.*;

/** Compares real fragment pixels and depth against externally captured target shader controls. */
@EnabledIfEnvironmentVariable(named = "STACKANVIL_IRIS_ALPHA_GPU_TESTS", matches = "1")
@EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_ACTOR_MATERIALS", matches = ".+")
final class BedrockActorMaterialsGpuTest {

    @Test
    void matchesNativeOpaqueAndAlphaTestFragmentsWithoutDiscardingOpaqueDepth() throws IOException {
        final var reference = JsonParser.parseString(Files.readString(
                Path.of(System.getenv("STACKANVIL_NATIVE_ACTOR_MATERIALS")))).getAsJsonObject();
        final var cases = reference.getAsJsonArray("cases");
        assertEquals(672, cases.size());
        EglTestContext.run(() -> verify(cases));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_MASKED_MATERIALS", matches = ".+")
    void matchesNativeMaskedOverwriteColorDiscardAndDepth() throws IOException {
        final var reference = JsonParser.parseString(Files.readString(
                Path.of(System.getenv("STACKANVIL_NATIVE_MASKED_MATERIALS")))).getAsJsonObject();
        final var cases = reference.getAsJsonArray("cases");
        assertEquals(512, cases.size());
        EglTestContext.run(() -> verify(cases));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_MASKED_MATERIALS", matches = ".+")
    void retainsGuiCoverageWithoutReusingTextureAlphaAsOpacity() throws IOException {
        final var cases = new JsonArray();
        for (final String variable : new String[] {"STACKANVIL_NATIVE_ACTOR_MATERIALS", "STACKANVIL_NATIVE_MASKED_MATERIALS"}) {
            final var controls = JsonParser.parseString(Files.readString(Path.of(System.getenv(variable))))
                    .getAsJsonObject().getAsJsonArray("cases");
            for (final var element : controls) {
                for (final float opacity : new float[] {0F, .25F, 1F}) {
                    final var control = element.getAsJsonObject().deepCopy();
                    control.getAsJsonArray("vertex").set(3, new JsonPrimitive(opacity));
                    cases.add(control);
                }
            }
        }
        EglTestContext.run(() -> verify(cases, true));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_TINT_MATERIALS", matches = ".+")
    void matchesNativeColorMaskAlphaTintLightingFogAndDepth() throws IOException {
        final var reference = JsonParser.parseString(Files.readString(
                Path.of(System.getenv("STACKANVIL_NATIVE_TINT_MATERIALS")))).getAsJsonObject();
        final var cases = reference.getAsJsonArray("cases");
        assertEquals(1344, cases.size());
        final var writes = new JsonArray();
        for (final var sample : cases) {
            writes.add(sample);
            final var noAlpha = sample.getAsJsonObject().deepCopy();
            noAlpha.addProperty("alphaWrite", false);
            writes.add(noAlpha);
        }
        EglTestContext.run(() -> verify(writes));
    }

    private static void verify(final JsonArray cases) {
        verify(cases, false);
    }

    private static void verify(final JsonArray cases, final boolean gui) {
        final int vao = glGenVertexArrays();
        final int framebuffer = glGenFramebuffers();
        final int color = glGenTextures();
        final int depth = glGenTextures();
        final int source = glGenTextures();
        final int secondary = glGenTextures();
        final int fog = glGenBuffers();
        final int dynamic = glGenBuffers();
        final int tint = glGenBuffers();
        final var programs = new HashMap<RenderPipeline, Integer>();
        try {
            glBindVertexArray(vao);
            glBindTexture(GL_TEXTURE_2D, color);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, 1, 1, 0, GL_RGBA, GL_FLOAT, 0L);
            glBindTexture(GL_TEXTURE_2D, depth);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_DEPTH_COMPONENT32F, 1, 1, 0, GL_DEPTH_COMPONENT, GL_FLOAT, 0L);
            glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color, 0);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, depth, 0);
            assertEquals(GL_FRAMEBUFFER_COMPLETE, glCheckFramebufferStatus(GL_FRAMEBUFFER));
            glViewport(0, 0, 1, 1);
            if (gui) {
                glEnable(GL_BLEND);
                glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            } else {
                glDisable(GL_BLEND);
            }
            glEnable(GL_DEPTH_TEST);
            glDepthFunc(GL_LESS);
            glDepthMask(true);
            for (final var element : cases) {
                final var control = element.getAsJsonObject();
                final boolean masked = control.has("secondary");
                final var material = new BedrockActorMaterialDefinitions.Material(masked || control.get("alphaTest").getAsBoolean(),
                        false, !masked && control.get("emissive").getAsBoolean(), false, masked, false, BedrockActorDepth.DEFAULT, control.has("tint"),
                        !control.has("alphaWrite") || control.get("alphaWrite").getAsBoolean());
                final var pipeline = gui ? BedrockActorRenderTypes.selectGuiPipeline(material,
                        !masked && control.get("ignoreLighting").getAsBoolean()) : BedrockActorRenderTypes.selectPipeline(material,
                        !masked && control.get("ignoreLighting").getAsBoolean(), false);
                final int program = programs.computeIfAbsent(pipeline, BedrockActorMaterialsGpuTest::program);
                glUseProgram(program);
                vector(program, "inputVertex", floats(control, "vertex"));
                vector(program, "inputLightmap", floats(control, "lightmap"));
                vector(program, "inputOverlay", floats(control, "overlay"));
                final float[] fogInput = floats(control, "fog");
                final float[] modulator = floats(control, "modulator");
                glUniform1f(glGetUniformLocation(program, "inputDistance"), fogInput[3]);
                try (var stack = MemoryStack.stackPush()) {
                    final var fogBytes = stack.callocFloat(12);
                    fogBytes.put(0, fogInput[0]).put(1, fogInput[1]).put(2, fogInput[2]).put(3, 1F);
                    fogBytes.put(5, 1F).put(7, 1F);
                    buffer(program, "Fog", fog, 0, fogBytes);
                    final var dynamicBytes = stack.callocFloat(40);
                    for (int i = 0; i < 4; i++) {
                        dynamicBytes.put(32 + i, modulator[i]);
                    }
                    buffer(program, "DynamicTransforms", dynamic, 1, dynamicBytes);
                    if (control.has("tint")) {
                        buffer(program, "BedrockTintInfo", tint, 2, stack.floats(floats(control, "tint")));
                    }
                    glActiveTexture(GL_TEXTURE0);
                    glBindTexture(GL_TEXTURE_2D, source);
                    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
                    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
                    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, 1, 1, 0, GL_RGBA, GL_FLOAT,
                            stack.floats(floats(control, masked ? "primary" : "texture")));
                    glUniform1i(glGetUniformLocation(program, "Sampler0"), 0);
                    if (masked) {
                        glActiveTexture(GL_TEXTURE1);
                        glBindTexture(GL_TEXTURE_2D, secondary);
                        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
                        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
                        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, 1, 1, 0, GL_RGBA, GL_FLOAT,
                                stack.floats(floats(control, "secondary")));
                        glUniform1i(glGetUniformLocation(program, "BedrockMaskTexture"), 1);
                    }
                    glColorMask(true, true, true, true);
                    if (gui) {
                        glClearColor(0, 0, 0, 0);
                    } else {
                        glClearColor(.8F, .6F, .4F, 1F);
                    }
                    glClearDepth(1);
                    glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
                    final var writeMask = pipeline.getColorTargetStates().getFirst();
                    glColorMask(writeMask.writeRed(), writeMask.writeGreen(), writeMask.writeBlue(), writeMask.writeAlpha());
                    glDrawArrays(GL_TRIANGLES, 0, 3);
                    final var pixel = stack.mallocFloat(4);
                    final var depthPixel = stack.mallocFloat(1);
                    glReadPixels(0, 0, 1, 1, GL_RGBA, GL_FLOAT, pixel);
                    glReadPixels(0, 0, 1, 1, GL_DEPTH_COMPONENT, GL_FLOAT, depthPixel);
                    final boolean discarded = control.get("discarded").getAsBoolean();
                    final float[] expected = discarded ? (gui ? new float[4] : new float[] {.8F, .6F, .4F, 1F}) : floats(control, "expected");
                    if (gui && !discarded) {
                        final float opacity = floats(control, "vertex")[3] * modulator[3];
                        for (int i = 0; i < 3; i++) {
                            expected[i] *= opacity;
                        }
                        expected[3] = opacity;
                    }
                    if (!writeMask.writeAlpha()) {
                        expected[3] = 1F;
                    }
                    for (int i = 0; i < 4; i++) {
                        assertEquals(expected[i], pixel.get(i), .000001F, control::toString);
                    }
                    assertEquals(discarded ? 1F : .5F, depthPixel.get(0), .000001F, control::toString);
                }
            }
        } finally {
            glColorMask(true, true, true, true);
            glUseProgram(0);
            programs.values().forEach(program -> glDeleteProgram(program));
            glBindFramebuffer(GL_FRAMEBUFFER, 0);
            glDeleteFramebuffers(framebuffer);
            glDeleteTextures(color);
            glDeleteTextures(depth);
            glDeleteTextures(source);
            glDeleteTextures(secondary);
            glDeleteBuffers(fog);
            glDeleteBuffers(dynamic);
            glDeleteBuffers(tint);
            glDeleteVertexArrays(vao);
        }
    }

    private static void buffer(final int program, final String name, final int buffer, final int binding,
                               final FloatBuffer bytes) {
        glBindBuffer(GL_UNIFORM_BUFFER, buffer);
        glBufferData(GL_UNIFORM_BUFFER, bytes, GL_STATIC_DRAW);
        glBindBufferBase(GL_UNIFORM_BUFFER, binding, buffer);
        glUniformBlockBinding(program, glGetUniformBlockIndex(program, name), binding);
    }

    private static float[] floats(final JsonObject object, final String key) {
        final var array = object.getAsJsonArray(key);
        final float[] values = new float[array.size()];
        for (int i = 0; i < values.length; i++) {
            values[i] = array.get(i).getAsFloat();
        }
        return values;
    }

    private static void vector(final int program, final String name, final float[] value) {
        glUniform4f(glGetUniformLocation(program, name), value[0], value[1], value[2], value[3]);
    }

    static int program(final RenderPipeline pipeline) {
        final String vertex = """
                #version 330
                #extension GL_ARB_separate_shader_objects : require
                uniform vec4 inputVertex, inputLightmap, inputOverlay;
                uniform float inputDistance, inputDepth;
                layout(location=0) out float sphericalVertexDistance;
                layout(location=1) out float cylindricalVertexDistance;
                layout(location=2) out vec4 vertexColor;
                layout(location=4) out vec4 lightMapColor;
                layout(location=5) out vec4 overlayColor;
                layout(location=6) out vec2 texCoord0;
                void main() {
                    vec2 position=vec2((gl_VertexID<<1)&2, gl_VertexID&2);
                    gl_Position=vec4(position*2.0-1.0,inputDepth,1.0);
                    sphericalVertexDistance=inputDistance; cylindricalVertexDistance=inputDistance;
                    vertexColor=inputVertex; lightMapColor=inputLightmap; overlayColor=inputOverlay; texCoord0=vec2(0.5);
                }
                """;
        final String fragment = resource("/assets/viafabricplus-bedrock/shaders/core/bedrock_actor.fsh")
                .replace("#version 330", "#version 330\n" + pipeline.getShaderDefines().asSourceDirectives())
                .replace("#include <minecraft:fog.glsl>", resource("/assets/minecraft/shaders/include/fog.glsl"))
                .replace("#include <minecraft:dynamictransforms.glsl>", resource("/assets/minecraft/shaders/include/dynamictransforms.glsl"));
        final int vs = shader(GL_VERTEX_SHADER, vertex);
        final int fs = shader(GL_FRAGMENT_SHADER, fragment);
        final int program = glCreateProgram();
        try {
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

    private static int shader(final int type, final String source) {
        final int shader = glCreateShader(type);
        glShaderSource(shader, source);
        glCompileShader(shader);
        assertEquals(GL_TRUE, glGetShaderi(shader, GL_COMPILE_STATUS), glGetShaderInfoLog(shader));
        return shader;
    }

    private static String resource(final String path) {
        try (var input = BedrockActorMaterialsGpuTest.class.getResourceAsStream(path)) {
            assertNotNull(input, path);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (final IOException failure) {
            throw new IllegalStateException(failure);
        }
    }

}
