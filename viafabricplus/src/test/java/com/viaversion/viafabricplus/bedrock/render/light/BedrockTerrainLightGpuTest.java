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

import net.pistonmaster.stackanvil.environment.BedrockLightmapMath;
import net.pistonmaster.stackanvil.environment.BedrockLightmapParameters;
import com.viaversion.viafabricplus.bedrock.render.EglTestContext;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import net.minecraft.util.LightCoordsUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.lwjgl.system.MemoryStack;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL33C.*;

/**
 * Samples the classic Overworld light image through the terrain shader helper at the normalized coordinates
 * that section meshes carry in Bedrock sessions. The expected bytes are light-image values that paired 1.26.60.5 Fancy
 * frames give for white concrete on uniform block light without sky light: frame pixel divided by the full-light pixel.
 */
@EnabledIfEnvironmentVariable(named = "STACKANVIL_LIGHTMAP_GPU_TESTS", matches = "1")
final class BedrockTerrainLightGpuTest {

    private static final int[][] NATIVE = {
        {1, 33, 31, 29}, {5, 101, 81, 60}, {10, 194, 179, 148}, {12, 234, 229, 219}
    };

    @Test
    void terrainSamplerReadsBlockLightLikeNativeFrames() {
        EglTestContext.run(() -> {
            final var sky = BedrockLightmapMath.sky(false, 6000L, 0F, 0F);
            final var parameters = new BedrockLightmapParameters(BedrockLightmapMath.levels(false), sky.color(), sky.factor(),
                0.5F, 0F, 0F, false, false, 0F, 0F);
            final int lightmap = glGenTextures();
            final int target = glGenTextures();
            final int framebuffer = glGenFramebuffers();
            final int vao = glGenVertexArrays();
            final int uniforms = glGenBuffers();
            final int builder = program(resource("/assets/viafabricplus-bedrock/shaders/core/bedrock_lightmap.fsh"));
            final int sampler = program(samplerShader());
            try (var stack = MemoryStack.stackPush()) {
                glBindVertexArray(vao);
                texture(lightmap, 16, 16, GL_LINEAR);
                draw(framebuffer, lightmap, 16, 16);
                glUseProgram(builder);
                final ByteBuffer data = ByteBuffer.allocateDirect(LightmapUniform.UNIFORM_SIZE).order(ByteOrder.nativeOrder());
                LightmapUniform.write(parameters, data);
                data.rewind();
                glBindBuffer(GL_UNIFORM_BUFFER, uniforms);
                glBufferData(GL_UNIFORM_BUFFER, data, GL_STATIC_DRAW);
                glBindBufferBase(GL_UNIFORM_BUFFER, 0, uniforms);
                glUniformBlockBinding(builder, glGetUniformBlockIndex(builder, "BedrockLightmapInfo"), 0);
                glDrawArrays(GL_TRIANGLES, 0, 3);

                texture(target, NATIVE.length, 1, GL_NEAREST);
                draw(framebuffer, target, NATIVE.length, 1);
                glUseProgram(sampler);
                glActiveTexture(GL_TEXTURE0);
                glBindTexture(GL_TEXTURE_2D, lightmap);
                glUniform1i(glGetUniformLocation(sampler, "Sampler2"), 0);
                for (int i = 0; i < NATIVE.length; i++) {
                    final int coords = LightCoordsUtil.pack(NATIVE[i][0], 0);
                    glUniform2f(glGetUniformLocation(sampler, "Coords[" + i + "]"), (coords & 0xFF) / 255F, (coords >>> 16) / 255F);
                }
                glDrawArrays(GL_TRIANGLES, 0, 3);
                final ByteBuffer pixels = stack.malloc(NATIVE.length * 4);
                glReadPixels(0, 0, NATIVE.length, 1, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
                for (int i = 0; i < NATIVE.length; i++) {
                    final String context = "block light " + NATIVE[i][0];
                    for (int channel = 0; channel < 3; channel++) {
                        assertEquals(NATIVE[i][channel + 1], pixels.get(i * 4 + channel) & 0xFF, 2, context);
                    }
                }
            } finally {
                glUseProgram(0);
                glBindFramebuffer(GL_FRAMEBUFFER, 0);
                glBindVertexArray(0);
                glDeleteBuffers(uniforms);
                glDeleteTextures(lightmap);
                glDeleteTextures(target);
                glDeleteFramebuffers(framebuffer);
                glDeleteVertexArrays(vao);
                glDeleteProgram(builder);
                glDeleteProgram(sampler);
            }
        });
    }

    private static String samplerShader() {
        return """
            #version 330
            #extension GL_ARB_separate_shader_objects : require
            """ + resource("/assets/viafabricplus-bedrock/shaders/include/bedrock_terrain_light.glsl") + """

            uniform sampler2D Sampler2;
            uniform vec2 Coords[%d];
            layout(location = 0) in vec2 texCoord;
            layout(location = 0) out vec4 fragColor;

            void main() {
                fragColor = vec4(bedrock_terrain_light(Sampler2, Coords[int(gl_FragCoord.x)]).rgb, 1.0);
            }
            """.formatted(NATIVE.length);
    }

    private static void texture(final int texture, final int width, final int height, final int filter) {
        glBindTexture(GL_TEXTURE_2D, texture);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    }

    private static void draw(final int framebuffer, final int texture, final int width, final int height) {
        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0);
        assertEquals(GL_FRAMEBUFFER_COMPLETE, glCheckFramebufferStatus(GL_FRAMEBUFFER));
        glViewport(0, 0, width, height);
    }

    private static int program(final String fragmentSource) {
        final int vertex = shader(GL_VERTEX_SHADER, """
            #version 330
            #extension GL_ARB_separate_shader_objects : require
            layout(location = 0) out vec2 texCoord;
            void main() {
                vec2 corner = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
                texCoord = corner;
                gl_Position = vec4(corner * 2.0 - 1.0, 0.0, 1.0);
            }
            """);
        final int fragment = shader(GL_FRAGMENT_SHADER, fragmentSource);
        final int program = glCreateProgram();
        try {
            glAttachShader(program, vertex);
            glAttachShader(program, fragment);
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

    private static String resource(final String path) {
        try (InputStream stream = BedrockTerrainLightGpuTest.class.getResourceAsStream(path)) {
            assertNotNull(stream, path);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (final IOException exception) {
            throw new AssertionError(exception);
        }
    }

}
