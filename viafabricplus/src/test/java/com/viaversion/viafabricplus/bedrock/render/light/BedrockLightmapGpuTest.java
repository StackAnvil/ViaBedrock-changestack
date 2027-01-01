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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.lwjgl.system.MemoryStack;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL33C.*;

/**
 * Builds the classic Overworld light image under water with the visibility that a native 1.26.60.5 gdb trace read at
 * player +0x1060 in a channel with raw light 10: 10/15 at noon and 0.051282 at midnight (sky darkening 11).
 */
@EnabledIfEnvironmentVariable(named = "STACKANVIL_LIGHTMAP_GPU_TESTS", matches = "1")
final class BedrockLightmapGpuTest {

    private static final int SKY_NINE = 9;

    @Test
    void underwaterVisionBrightensTheNoonSkyNineTexelTowardWhite() {
        EglTestContext.run(() -> {
            assertTexel(6000L, 0F, 134, 134, 134);
            assertTexel(6000L, 10F / 15F, 223, 223, 223);
        });
    }

    @Test
    void underwaterVisionNormalizesTheMidnightTexelByItsBlueChannel() {
        EglTestContext.run(() -> {
            assertTexel(18000L, 0F, 41, 41, 58);
            assertTexel(18000L, 0.051282F, 57, 57, 79);
        });
    }

    private static void assertTexel(final long time, final float underwater, final int red, final int green, final int blue) {
        final var sky = BedrockLightmapMath.sky(false, time, 0F, 0F);
        final var parameters = new BedrockLightmapParameters(BedrockLightmapMath.levels(false), sky.color(), sky.factor(),
            0.5F, 0F, 0F, false, false, 0F, underwater);
        final int program = program();
        final int vao = glGenVertexArrays();
        final int framebuffer = glGenFramebuffers();
        final int target = glGenTextures();
        final int uniforms = glGenBuffers();
        try (var stack = MemoryStack.stackPush()) {
            glBindTexture(GL_TEXTURE_2D, target);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, 16, 16, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
            glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, target, 0);
            assertEquals(GL_FRAMEBUFFER_COMPLETE, glCheckFramebufferStatus(GL_FRAMEBUFFER));
            glViewport(0, 0, 16, 16);
            glUseProgram(program);
            final ByteBuffer data = ByteBuffer.allocateDirect(LightmapUniform.UNIFORM_SIZE).order(ByteOrder.nativeOrder());
            LightmapUniform.write(parameters, data);
            data.rewind();
            glBindBuffer(GL_UNIFORM_BUFFER, uniforms);
            glBufferData(GL_UNIFORM_BUFFER, data, GL_STATIC_DRAW);
            glBindBufferBase(GL_UNIFORM_BUFFER, 0, uniforms);
            glUniformBlockBinding(program, glGetUniformBlockIndex(program, "BedrockLightmapInfo"), 0);
            glBindVertexArray(vao);
            glDrawArrays(GL_TRIANGLES, 0, 3);
            final ByteBuffer pixel = stack.malloc(4);
            glReadPixels(0, SKY_NINE, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, pixel);
            final String context = "time=" + time + ", underwater=" + underwater;
            assertEquals(red, pixel.get(0) & 0xFF, 1, context);
            assertEquals(green, pixel.get(1) & 0xFF, 1, context);
            assertEquals(blue, pixel.get(2) & 0xFF, 1, context);
        } finally {
            glUseProgram(0);
            glBindFramebuffer(GL_FRAMEBUFFER, 0);
            glBindVertexArray(0);
            glDeleteBuffers(uniforms);
            glDeleteTextures(target);
            glDeleteFramebuffers(framebuffer);
            glDeleteVertexArrays(vao);
            glDeleteProgram(program);
        }
    }

    private static int program() {
        final int vertex = shader(GL_VERTEX_SHADER, """
            #version 330
            layout(location = 0) out vec2 texCoord;
            void main() {
                vec2 corner = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
                texCoord = corner;
                gl_Position = vec4(corner * 2.0 - 1.0, 0.0, 1.0);
            }
            """.replace("#version 330", "#version 330\n#extension GL_ARB_separate_shader_objects : require"));
        final int fragment = shader(GL_FRAGMENT_SHADER, resource("/assets/viafabricplus-bedrock/shaders/core/bedrock_lightmap.fsh"));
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
        try (InputStream stream = BedrockLightmapGpuTest.class.getResourceAsStream(path)) {
            assertNotNull(stream, path);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (final IOException exception) {
            throw new AssertionError(exception);
        }
    }

}
