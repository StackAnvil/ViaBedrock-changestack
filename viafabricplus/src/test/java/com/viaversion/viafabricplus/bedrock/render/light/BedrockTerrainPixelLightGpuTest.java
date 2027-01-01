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

import com.viaversion.viafabricplus.bedrock.render.EglTestContext;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.lwjgl.system.MemoryStack;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL33C.*;

/**
 * Draws a 16-pixel terrain quad through the add-on's terrain shaders, with block light 12 on its left vertices and 13
 * on its right ones. Native classic terrain samples the light image per pixel at the interpolated level / 15, so a
 * light image with a step between texels 12 and 13 must reach full brightness well before the right edge, where a
 * per-vertex sample would still blend the two vertex colors. It also checks the native distance alpha of water.
 */
@EnabledIfEnvironmentVariable(named = "STACKANVIL_LIGHTMAP_GPU_TESTS", matches = "1")
final class BedrockTerrainPixelLightGpuTest {

    private static final int WIDTH = 16;
    private static final int FACE_BYTES = 32;
    private static final int VERTEX_BYTES = 32;
    private static final int QUAD_BYTES = FACE_BYTES + 4 * VERTEX_BYTES;

    @Test
    void terrainSamplesTheLightImageAtEachPixelsInterpolatedLevel() {
        try (var stack = MemoryStack.stackPush()) {
            // Red steps from 0 to 255 between block texels 12 and 13 of the image.
            final ByteBuffer light = stack.calloc(16 * 16 * 4);
            for (int sky = 0; sky < 16; sky++) {
                for (int block = 13; block < 16; block++) {
                    light.put((sky * 16 + block) * 4, (byte) -1);
                }
            }
            final int left = LightCoordsUtil.pack(12, 0);
            final int right = LightCoordsUtil.pack(13, 0);
            final ByteBuffer quad = section(stack, 1);
            for (final float[] corner : new float[][] {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) {
                vertex(quad, corner[0], corner[1], 0, 1, corner[0] < 0 ? left : right);
            }
            final ByteBuffer pixels = draw(WIDTH, 1, quad.rewind(), 2000, identity(stack.callocFloat(16)), (byte) -1, light, false);
            // Light coordinates round to a sixteenth of a texel, up to 8 of 255 here. A per-vertex sample would
            // still be about 60 darker at pixel 10, where the per-pixel sample has reached full brightness.
            for (int x = 0; x < WIDTH; x++) {
                final float level = 12 + (x + .5F) / WIDTH;
                final float texel = level * 16 / 15 - .5F;
                final float expected = Math.clamp(texel - 12, 0, 1) * 255;
                assertEquals(expected, pixels.get(x * 4) & 0xFF, 8, "pixel " + x + " at block light " + level);
            }
        }
    }

    /**
     * Draws still water, flowing water and an opaque-colored block in rows of 4-block quads from the camera out to 128
     * blocks, with Java's water texture alpha of 180. At a 128-block render distance native water reaches its texture
     * alpha at the fade distance (128 - 16) / 2 + 2 = 58, from 0.65 of it at the camera.
     */
    @Test
    void waterAlphaFadesFromTheSurfaceTransparencyToTheNativeTextureAlphaWithDistance() {
        try (var stack = MemoryStack.stackPush()) {
            final ByteBuffer light = stack.calloc(16 * 16 * 4);
            for (int i = 0; i < light.capacity(); i++) {
                light.put(i, (byte) -1);
            }
            final int full = LightCoordsUtil.pack(15, 15);
            final float[] alphas = {
                ARGB.alpha(BedrockWaterSurface.color(0xFF44AFF5, true, BedrockWaterSurface.SURFACE_TRANSPARENCY)) / 255F,
                ARGB.alpha(BedrockWaterSurface.color(0xFF44AFF5, false, BedrockWaterSurface.SURFACE_TRANSPARENCY)) / 255F,
                1F};
            final int columns = 32;
            final ByteBuffer quads = section(stack, alphas.length * columns);
            for (int row = 0; row < alphas.length; row++) {
                for (int column = 0; column < columns; column++) {
                    // Rows are 0.01 blocks deep, so the camera distance is the x coordinate.
                    for (final int[] corner : new int[][] {{0, 0}, {1, 0}, {1, 1}, {0, 1}}) {
                        vertex(quads, (column + corner[0]) * 4, 0, (row + corner[1]) * .01F, alphas[row], full);
                    }
                }
            }
            // Maps x 0..128 and z 0..0.03 to the target.
            final FloatBuffer modelView = stack.callocFloat(16).put(0, 1 / 64F).put(9, 2 / .03F).put(12, -1).put(13, -1).put(15, 1);
            final ByteBuffer pixels = draw(columns, alphas.length, quads.rewind(), 128, modelView, (byte) 180, light, false);
            for (int column = 0; column < columns; column++) {
                final float distance = column * 4 + 2;
                final float fade = Math.min(distance / 58F, 1F);
                final float still = (.65F + (1 - .65F) * fade) * 240F;
                final float flowing = (.65F + (1 - .65F) * fade) * 255F;
                assertEquals(still, pixels.get(column * 4 + 3) & 0xFF, 2, "still water at " + distance);
                assertEquals(flowing, pixels.get((columns + column) * 4 + 3) & 0xFF, 2, "flowing water at " + distance);
                assertEquals(180, pixels.get((2 * columns + column) * 4 + 3) & 0xFF, 1, "other terrain at " + distance);
            }
        }
    }

    @Test
    void cutoutUsesTextureAlphaEvenWhenThePackedColorHasNoAlpha() {
        try (var stack = MemoryStack.stackPush()) {
            final ByteBuffer light = stack.calloc(16 * 16 * 4);
            for (int i = 0; i < light.capacity(); i++) {
                light.put(i, (byte) -1);
            }
            final ByteBuffer quad = section(stack, 1);
            for (final float[] corner : new float[][] {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) {
                vertex(quad, corner[0], corner[1], 0, 0, LightCoordsUtil.pack(15, 15));
            }
            final FloatBuffer view = identity(stack.callocFloat(16));
            assertEquals(255, draw(1, 1, quad.rewind(), 128, view, (byte) 255, light, true).get(3) & 255);
            assertEquals(0, draw(1, 1, quad.rewind(), 128, view, (byte) 64, light, true).get(3) & 255);
        }
    }

    private static ByteBuffer section(final MemoryStack stack, final int faces) {
        return stack.calloc(faces * QUAD_BYTES).position(faces * FACE_BYTES);
    }

    /** Section faces precede baked geometry. The low color byte carries alpha, followed by red, green and blue. */
    private static void vertex(final ByteBuffer buffer, final float x, final float y, final float z, final float alpha, final int light) {
        final int geometryStart = buffer.capacity() / QUAD_BYTES * FACE_BYTES;
        final int index = (buffer.position() - geometryStart) / VERTEX_BYTES;
        final int face = index / 4 * FACE_BYTES;
        final int corner = index % 4;
        if (corner == 0) {
            buffer.putInt(face, 0x070707); // Origin after unpackPosition subtracts seven from each channel.
            buffer.putInt(face + 4, 0xFFFFFF00 | Math.round(alpha * 255));
            buffer.putInt(face + 8, -1);
            buffer.putInt(face + 20, index / 4);
        }
        buffer.put(face + 12 + corner * 2, (byte) light);
        buffer.put(face + 13 + corner * 2, (byte) (light >>> 16));
        buffer.putFloat(x).putFloat(y).putFloat(z).putFloat(.5F).putFloat(.5F);
        buffer.position(buffer.position() + VERTEX_BYTES - 5 * Float.BYTES);
    }

    /** Draws the packed section through the game's terrain decoder and reads back the RGBA pixels. */
    private static ByteBuffer draw(final int width, final int height, final ByteBuffer vertices, final float renderDistance,
                                   final FloatBuffer modelView, final byte atlasAlpha, final ByteBuffer lightImage, final boolean cutout) {
        final ByteBuffer pixels = ByteBuffer.allocateDirect(width * height * 4);
        EglTestContext.run(() -> {
            final int program = program(cutout);
            final int vao = glGenVertexArrays();
            final int buffer = glGenBuffers();
            final int framebuffer = glGenFramebuffers();
            final int terrain = glGenTextures();
            final int target = glGenTextures();
            final int atlas = glGenTextures();
            final int lightmap = glGenTextures();
            final int[] blocks = new int[5];
            glGenBuffers(blocks);
            try (var stack = MemoryStack.stackPush()) {
                glUseProgram(program);
                block(program, "Globals", blocks[0], 0, stack.callocFloat(12));
                final FloatBuffer fog = stack.callocFloat(12);
                fog.put(4, 1000).put(5, 2000).put(6, 1000).put(7, renderDistance);
                block(program, "Fog", blocks[1], 1, fog);
                block(program, "Projection", blocks[2], 2, identity(stack.callocFloat(16)));
                glBindBuffer(GL_UNIFORM_BUFFER, blocks[3]);
                glBufferData(GL_UNIFORM_BUFFER, 80, GL_STATIC_DRAW);
                glBufferSubData(GL_UNIFORM_BUFFER, 0, modelView);
                glBufferSubData(GL_UNIFORM_BUFFER, 64, stack.ints(1, 1));
                bind(program, "TerrainUniform", blocks[3], 3);
                final int faces = vertices.remaining() / QUAD_BYTES;
                final FloatBuffer section = stack.callocFloat(8);
                section.put(3, 1).put(5, Float.intBitsToFloat(faces * FACE_BYTES / 16));
                block(program, "ChunkSection", blocks[4], 4, section);

                image(atlas, 1, 1, stack.bytes((byte) -1, (byte) -1, (byte) -1, atlasAlpha), GL_NEAREST);
                glUniform1i(glGetUniformLocation(program, "Sampler0"), 0);
                glActiveTexture(GL_TEXTURE1);
                image(lightmap, 16, 16, lightImage, GL_LINEAR);
                glUniform1i(glGetUniformLocation(program, "Sampler2"), 1);

                glBindVertexArray(vao);
                glActiveTexture(GL_TEXTURE3);
                glBindBuffer(GL_TEXTURE_BUFFER, buffer);
                glBufferData(GL_TEXTURE_BUFFER, vertices, GL_STATIC_DRAW);
                glBindTexture(GL_TEXTURE_BUFFER, terrain);
                glTexBuffer(GL_TEXTURE_BUFFER, GL_RGBA32UI, buffer);
                glUniform1i(glGetUniformLocation(program, "TerrainVertexBuffer"), 3);

                glActiveTexture(GL_TEXTURE2);
                image(target, width, height, null, GL_NEAREST);
                glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
                glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, target, 0);
                assertEquals(GL_FRAMEBUFFER_COMPLETE, glCheckFramebufferStatus(GL_FRAMEBUFFER));
                glViewport(0, 0, width, height);
                glDisable(GL_CULL_FACE);
                glDisable(GL_DEPTH_TEST);
                glClearColor(0, 0, 0, 0);
                glClear(GL_COLOR_BUFFER_BIT);
                for (int face = 0; face < faces; face++) {
                    glDrawArrays(GL_TRIANGLE_FAN, face * 4, 4);
                }
                glReadPixels(0, 0, width, height, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
            } finally {
                glUseProgram(0);
                glBindFramebuffer(GL_FRAMEBUFFER, 0);
                glBindVertexArray(0);
                glDeleteBuffers(blocks);
                glDeleteBuffers(buffer);
                glDeleteTextures(terrain);
                glDeleteTextures(target);
                glDeleteTextures(atlas);
                glDeleteTextures(lightmap);
                glDeleteFramebuffers(framebuffer);
                glDeleteVertexArrays(vao);
                glDeleteProgram(program);
            }
        });
        return pixels;
    }

    private static FloatBuffer identity(final FloatBuffer matrix) {
        return matrix.put(0, 1).put(5, 1).put(10, 1).put(15, 1);
    }

    private static void image(final int texture, final int width, final int height, final ByteBuffer pixels, final int filter) {
        glBindTexture(GL_TEXTURE_2D, texture);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    }

    private static void block(final int program, final String name, final int buffer, final int binding, final FloatBuffer data) {
        glBindBuffer(GL_UNIFORM_BUFFER, buffer);
        glBufferData(GL_UNIFORM_BUFFER, data, GL_STATIC_DRAW);
        bind(program, name, buffer, binding);
    }

    private static void bind(final int program, final String name, final int buffer, final int binding) {
        final int index = glGetUniformBlockIndex(program, name);
        assertNotEquals(GL_INVALID_INDEX, index, name);
        glBindBufferBase(GL_UNIFORM_BUFFER, binding, buffer);
        glUniformBlockBinding(program, index, binding);
    }

    private static int program(final boolean cutout) {
        // Supply the game pipeline defines and avoid the reserved OpenGL qualifier packed.
        final String source = BedrockTerrainPipelines.terrainVertexSource(resource("/assets/minecraft/shaders/core/terrain.vsh"));
        final int vertex = shader(GL_VERTEX_SHADER, expand(source.replace("#version 330", """
            #version 330
            #define gl_VertexIndex gl_VertexID
            #define packed packedValue
            #define PER_FACE_INCREMENT 2
            #define PER_BAKED_FACE_INCREMENT 8
            #define PER_BAKED_FACE_VERTEX_INCREMENT 2
            """)));
        final String fragmentSource = resource("/assets/viafabricplus-bedrock/shaders/core/bedrock_terrain.fsh");
        final int fragment = shader(GL_FRAGMENT_SHADER, expand(cutout
            ? fragmentSource.replace("#version 330", "#version 330\n#define ALPHA_CUTOUT 0.5")
            : fragmentSource));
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

    private static String expand(final String source) {
        return Pattern.compile("#include <([^:>]+):([^>]+)>").matcher(source).replaceAll(match ->
            Matcher.quoteReplacement(expand(resource("/assets/" + match.group(1) + "/shaders/include/" + match.group(2)))));
    }

    private static String resource(final String path) {
        try (InputStream stream = BedrockTerrainPixelLightGpuTest.class.getResourceAsStream(path)) {
            assertNotNull(stream, path);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (final IOException exception) {
            throw new AssertionError(exception);
        }
    }

}
