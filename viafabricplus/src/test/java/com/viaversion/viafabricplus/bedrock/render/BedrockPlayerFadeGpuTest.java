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

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.viaversion.viafabricplus.bedrock.render.compat.iris.BedrockIrisAlpha;
import com.viaversion.viafabricplus.bedrock.render.compat.iris.BedrockIrisAlphaUniforms;
import io.github.douira.glsl_transformer.ast.transform.JobParameters;
import io.github.douira.glsl_transformer.ast.transform.SingleASTTransformer;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.util.Set;
import net.irisshaders.iris.gl.blending.AlphaTest;
import net.irisshaders.iris.gl.state.ShaderAttributeInputs;
import net.irisshaders.iris.pipeline.transform.Patch;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.pipeline.transform.parameter.VanillaParameters;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.FloatBuffer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.lwjgl.system.MemoryStack;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL33C.*;

/** Native 1.26.60 normal alpha-test near-fade controls, with fixed eight-pixel coverage rows. */
@EnabledIfEnvironmentVariable(named = "STACKANVIL_IRIS_ALPHA_GPU_TESTS", matches = "1")
final class BedrockPlayerFadeGpuTest {

    private static final int[] EMPTY = new int[8];
    private static final int[] FULL = {255, 255, 255, 255, 255, 255, 255, 255};
    private static final int[] QUARTER_DEPTH = {0x15, 0, 0x44, 0, 0x51, 0, 0x44, 0};
    private static final int[] HALF_DEPTH = {0x55, 0xAA, 0x55, 0xAA, 0x55, 0xAA, 0x55, 0xAA};
    private static final int[] THREE_QUARTER_DEPTH = {255, 0xBB, 255, 0xAE, 255, 0xBB, 255, 0xEA};

    @Test
    void fadesBySignedViewDepthAndLeavesDiscardedPixelsAndDepthUntouched() {
        EglTestContext.run(() -> {
            final int program = program(true);
            try (var fixture = new Fixture(program)) {
                fixture.draw(-.25F, 1, EMPTY);
                fixture.draw(0, 1, EMPTY);
                fixture.draw(.25F, 1, QUARTER_DEPTH);
                fixture.draw(.5F, 1, HALF_DEPTH);
                fixture.draw(.75F, 1, THREE_QUARTER_DEPTH);
                fixture.draw(1, 1, FULL);
                fixture.draw(2, 1, FULL);
                fixture.draw(2, .25F, EMPTY);
            } finally {
                glDeleteProgram(program);
            }
        });
    }

    @Test
    void theSharedHandAndOtherActorMaterialKeepsItsOriginalCoverage() {
        EglTestContext.run(() -> {
            final int program = program(false);
            try (var fixture = new Fixture(program)) {
                fixture.draw(0, 1, FULL);
                fixture.draw(.25F, 1, FULL);
                fixture.draw(2, .25F, EMPTY);
            } finally {
                glDeleteProgram(program);
            }
        });
    }

    @Test
    void sharedIrisProgramsFadeOnlyPlayerDrawsAndPreserveTheSameDepthCoverage() {
        EglTestContext.run(() -> {
            for (final boolean fallback : new boolean[] {false, true}) {
                final int program = irisProgram(fallback);
                try (var fixture = new Fixture(program, fallback)) {
                    fixture.draw(0, 1, EMPTY);
                    fixture.draw(.25F, 1, QUARTER_DEPTH);
                    fixture.draw(.5F, 1, HALF_DEPTH);
                    fixture.draw(.75F, 1, THREE_QUARTER_DEPTH);
                    fixture.draw(1, 1, FULL);
                    fixture.draw(.5F, 1, FULL, false);
                    fixture.draw(.5F, 1, HALF_DEPTH);
                    fixture.draw(2, .25F, EMPTY);
                } finally {
                    glDeleteProgram(program);
                }
            }
        });
    }

    private static void sample(final int program, final String name, final int texture, final int unit, final FloatBuffer pixels) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, texture);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, 1, 1, 0, GL_RGBA, GL_FLOAT, pixels);
        glUniform1i(glGetUniformLocation(program, name), unit);
    }

    private static void buffer(final int program, final String name, final int buffer, final int binding, final FloatBuffer data) {
        final int block = glGetUniformBlockIndex(program, name);
        if (block == GL_INVALID_INDEX) {
            return;
        }
        glBindBuffer(GL_UNIFORM_BUFFER, buffer);
        glBufferData(GL_UNIFORM_BUFFER, data, GL_STATIC_DRAW);
        glBindBufferBase(GL_UNIFORM_BUFFER, binding, buffer);
        glUniformBlockBinding(program, block, binding);
    }

    private static int program(final boolean fade) {
        final RenderPipeline pipeline = BedrockActorRenderTypes.selectPipeline(BedrockActorMaterialDefinitions.Material.CUTOUT, true, false, fade);
        final String defines = pipeline.getShaderDefines().asSourceDirectives();
        final int vertex = shader(GL_VERTEX_SHADER, expand(resource("core/bedrock_actor.vsh")).replace("#version 330", "#version 330\n" + defines));
        final int fragment = shader(GL_FRAGMENT_SHADER, expand(resource("core/bedrock_actor.fsh")).replace("#version 330", "#version 330\n" + defines));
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

    private static int irisProgram(final boolean fallback) {
        final String position = fallback ? "Position" : "iris_Position";
        final String uv = fallback ? "UV0" : "iris_UV0";
        final String vertexSource = """
                #version 330 core
                layout(location=0) in vec3 %s;
                layout(location=2) in vec2 %s;
                void main() { gl_Position=vec4(%s.xy,0,1); }
                """.formatted(position, uv, position);
        final String fragmentSource = """
                #version 330 core
                uniform sampler2D gtexture;
                out vec4 fragColor;
                void main() { fragColor=texture(gtexture,vec2(.5)); }
                """;
        final String transformedVertex = irisTransform(vertexSource, PatchShaderType.VERTEX, fallback);
        final int vertex = shader(GL_VERTEX_SHADER, transformedVertex);
        final int fragment = shader(GL_FRAGMENT_SHADER, irisTransform(fragmentSource, PatchShaderType.FRAGMENT, fallback));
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

    private static String irisTransform(final String source, final PatchShaderType type, final boolean fallback) {
        if (fallback) {
            return BedrockIrisAlpha.fallback(source, type == PatchShaderType.VERTEX);
        }
        final var parameters = new VanillaParameters(Patch.VANILLA, new Object2ObjectOpenHashMap<>(), Set.of(),
                AlphaTest.ALWAYS, false, false, false, new ShaderAttributeInputs(true, true, false, false, false), false, false);
        parameters.type = type;
        final var transformer = new SingleASTTransformer<JobParameters>();
        transformer.setTransformation(tree -> BedrockIrisAlpha.transform(transformer, tree, parameters));
        return transformer.transform(source);
    }

    private static int shader(final int type, final String source) {
        final int shader = glCreateShader(type);
        glShaderSource(shader, source);
        glCompileShader(shader);
        assertEquals(GL_TRUE, glGetShaderi(shader, GL_COMPILE_STATUS), glGetShaderInfoLog(shader));
        return shader;
    }

    private static String expand(final String source) {
        final var matcher = Pattern.compile("#include <([^:>]+):([^>]+)>").matcher(source);
        return matcher.replaceAll(match -> Matcher.quoteReplacement(expand(read("/assets/" + match.group(1) + "/shaders/include/" + match.group(2)))));
    }

    private static String resource(final String path) {
        return read("/assets/viafabricplus-bedrock/shaders/" + path);
    }

    private static String read(final String path) {
        try (var input = BedrockPlayerFadeGpuTest.class.getResourceAsStream(path)) {
            assertNotNull(input, path);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (final IOException error) {
            throw new IllegalStateException(error);
        }
    }

    private static final class Fixture implements AutoCloseable {
        private final Boolean irisFallback;
        private final int program;
        private final int vao = glGenVertexArrays();
        private final int vertices = glGenBuffers();
        private final int framebuffer = glGenFramebuffers();
        private final int color = glGenTextures();
        private final int depth = glGenTextures();
        private final int texture = glGenTextures();
        private final int overlay = glGenTextures();
        private final int fog = glGenBuffers();
        private final int dynamic = glGenBuffers();
        private final int projection = glGenBuffers();

        private Fixture(final int program) {
            this(program, null);
        }

        private Fixture(final int program, final Boolean irisFallback) {
            this.program = program;
            this.irisFallback = irisFallback;
            glBindVertexArray(this.vao);
            glBindBuffer(GL_ARRAY_BUFFER, this.vertices);
            try (var stack = MemoryStack.stackPush()) {
                glBufferData(GL_ARRAY_BUFFER, stack.floats(-1, -1, 0, 3, -1, 0, -1, 3, 0), GL_STATIC_DRAW);
                glEnableVertexAttribArray(0);
                glVertexAttribPointer(0, 3, GL_FLOAT, false, 12, 0);
                glVertexAttrib4f(1, 1, 1, 1, 1);
                glVertexAttrib2f(2, .5F, .5F);
                glVertexAttribI4i(3, 0, 0, 0, 1);
                glVertexAttribI4i(4, 0, 0, 0, 1);
                glVertexAttrib3f(5, 0, 1, 0);
                glBindTexture(GL_TEXTURE_2D, this.color);
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, 8, 8, 0, GL_RGBA, GL_FLOAT, 0L);
                glBindTexture(GL_TEXTURE_2D, this.depth);
                glTexImage2D(GL_TEXTURE_2D, 0, GL_DEPTH_COMPONENT32F, 8, 8, 0, GL_DEPTH_COMPONENT, GL_FLOAT, 0L);
                glBindFramebuffer(GL_FRAMEBUFFER, this.framebuffer);
                glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, this.color, 0);
                glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, this.depth, 0);
                assertEquals(GL_FRAMEBUFFER_COMPLETE, glCheckFramebufferStatus(GL_FRAMEBUFFER));
                glViewport(0, 0, 8, 8);
                glDisable(GL_BLEND);
                glDisable(GL_CULL_FACE);
                glEnable(GL_DEPTH_TEST);
                glDepthFunc(GL_LEQUAL);
                glDepthMask(true);
                glUseProgram(program);
                final var fogInput = stack.callocFloat(12);
                fogInput.put(4, 1000).put(5, 2000).put(6, 1000).put(7, 2000);
                buffer(program, "Fog", this.fog, 0, fogInput);
                final var matrix = stack.callocFloat(16);
                matrix.put(0, 1).put(5, 1).put(15, 1);
                buffer(program, "Projection", this.projection, 2, matrix);
                sample(program, "Sampler1", this.overlay, 1, stack.floats(0, 0, 0, 1));
            }
        }

        private void draw(final float distance, final float alpha, final int[] rows) {
            this.draw(distance, alpha, rows, true);
        }

        private void draw(final float distance, final float alpha, final int[] rows, final boolean playerFade) {
            try (var stack = MemoryStack.stackPush()) {
                final var transforms = stack.callocFloat(40);
                for (final int index : new int[]{0, 5, 10, 15, 16, 21, 26, 31, 32, 33, 34, 35}) {
                    transforms.put(index, 1);
                }
                transforms.put(14, -distance);
                if (Boolean.TRUE.equals(this.irisFallback)) {
                    glUniformMatrix4fv(glGetUniformLocation(this.program, "ModelViewMat"), false, transforms.limit(16));
                } else {
                    buffer(this.program, this.irisFallback == null ? "DynamicTransforms" : "iris_DynamicTransforms", this.dynamic, 1, transforms);
                }
                if (this.irisFallback != null) {
                    final var uniforms = new BedrockIrisAlphaUniforms(this.program);
                    BedrockShaderAlpha.bind(.5F, false, playerFade, uniforms::bind);
                }
                sample(this.program, "Sampler0", this.texture, 0, stack.floats(0, 1, 0, alpha));
                glClearColor(1, 0, 0, 1);
                glClearDepth(1);
                glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
                glDrawArrays(GL_TRIANGLES, 0, 3);
                final var pixels = stack.mallocFloat(8 * 8 * 4);
                final var depths = stack.mallocFloat(8 * 8);
                glReadPixels(0, 0, 8, 8, GL_RGBA, GL_FLOAT, pixels);
                glReadPixels(0, 0, 8, 8, GL_DEPTH_COMPONENT, GL_FLOAT, depths);
                for (int y = 0; y < 8; y++) {
                    for (int x = 0; x < 8; x++) {
                        final boolean kept = (rows[y] & 1 << x) != 0;
                        final String context = "iris=" + this.irisFallback + ", depth=" + distance + ", alpha=" + alpha + ", pixel=" + x + "," + y;
                        assertEquals(kept ? 0F : 1F, pixels.get((y * 8 + x) * 4), .00001F, context);
                        assertEquals(kept ? 1F : 0F, pixels.get((y * 8 + x) * 4 + 1), .00001F, context);
                        assertEquals(kept ? .5F : 1F, depths.get(y * 8 + x), .00001F, context);
                    }
                }
            }
        }

        @Override
        public void close() {
            glUseProgram(0);
            glBindFramebuffer(GL_FRAMEBUFFER, 0);
            glBindVertexArray(0);
            glDeleteFramebuffers(this.framebuffer);
            glDeleteVertexArrays(this.vao);
            glDeleteBuffers(this.vertices);
            glDeleteBuffers(this.fog);
            glDeleteBuffers(this.dynamic);
            glDeleteBuffers(this.projection);
            glDeleteTextures(this.color);
            glDeleteTextures(this.depth);
            glDeleteTextures(this.texture);
            glDeleteTextures(this.overlay);
        }
    }

}
