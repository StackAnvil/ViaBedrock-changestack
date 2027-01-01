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
package com.viaversion.viafabricplus.bedrock.render.font;

import com.viaversion.viafabricplus.bedrock.render.EglTestContext;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL33C.*;

@EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_FONT_GPU_TESTS", matches = "1")
final class BedrockBitmapShaderGpuTest {

    @Test
    void reproducesPackedOriginsAndClampBoundsFromTheNativeGpuDraw() {
        EglTestContext.run(() -> {
            final int program = program(false, true);
            final int vao = glGenVertexArrays();
            final int texture = glGenTextures();
            final int output = glGenBuffers();
            try {
                glBindVertexArray(vao);
                glBindTexture(GL_TEXTURE_2D, texture);
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, 128, 128, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
                glUseProgram(program);
                glUniform1i(glGetUniformLocation(program, "Sampler0"), 0);
                glVertexAttrib3f(0, 12, 9, 0);
                glVertexAttrib4f(1, 1, 0, 0, 1);
                glVertexAttrib2f(2, .5625F, .5624921917915344F);
                glVertexAttribI2i(3, 72, 60);
                glVertexAttrib2f(4, 8, 12);
                glBindBuffer(GL_TRANSFORM_FEEDBACK_BUFFER, output);
                glBufferData(GL_TRANSFORM_FEEDBACK_BUFFER, 6L * Float.BYTES, GL_STREAM_READ);
                glBindBufferBase(GL_TRANSFORM_FEEDBACK_BUFFER, 0, output);
                glEnable(GL_RASTERIZER_DISCARD);
                glBeginTransformFeedback(GL_POINTS);
                glDrawArrays(GL_POINTS, 0, 1);
                glEndTransformFeedback();
                glDisable(GL_RASTERIZER_DISCARD);
                final float[] actual = new float[6];
                glGetBufferSubData(GL_TRANSFORM_FEEDBACK_BUFFER, 0, actual);
                // Original 1.26.60.5 UI/Text vertex outputs, including a source origin above 0.5.
                assertArrayEquals(new float[] {.5625085830688477F, .562507152557373F,
                    .5664148330688477F, .47266340255737305F, .6211023330688477F, .558600902557373F}, actual, 1E-7F);
            } finally {
                glDisable(GL_RASTERIZER_DISCARD);
                glUseProgram(0);
                glDeleteBuffers(output);
                glDeleteTextures(texture);
                glDeleteVertexArrays(vao);
                glDeleteProgram(program);
            }
        });
    }

    @Test
    void appliesNativeUnicodeSmoothingToEachSampledColorChannel() {
        EglTestContext.run(() -> {
            final int program = program(true, false);
            final int vao = glGenVertexArrays();
            final int buffer = glGenBuffers();
            final int texture = glGenTextures();
            try (var stack = MemoryStack.stackPush()) {
                glBindVertexArray(vao);
                glBindBuffer(GL_ARRAY_BUFFER, buffer);
                glBufferData(GL_ARRAY_BUFFER, stack.floats(-1, -1, 0, 0, 1, 1, -1, 0, 1, 1,
                    -1, 1, 0, 0, 0, 1, 1, 0, 1, 0), GL_STATIC_DRAW);
                glEnableVertexAttribArray(0);
                glVertexAttribPointer(0, 3, GL_FLOAT, false, 20, 0L);
                glEnableVertexAttribArray(2);
                glVertexAttribPointer(2, 2, GL_FLOAT, false, 20, 12L);
                glVertexAttrib4f(1, 1, 1, 1, 1);
                glVertexAttribI2i(3, 0, 0);
                glVertexAttrib2f(4, 1, 1);
                glBindTexture(GL_TEXTURE_2D, texture);
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, 1, 1, 0, GL_RGBA, GL_UNSIGNED_BYTE,
                    stack.bytes((byte) 102, (byte) 102, (byte) 102, (byte) 102));
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
                glUseProgram(program);
                final var identity = stack.floats(1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1);
                glUniformMatrix4fv(glGetUniformLocation(program, "ModelViewMat"), false, identity);
                glUniformMatrix4fv(glGetUniformLocation(program, "ProjMat"), false, identity);
                glUniform4f(glGetUniformLocation(program, "ColorModulator"), 1, 1, 1, 1);
                glUniform1i(glGetUniformLocation(program, "Sampler0"), 0);
                glViewport(0, 0, 1, 1);
                glDisable(GL_BLEND);
                glDisable(GL_DEPTH_TEST);
                glDisable(GL_CULL_FACE);
                glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
                final var pixel = stack.malloc(4);
                glReadPixels(0, 0, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, pixel);
                for (int channel = 0; channel < 4; channel++) {
                    assertEquals(128, Byte.toUnsignedInt(pixel.get(channel)), 1);
                }
            } finally {
                glUseProgram(0);
                glDeleteTextures(texture);
                glDeleteBuffers(buffer);
                glDeleteVertexArrays(vao);
                glDeleteProgram(program);
            }
        });
    }

    @Test
    void retainsNativeTopEdgeAndUnshiftedSamplesInAnOffscreenTarget() {
        EglTestContext.run(() -> {
            final int program = program(false, false);
            final int vao = glGenVertexArrays();
            final int buffer = glGenBuffers();
            final int atlas = glGenTextures();
            final int target = glGenTextures();
            final int framebuffer = glGenFramebuffers();
            try (var stack = MemoryStack.stackPush()) {
                glBindTexture(GL_TEXTURE_2D, target);
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, 16, 16, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
                glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
                glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, target, 0);
                assertEquals(GL_FRAMEBUFFER_COMPLETE, glCheckFramebufferStatus(GL_FRAMEBUFFER));
                glBindTexture(GL_TEXTURE_2D, atlas);
                final var texels = stack.malloc(8 * 8 * 4);
                for (int y = 0; y < 8; y++) {
                    for (int x = 0; x < 8; x++) {
                        texels.put((byte) (y * 32)).put((byte) (x * 32)).put((byte) 0).put((byte) 255);
                    }
                }
                texels.flip();
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, 8, 8, 0, GL_RGBA, GL_UNSIGNED_BYTE, texels);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
                glBindVertexArray(vao);
                glBindBuffer(GL_ARRAY_BUFFER, buffer);
                glEnableVertexAttribArray(0);
                glVertexAttribPointer(0, 3, GL_FLOAT, false, 20, 0L);
                glEnableVertexAttribArray(2);
                glVertexAttribPointer(2, 2, GL_FLOAT, false, 20, 12L);
                glVertexAttrib4f(1, 1, 1, 1, 1);
                glVertexAttribI2i(3, 0, 0);
                glVertexAttrib2f(4, 8, 8);
                glUseProgram(program);
                glUniformMatrix4fv(glGetUniformLocation(program, "ModelViewMat"), false,
                    stack.floats(1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1));
                glUniform4f(glGetUniformLocation(program, "ColorModulator"), 1, 1, 1, 1);
                glUniform1i(glGetUniformLocation(program, "Sampler0"), 0);
                glViewport(0, 0, 16, 16);
                glDisable(GL_BLEND);
                glDisable(GL_DEPTH_TEST);
                glDisable(GL_CULL_FACE);
                for (int guiScale = 1; guiScale <= 2; guiScale++) {
                    final float unit = 1F / guiScale;
                    glUniformMatrix4fv(glGetUniformLocation(program, "ProjMat"), false,
                        stack.floats(guiScale / 8F, 0, 0, 0, 0, -guiScale / 8F, 0, 0, 0, 0, 1, 0, -1, 1, 0, 1));
                    for (final float phase : new float[] {0, .25F, .5F, .75F, .5F - 1F / 1024, .5F + 1F / 1024,
                        .5F - 3F / 1024, .5F + 3F / 1024}) {
                        final float left = 3 * unit;
                        final float top = (3 + phase) * unit;
                        final float shifted = BedrockBitmapGlyph.rasterSnap(top, guiScale) - unit / 256;
                        glBufferData(GL_ARRAY_BUFFER, stack.floats(
                            left, shifted, 0, 0, 0, left, shifted + 8 * unit, 0, 0, 1,
                            left + 8 * unit, shifted, 0, 1, 0, left + 8 * unit, shifted + 8 * unit, 0, 1, 1), GL_STREAM_DRAW);
                        glClearColor(0, 0, 0, 0);
                        glClear(GL_COLOR_BUFFER_BIT);
                        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
                        final var pixels = stack.malloc(16 * 16 * 4);
                        glReadPixels(0, 0, 16, 16, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
                        for (int y = 0; y < 16; y++) {
                            final float snappedTop = (float) Math.rint((3 + phase) * 256) / 256F;
                            final boolean covered = y + .5F >= snappedTop && y + .5F < snappedTop + 8;
                            final int index = ((15 - y) * 16 + 5) * 4;
                            assertEquals(covered ? 255 : 0, Byte.toUnsignedInt(pixels.get(index + 3)),
                                "GUI scale " + guiScale + ", phase " + phase + ", row " + y);
                            if (covered) {
                                assertEquals((int) (y + .5F - snappedTop) * 32, Byte.toUnsignedInt(pixels.get(index)),
                                    "GUI scale " + guiScale + ", phase " + phase + ", sample row " + y);
                            }
                        }
                    }
                }
            } finally {
                glBindFramebuffer(GL_FRAMEBUFFER, 0);
                glUseProgram(0);
                glDeleteFramebuffers(framebuffer);
                glDeleteTextures(atlas);
                glDeleteTextures(target);
                glDeleteBuffers(buffer);
                glDeleteVertexArrays(vao);
                glDeleteProgram(program);
            }
        });
    }

    @Test
    void retainsTheNativeAccentPixelAtThePointSampleBoundary() {
        EglTestContext.run(() -> {
            final String vertex = """
                #version 330
                #extension GL_ARB_separate_shader_objects : require
                uniform vec2 SampleUv;
                layout(location = 0) out vec4 vertexColor;
                layout(location = 1) out vec2 glyphUv;
                layout(location = 2) flat out vec4 glyphBounds;
                layout(location = 3) noperspective out float glyphGuiY;
                void main() {
                    vec2 corner = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
                    gl_Position = vec4(corner * 2.0 - 1.0, 0.0, 1.0);
                    vertexColor = vec4(1.0);
                    glyphUv = SampleUv;
                    glyphBounds = vec4(0.0, 0.0, 1.0, 1.0);
                    glyphGuiY = 0.0;
                }
                """;
            final int program = program(false, false, vertex);
            final int vao = glGenVertexArrays();
            final int atlas = glGenTextures();
            final var texels = MemoryUtil.memCalloc(384 * 384 * 4);
            try (var stack = MemoryStack.stackPush()) {
                glBindTexture(GL_TEXTURE_2D, atlas);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
                glBindVertexArray(vao);
                glUseProgram(program);
                glUniform1i(glGetUniformLocation(program, "Sampler0"), 0);
                glUniform4f(glGetUniformLocation(program, "ColorModulator"), 1, 1, 1, 1);
                glViewport(0, 0, 1, 1);
                glDisable(GL_BLEND);
                glDisable(GL_DEPTH_TEST);
                glDisable(GL_CULL_FACE);
                record Sample(float v, int channel) {
                }

                final var pixel = stack.malloc(4);
                for (final int size : new int[] {128, 384}) {
                    texels.clear();
                    texels.limit(size * size * 4);
                    texels.putInt((3 * size + 2) * 4, -1);
                    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, size, size, 0, GL_RGBA, GL_UNSIGNED_BYTE, texels);
                    // Captured Java coordinate at the missing À pixel, its boundary, and a distinct texel.
                    final var samples = List.of(new Sample(0.0234374962747097F * 128F / size, 255),
                        new Sample(3F / size, 255), new Sample((3F - 1F / 256F) / size, 0));
                    for (final Sample sample : samples) {
                        glUniform2f(glGetUniformLocation(program, "SampleUv"), 2F / size, sample.v());
                        glDrawArrays(GL_TRIANGLES, 0, 3);
                        glReadPixels(0, 0, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, pixel);
                        for (int channel = 0; channel < 4; channel++) {
                            assertEquals(sample.channel(), Byte.toUnsignedInt(pixel.get(channel)),
                                "Atlas size " + size + ", texture V=" + sample.v());
                        }
                    }
                    texels.putInt((3 * size + 2) * 4, 0);
                }
            } finally {
                MemoryUtil.memFree(texels);
                glUseProgram(0);
                glDeleteTextures(atlas);
                glDeleteVertexArrays(vao);
                glDeleteProgram(program);
            }
        });
    }

    private static int program(final boolean smooth, final boolean feedback) {
        return program(smooth, feedback, resource("vsh", smooth));
    }

    private static int program(final boolean smooth, final boolean feedback, final String vertexSource) {
        final int program = glCreateProgram();
        final int vertex = shader(GL_VERTEX_SHADER, vertexSource);
        final int fragment = shader(GL_FRAGMENT_SHADER, resource("fsh", smooth));
        try {
            glAttachShader(program, vertex);
            glAttachShader(program, fragment);
            if (feedback) {
                glTransformFeedbackVaryings(program, new String[] {"glyphUv", "glyphBounds"}, GL_INTERLEAVED_ATTRIBS);
            }
            glLinkProgram(program);
            assertEquals(GL_TRUE, glGetProgrami(program, GL_LINK_STATUS), glGetProgramInfoLog(program));
            return program;
        } finally {
            glDeleteShader(vertex);
            glDeleteShader(fragment);
        }
    }

    private static int shader(final int type, final String source) {
        final int shader = glCreateShader(type);
        glShaderSource(shader, source);
        glCompileShader(shader);
        assertEquals(GL_TRUE, glGetShaderi(shader, GL_COMPILE_STATUS), glGetShaderInfoLog(shader));
        return shader;
    }

    private static String resource(final String extension, final boolean smooth) {
        final String path = "/assets/viafabricplus-bedrock/shaders/core/bedrock_bitmap_font." + extension;
        try (var input = BedrockBitmapShaderGpuTest.class.getResourceAsStream(path)) {
            assertNotNull(input);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8)
                .replace("#version 330", "#version 330\n" + (smooth ? "#define BITMAP_SMOOTH\n" : ""))
                .replace("#include <minecraft:dynamictransforms.glsl>", "uniform mat4 ModelViewMat; uniform vec4 ColorModulator;")
                .replace("#include <minecraft:projection.glsl>", "uniform mat4 ProjMat;");
        } catch (final IOException error) {
            throw new IllegalStateException(error);
        }
    }

}
