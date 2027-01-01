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

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.lwjgl.system.MemoryStack;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL33C.*;

/** Real fragment pixels against the target's original pattern and pattern-glint bytecode. */
@EnabledIfEnvironmentVariable(named = "STACKANVIL_IRIS_ALPHA_GPU_TESTS", matches = "1")
@EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_PATTERN_MATERIALS", matches = ".+")
final class BedrockActorPatternGpuTest {

    @Test
    void matchesOrderedPatternLayersOpacityAndGlintBeforeFog() throws IOException {
        final var controls = JsonParser.parseString(Files.readString(
                Path.of(System.getenv("STACKANVIL_NATIVE_PATTERN_MATERIALS")))).getAsJsonObject().getAsJsonArray("cases");
        assertFalse(controls.isEmpty());
        EglTestContext.run(() -> {
            final int vao = glGenVertexArrays();
            final int framebuffer = glGenFramebuffers();
            final int target = glGenTextures();
            final int source = glGenTextures();
            final int atlas = glGenTextures();
            final int glintTexture = glGenTextures();
            final int fog = glGenBuffers();
            final int dynamic = glGenBuffers();
            final int patterns = glGenBuffers();
            final int glintInfo = glGenBuffers();
            final int[] programs = {program(false), program(true)};
            try {
                glBindVertexArray(vao);
                glViewport(0, 0, 1, 1);
                glDisable(GL_BLEND);
                glDisable(GL_DEPTH_TEST);
                texture(0, target, 1, new float[] {0F, 0F, 0F, 0F});
                glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
                glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, target, 0);
                assertEquals(GL_FRAMEBUFFER_COMPLETE, glCheckFramebufferStatus(GL_FRAMEBUFFER));
                for (final var value : controls) {
                    final var control = value.getAsJsonObject();
                    final boolean enchanted = control.get("family").getAsString().equals("ActorPatternGlint");
                    final int count = control.get("count").getAsInt();
                    final int program = programs[enchanted ? 1 : 0];
                    glUseProgram(program);
                    final float[] light = floats(control, "light");
                    glUniform4f(glGetUniformLocation(program, "inputVertex"), light[0], light[1], light[2], control.get("opacity").getAsFloat());
                    final float[] fogValue = floats(control, "fog");
                    glUniform1f(glGetUniformLocation(program, "inputDistance"), fogValue[3]);
                    texture(0, source, 1, floats(control, "base"));
                    glUniform1i(glGetUniformLocation(program, "Sampler0"), 0);
                    final var layers = new ArrayList<BedrockActorPattern.Layer>();
                    final float[] texels = new float[Math.max(1, count) * 4];
                    for (int i = 0; i < count; i++) {
                        final var tint = control.getAsJsonArray("tints").get(i).getAsJsonArray();
                        layers.add(new BedrockActorPattern.Layer(tint.get(0).getAsFloat(), tint.get(1).getAsFloat(),
                                tint.get(2).getAsFloat(), tint.get(3).getAsFloat(), (i + .5F) / count, .5F, 0F, 0F));
                        final var mask = control.getAsJsonArray("masks").get(i).getAsJsonArray();
                        for (int channel = 0; channel < 4; channel++) {
                            texels[i * 4 + channel] = mask.get(channel).getAsFloat();
                        }
                    }
                    texture(2, atlas, Math.max(1, count), texels);
                    glUniform1i(glGetUniformLocation(program, "BedrockPatternTexture"), 2);
                    try (var stack = MemoryStack.stackPush()) {
                        final var fogBytes = stack.callocFloat(12);
                        for (int i = 0; i < 3; i++) {
                            fogBytes.put(i, fogValue[i]);
                        }
                        fogBytes.put(3, 1F).put(5, 1F).put(7, 1F);
                        buffer(program, "Fog", fog, 0, fogBytes);
                        final var dynamicBytes = stack.callocFloat(40);
                        for (int i = 0; i < 4; i++) {
                            dynamicBytes.put(32 + i, 1F);
                        }
                        buffer(program, "DynamicTransforms", dynamic, 1, dynamicBytes);
                        final var patternBytes = stack.calloc(BedrockActorPattern.UNIFORM_SIZE);
                        if (count != 0) {
                            new BedrockActorPattern(layers).write(patternBytes);
                        }
                        buffer(program, "BedrockPatternInfo", patterns, 2, patternBytes.rewind().asFloatBuffer());
                        if (enchanted) {
                            final float[] samples = new float[8];
                            for (int i = 0; i < 2; i++) {
                                for (int channel = 0; channel < 4; channel++) {
                                    samples[i * 4 + channel] = control.getAsJsonArray("glintSamples").get(i).getAsJsonArray().get(channel).getAsFloat();
                                }
                            }
                            texture(1, glintTexture, 2, samples);
                            glUniform1i(glGetUniformLocation(program, "BedrockGlintTexture"), 1);
                            final float[] color = floats(control, "glintColor");
                            final float[] tile = floats(control, "tile");
                            final var glint = new BedrockActorGlint(0F, 0F, 0F, 0F, 1F, 1F,
                                    color[0], color[1], color[2], color[3], tile[0], tile[1], tile[2], tile[3]);
                            final var bytes = stack.calloc(BedrockActorGlint.UNIFORM_SIZE);
                            glint.write(bytes);
                            buffer(program, "BedrockGlintInfo", glintInfo, 3, bytes.rewind().asFloatBuffer());
                        }
                        glDrawArrays(GL_TRIANGLES, 0, 3);
                        final var pixel = stack.mallocFloat(4);
                        glReadPixels(0, 0, 1, 1, GL_RGBA, GL_FLOAT, pixel);
                        final float[] expected = floats(control, "expected");
                        for (int channel = 0; channel < 4; channel++) {
                            assertEquals(expected[channel], pixel.get(channel), .000002F, control::toString);
                        }
                        assertEquals(GL_NO_ERROR, glGetError());
                    }
                }
            } finally {
                glUseProgram(0);
                for (int program : programs) {
                    glDeleteProgram(program);
                }
                glBindFramebuffer(GL_FRAMEBUFFER, 0);
                glDeleteFramebuffers(framebuffer);
                glDeleteTextures(target);
                glDeleteTextures(source);
                glDeleteTextures(atlas);
                glDeleteTextures(glintTexture);
                glDeleteBuffers(fog);
                glDeleteBuffers(dynamic);
                glDeleteBuffers(patterns);
                glDeleteBuffers(glintInfo);
                glDeleteVertexArrays(vao);
            }
        });
    }

    private static int program(final boolean glint) {
        final String vertex = """
            #version 330
            #extension GL_ARB_separate_shader_objects : require
            uniform vec4 inputVertex;
            uniform float inputDistance;
            layout(location=0) out float sphericalVertexDistance;
            layout(location=1) out float cylindricalVertexDistance;
            layout(location=2) out vec4 vertexColor;
            layout(location=5) out vec4 overlayColor;
            layout(location=6) out vec2 texCoord0;
            layout(location=7) out vec4 glintTexCoords;
            void main() {
                vec2 p=vec2((gl_VertexID<<1)&2,gl_VertexID&2);
                gl_Position=vec4(p*2.0-1.0,0.0,1.0);
                sphericalVertexDistance=inputDistance; cylindricalVertexDistance=inputDistance;
                vertexColor=inputVertex; overlayColor=vec4(1,0,1,0); texCoord0=vec2(.5);
                glintTexCoords=vec4(.25,.5,.75,.5);
            }
            """;
        String fragment = resource("/assets/viafabricplus-bedrock/shaders/core/bedrock_actor.fsh")
                .replace("#version 330", "#version 330\n#define PATTERN\n#define IGNORE_LIGHTING\n" + (glint ? "#define GLINT\n" : ""));
        for (final String path : new String[] {"minecraft:fog", "minecraft:dynamictransforms", "viafabricplus-bedrock:bedrock_glint", "viafabricplus-bedrock:bedrock_pattern", "viafabricplus-bedrock:bedrock_player_fade"}) {
            final String[] parts = path.split(":");
            fragment = fragment.replace("#include <" + path + ".glsl>", resource("/assets/" + parts[0] + "/shaders/include/" + parts[1] + ".glsl"));
        }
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

    private static void texture(final int unit, final int texture, final int width, final float[] values) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, texture);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, width, 1, 0, GL_RGBA, GL_FLOAT, values);
    }

    private static void buffer(final int program, final String name, final int buffer, final int binding, final FloatBuffer values) {
        glBindBuffer(GL_UNIFORM_BUFFER, buffer);
        glBufferData(GL_UNIFORM_BUFFER, values, GL_STATIC_DRAW);
        glBindBufferBase(GL_UNIFORM_BUFFER, binding, buffer);
        glUniformBlockBinding(program, glGetUniformBlockIndex(program, name), binding);
    }

    private static float[] floats(final JsonObject object, final String name) {
        final var array = object.getAsJsonArray(name);
        final float[] result = new float[array.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = array.get(i).getAsFloat();
        }
        return result;
    }

    private static String resource(final String path) {
        try (var stream = BedrockActorPatternGpuTest.class.getResourceAsStream(path)) {
            assertNotNull(stream, path);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (final IOException failure) {
            throw new IllegalStateException(failure);
        }
    }

}
