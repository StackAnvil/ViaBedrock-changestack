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
import com.viaversion.viafabricplus.bedrock.render.BedrockActorTint;
import com.viaversion.viafabricplus.bedrock.render.BedrockShaderAlpha;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorPattern;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorPattern.Layer;
import com.viaversion.viafabricplus.bedrock.render.BedrockShaderPattern;
import com.viaversion.viafabricplus.bedrock.render.BedrockShaderTint;
import com.viaversion.viafabricplus.bedrock.render.EglTestContext;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import io.github.douira.glsl_transformer.ast.transform.JobParameters;
import io.github.douira.glsl_transformer.ast.transform.SingleASTTransformer;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.util.Set;
import net.irisshaders.iris.gl.blending.AlphaTest;
import net.irisshaders.iris.gl.blending.AlphaTestFunction;
import net.irisshaders.iris.gl.state.ShaderAttributeInputs;
import net.irisshaders.iris.pipeline.transform.Patch;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.pipeline.transform.parameter.VanillaParameters;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.lwjgl.system.MemoryStack;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL33C.*;

/** Real driver coverage checks. Enable with EGL_PLATFORM=surfaceless on Mesa machines. */
@EnabledIfEnvironmentVariable(named = "STACKANVIL_IRIS_ALPHA_GPU_TESTS", matches = "1")
final class BedrockIrisAlphaGpuTest {

    @Test
    void testsSourceCoverageAndRestoresEveryJavaComparisonInSharedPrograms() {
        EglTestContext.run(BedrockIrisAlphaGpuTest::verifyPrograms);
    }

    @Test
    void composesColorAndCoverageThroughSamplerHelpersWithoutChangingOtherImagesOrJavaDraws() {
        EglTestContext.run(() -> {
            final int vao = glGenVertexArrays();
            final int source = glGenTextures();
            final int override = glGenTextures();
            final int mask = glGenTextures();
            glBindVertexArray(vao);
            glVertexAttrib2f(0, 0.25F, 0.5F);
            glViewport(0, 0, 1, 1);
            glDisable(GL_BLEND);
            glDisable(GL_DEPTH_TEST);
            // Black/transparent overwrites and discards; opaque blue overwrites;
            // a tiny nonzero RGB with partial alpha keeps the base (ceil, not round).
            final float[][] masks = {{0, 0, 0, 0}, {0, 0, 1, 1}, {0, 0, 0.001F, 0.75F}};
            try {
                for (boolean fallback : new boolean[] {false, true}) {
                    final String attribute = fallback ? "UV0" : "iris_UV0";
                    final String vertex = "#version 330 core\nlayout(location=0) in vec2 " + attribute + ";"
                            + "void main(){ vec2 p=vec2((gl_VertexID<<1)&2,gl_VertexID&2);gl_Position=vec4(p*2-1,0,1);}";
                    final String fragment = """
                            #version 330 core
                            uniform sampler2D gtexture, otherImage;
                            uniform int method;
                            out vec4 fragColor;
                            vec4 readImage(sampler2D image, vec2 uv);
                            vec4 readImage(float value, vec2 uv) { return vec4(value); }
                            vec4 readImage(sampler2D image, vec2 uv) {
                                if(method==1) return textureLod(image,uv,0.0);
                                if(method==2) return textureGrad(image,uv,vec2(0),vec2(0));
                                return texture(image,uv);
                            }
                            vec4 forwardImage(sampler2D image, vec2 uv) { return readImage(image,uv); }
                            void main() {
                                fragColor = forwardImage(gtexture, vec2(0.25,0.5));
                                fragColor.rgb += forwardImage(otherImage, vec2(0.25,0.5)).rgb * 0.1;
                                fragColor += readImage(0.0,vec2(0));
                            }
                            """;
                    final int vs = shader(GL_VERTEX_SHADER, transformed(vertex, PatchShaderType.VERTEX, fallback));
                    final int fs = shader(GL_FRAGMENT_SHADER, transformed(fragment, PatchShaderType.FRAGMENT, fallback));
                    final int program = glCreateProgram();
                    try {
                        glAttachShader(program, vs);
                        glAttachShader(program, fs);
                        glLinkProgram(program);
                        assertEquals(GL_TRUE, glGetProgrami(program, GL_LINK_STATUS), glGetProgramInfoLog(program));
                        glUseProgram(program);
                        glUniform1i(glGetUniformLocation(program, "gtexture"), 1);
                        glUniform1i(glGetUniformLocation(program, "otherImage"), 1);
                        final var uniforms = new BedrockIrisAlphaUniforms(program);
                        for (int method = 0; method < 3; method++) {
                            glUniform1i(glGetUniformLocation(program, "method"), method);
                            for (float alpha : new float[] {0.25F, 0.5F, 0.75F, 1F}) {
                                texture(0, source, alpha, 1 - alpha);
                                pixel(1, override, new float[] {1, 0, 0, 1});
                                for (int index = 0; index < masks.length; index++) {
                                    pixel(BedrockIrisMaskedTexture.UNIT, mask, masks[index]);
                                    for (int mode : new int[] {2, 1, 0, 2, 0}) {
                                        final boolean nativeDraw = mode != 0;
                                        final boolean masked = mode == 2;
                                        BedrockShaderAlpha.bind(nativeDraw ? 0.5F : Float.NaN, masked, uniforms::bind);
                                        glClearColor(1, 1, 0, 1);
                                        glClear(GL_COLOR_BUFFER_BIT);
                                        glDrawArrays(GL_TRIANGLES, 0, 3);
                                        final boolean keepBase = !masked || index == 2;
                                        final boolean kept = !nativeDraw || (keepBase ? alpha > 0.5F : index == 1);
                                        final float[] expected = !kept ? new float[] {1, 1, 0, 1} : !masked ? new float[] {1, 0, 0, 1}
                                                : !keepBase ? new float[] {0.1F, 0, 1, 1} : new float[] {0.1F, 1, 0, alpha};
                                        try (var stack = MemoryStack.stackPush()) {
                                            final var value = stack.malloc(4);
                                            glReadPixels(0, 0, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, value);
                                            for (int channel = 0; channel < 4; channel++) {
                                                assertEquals(Math.round(expected[channel] * 255),
                                                    Byte.toUnsignedInt(value.get(channel)), 1, "mode=" + mode + " mask=" + index + " channel=" + channel);
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } finally {
                        glUseProgram(0);
                        glDeleteProgram(program);
                        glDeleteShader(vs);
                        glDeleteShader(fs);
                    }
                }
            } finally {
                glDeleteTextures(source);
                glDeleteTextures(override);
                glDeleteTextures(mask);
                glDeleteVertexArrays(vao);
            }
        });
    }

    @Test
    void composesOrderedNativePatternsThroughPackHelpersAndClearsTheirInputsForJavaDraws() {
        EglTestContext.run(() -> {
            final int vao = glGenVertexArrays();
            final int source = glGenTextures();
            final int override = glGenTextures();
            final int atlas = glGenTextures();
            try {
                glBindVertexArray(vao);
                glVertexAttrib2f(0, .25F, .5F);
                glViewport(0, 0, 1, 1);
                glDisable(GL_BLEND);
                glDisable(GL_DEPTH_TEST);
                pixel(0, source, new float[] {.2F, .4F, .6F, 0F});
                pixel(1, override, new float[] {1F, 0F, 0F, 1F});
                glActiveTexture(GL_TEXTURE0 + BedrockIrisMaskedTexture.PATTERN_UNIT);
                glBindTexture(GL_TEXTURE_2D, atlas);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, 2, 1, 0, GL_RGBA, GL_FLOAT,
                        new float[] {1F, .5F, .25F, 1F, .5F, 1F, .25F, .5F});
                final var pattern = new BedrockActorPattern(List.of(
                        new Layer(.2F, .4F, .6F, 1F, .25F, .5F, 0F, 0F),
                        new Layer(.8F, .3F, .4F, 1F, .75F, .5F, 0F, 0F)));
                for (boolean fallback : new boolean[] {false, true}) {
                    final String vertex = "#version 330 core\nlayout(location=0) in vec2 " + (fallback ? "UV0" : "iris_UV0")
                            + "; void main(){vec2 p=vec2((gl_VertexID<<1)&2,gl_VertexID&2);gl_Position=vec4(p*2-1,0,1);}";
                    final String fragment = """
                            #version 330 core
                            uniform sampler2D gtexture, otherImage;
                            uniform int method;
                            out vec4 fragColor;
                            vec4 readImage(sampler2D image, vec2 uv) {
                                if(method==1) return textureLod(image,uv,0.0);
                                if(method==2) return textureGrad(image,uv,vec2(0),vec2(0));
                                return texture(image,uv);
                            }
                            vec4 forwardImage(sampler2D image, vec2 uv) { return readImage(image,uv); }
                            void main() {
                                fragColor=forwardImage(gtexture,vec2(.25,.5));
                                fragColor.rgb+=forwardImage(otherImage,vec2(.25,.5)).rgb*.1;
                            }
                            """;
                    final int vs = shader(GL_VERTEX_SHADER, transformed(vertex, PatchShaderType.VERTEX, fallback));
                    final int fs = shader(GL_FRAGMENT_SHADER, transformed(fragment, PatchShaderType.FRAGMENT, fallback));
                    final int program = glCreateProgram();
                    try {
                        glAttachShader(program, vs);
                        glAttachShader(program, fs);
                        glLinkProgram(program);
                        assertEquals(GL_TRUE, glGetProgrami(program, GL_LINK_STATUS), glGetProgramInfoLog(program));
                        glUseProgram(program);
                        glUniform1i(glGetUniformLocation(program, "gtexture"), 1);
                        glUniform1i(glGetUniformLocation(program, "otherImage"), 1);
                        final var uniforms = new BedrockIrisAlphaUniforms(program);
                        for (int method = 0; method < 3; method++) {
                            glUniform1i(glGetUniformLocation(program, "method"), method);
                            for (boolean nativeDraw : new boolean[] {true, false, true, false}) {
                                BedrockShaderPattern.bind(nativeDraw ? pattern : null,
                                        () -> BedrockShaderAlpha.bind(nativeDraw ? BedrockShaderAlpha.OPAQUE_REFERENCE : Float.NaN, uniforms::bind));
                                glDrawArrays(GL_TRIANGLES, 0, 3);
                                try (var stack = MemoryStack.stackPush()) {
                                    final var actual = stack.malloc(4);
                                    glReadPixels(0, 0, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, actual);
                                    final float[] expected = nativeDraw ? new float[] {.4F, .25F, .125F, 1F} : new float[] {1F, 0F, 0F, 1F};
                                    for (int channel = 0; channel < 4; channel++) {
                                        assertEquals(Math.round(expected[channel] * 255), Byte.toUnsignedInt(actual.get(channel)), 1);
                                    }
                                    assertEquals(GL_NO_ERROR, glGetError());
                                }
                            }
                        }
                    } finally {
                        glUseProgram(0);
                        glDeleteProgram(program);
                        glDeleteShader(vs);
                        glDeleteShader(fs);
                    }
                }
            } finally {
                glDeleteTextures(source);
                glDeleteTextures(override);
                glDeleteTextures(atlas);
                glDeleteVertexArrays(vao);
            }
        });
    }

    private static void pixel(final int unit, final int texture, final float[] value) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, texture);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        try (var stack = MemoryStack.stackPush()) {
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, 1, 1, 0, GL_RGBA, GL_FLOAT, stack.floats(value));
        }
    }

    @Test
    void keepsOpaqueSamplesInsideShaderPackHandBranchesAndRestoresOrdinaryAlpha() {
        EglTestContext.run(() -> {
            final int vao = glGenVertexArrays();
            final int source = glGenTextures();
            try {
                glBindVertexArray(vao);
                glVertexAttrib2f(0, .5F, .5F);
                glViewport(0, 0, 1, 1);
                glDisable(GL_BLEND);
                glDisable(GL_DEPTH_TEST);
                for (final boolean fallback : new boolean[] {false, true}) {
                    final String attribute = fallback ? "UV0" : "iris_UV0";
                    final int vertex = shader(GL_VERTEX_SHADER, transformed("""
                        #version 330 core
                        layout(location=0) in vec2 %s;
                        void main() {
                            vec2 pos=vec2((gl_VertexID<<1)&2,gl_VertexID&2);
                            gl_Position=vec4(pos*2.0-1.0,0.0,1.0);
                        }
                        """.formatted(attribute), PatchShaderType.VERTEX, fallback));
                    final int fragment = shader(GL_FRAGMENT_SHADER, transformed("""
                        #version 330 core
                        uniform sampler2D gtexture;
                        out vec4 fragColor;
                        vec4 sampleColor(sampler2D image, vec2 uv) { return texture(image,uv); }
                        void main() {
                            vec4 color=sampleColor(gtexture,vec2(.5));
                            if(color.a<=.001) discard;
                            fragColor=color;
                        }
                        """, PatchShaderType.FRAGMENT, fallback));
                    final int program = glCreateProgram();
                    try {
                        glAttachShader(program, vertex);
                        glAttachShader(program, fragment);
                        glLinkProgram(program);
                        assertEquals(GL_TRUE, glGetProgrami(program, GL_LINK_STATUS), glGetProgramInfoLog(program));
                        glUseProgram(program);
                        glUniform1i(glGetUniformLocation(program, "gtexture"), 0);
                        final var uniforms = new BedrockIrisAlphaUniforms(program);
                        for (final float alpha : new float[] {0F, .25F, .5F, .75F, 1F}) {
                            texture(0, source, alpha, alpha);
                            for (final float reference : new float[] {Float.NaN, -1F, .5F, -1F, Float.NaN}) {
                                BedrockShaderAlpha.bind(reference, uniforms::bind);
                                glClearColor(1, 0, 0, 1);
                                glClear(GL_COLOR_BUFFER_BIT);
                                glDrawArrays(GL_TRIANGLES, 0, 3);
                                final boolean opaque = reference < 0;
                                final boolean kept = opaque || alpha > .001F && (Float.isNaN(reference) || alpha > reference);
                                try (var stack = MemoryStack.stackPush()) {
                                    final var pixel = stack.malloc(4);
                                    glReadPixels(0, 0, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, pixel);
                                    assertEquals(kept ? 0 : 255, Byte.toUnsignedInt(pixel.get(0)));
                                    assertEquals(kept ? 255 : 0, Byte.toUnsignedInt(pixel.get(1)));
                                    if (kept) {
                                        assertEquals(Math.round((opaque ? 1F : alpha) * 255), Byte.toUnsignedInt(pixel.get(3)), 1);
                                    }
                                }
                            }
                        }
                    } finally {
                        glUseProgram(0);
                        glDeleteProgram(program);
                        glDeleteShader(vertex);
                        glDeleteShader(fragment);
                    }
                }
            } finally {
                glDeleteTextures(source);
                glDeleteVertexArrays(vao);
            }
        });
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_TINT_MATERIALS", matches = ".+")
    void matchesNativeColorMaskFragmentsThroughSharedPackAndFallbackPrograms() throws Exception {
        final var controls = JsonParser.parseString(Files.readString(
            Path.of(System.getenv("STACKANVIL_NATIVE_TINT_MATERIALS")))).getAsJsonObject().getAsJsonArray("cases");
        EglTestContext.run(() -> {
            final int vao = glGenVertexArrays();
            final int source = glGenTextures();
            final int override = glGenTextures();
            glBindVertexArray(vao);
            glVertexAttrib2f(0, .5F, .5F);
            glViewport(0, 0, 1, 1);
            glDisable(GL_BLEND);
            glDisable(GL_DEPTH_TEST);
            try {
                for (final boolean fallback : new boolean[] {false, true}) {
                    final String attribute = fallback ? "UV0" : "iris_UV0";
                    final int vertex = shader(GL_VERTEX_SHADER, transformed("""
                        #version 330 core
                        layout(location=0) in vec2 %s;
                        void main() {
                            vec2 p=vec2((gl_VertexID<<1)&2,gl_VertexID&2);
                            gl_Position=vec4(p*2.0-1.0,0.0,1.0);
                        }
                        """.formatted(attribute), PatchShaderType.VERTEX, fallback));
                    final int fragment = shader(GL_FRAGMENT_SHADER, transformed("""
                        #version 330 core
                        uniform sampler2D gtexture;
                        uniform vec4 testOverlay, testVertex, testLightmap, testModulator, testFog;
                        uniform int unlit;
                        out vec4 fragColor;
                        vec4 readImage(sampler2D image, vec2 uv) { return texture(image,uv); }
                        void main() {
                            vec4 color=readImage(gtexture,vec2(.5));
                            color.rgb=mix(testOverlay.rgb,color.rgb,testOverlay.a);
                            color.rgb*=testVertex.rgb*testModulator.rgb;
                            if(unlit==0) color.rgb*=testLightmap.rgb;
                            color.rgb=mix(color.rgb,testFog.rgb,testFog.a);
                            fragColor=color;
                        }
                        """, PatchShaderType.FRAGMENT, fallback));
                    final int program = glCreateProgram();
                    try {
                        glAttachShader(program, vertex);
                        glAttachShader(program, fragment);
                        glLinkProgram(program);
                        assertEquals(GL_TRUE, glGetProgrami(program, GL_LINK_STATUS), glGetProgramInfoLog(program));
                        glUseProgram(program);
                        glUniform1i(glGetUniformLocation(program, "gtexture"), 1);
                        pixel(1, override, new float[] {1, 0, 1, 1});
                        final var uniforms = new BedrockIrisAlphaUniforms(program);
                        int checked = 0;
                        for (final var entry : controls) {
                            final var control = entry.getAsJsonObject();
                            if (!control.get("alphaTest").getAsBoolean()) {
                                continue;
                            }
                            final float[] texture = array(control, "texture");
                            final float[] tint = array(control, "tint");
                            pixel(0, source, texture);
                            for (final String name : new String[] {"overlay", "vertex", "lightmap", "modulator", "fog"}) {
                                final var value = array(control, name);
                                glUniform4f(glGetUniformLocation(program, "test" + Character.toUpperCase(name.charAt(0)) + name.substring(1)),
                                    value[0], value[1], value[2], value[3]);
                            }
                            glUniform1i(glGetUniformLocation(program, "unlit"), control.get("ignoreLighting").getAsBoolean() ? 1 : 0);
                            final var sampled = new BedrockActorTint(tint[0], tint[1], tint[2], tint[3]);
                            BedrockShaderTint.bind(sampled,
                                () -> BedrockShaderAlpha.bind(0F, uniforms::bind));
                            glClearColor(1, 1, 0, 1);
                            glClear(GL_COLOR_BUFFER_BIT);
                            glDrawArrays(GL_TRIANGLES, 0, 3);
                            final float[] expected = control.get("discarded").getAsBoolean() ? new float[] {1, 1, 0, 1} : array(control, "expected");
                            try (var stack = MemoryStack.stackPush()) {
                                final var value = stack.malloc(4);
                                glReadPixels(0, 0, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, value);
                                for (int channel = 0; channel < 4; channel++) {
                                    assertEquals(Math.round(Math.clamp(expected[channel], 0F, 1F) * 255),
                                        Byte.toUnsignedInt(value.get(channel)), 1, "case=" + checked + " channel=" + channel);
                                }
                            }
                            checked++;
                        }
                        assertEquals(672, checked);
                    } finally {
                        glUseProgram(0);
                        glDeleteProgram(program);
                        glDeleteShader(vertex);
                        glDeleteShader(fragment);
                    }
                }
            } finally {
                glDeleteTextures(source);
                glDeleteTextures(override);
                glDeleteVertexArrays(vao);
            }
        });
    }

    private static float[] array(final JsonObject value, final String name) {
        final var elements = value.getAsJsonArray(name);
        final float[] result = new float[elements.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = elements.get(i).getAsFloat();
        }
        return result;
    }

    private static void verifyPrograms() {
        final int vao = glGenVertexArrays();
        final int source = glGenTextures();
        final int override = glGenTextures();
        try {
            glBindVertexArray(vao);
            glVertexAttrib2f(0, 0.25F, 0.5F);
            glViewport(0, 0, 1, 1);
            glDisable(GL_BLEND);
            glDisable(GL_DEPTH_TEST);
            for (boolean fallback : new boolean[] {false, true}) {
                for (var function : AlphaTestFunction.values()) {
                    final int program = program(function, fallback);
                    try {
                        glUseProgram(program);
                        glUniform1i(glGetUniformLocation(program, "gtexture"), 1);
                        glUniform1f(glGetUniformLocation(program, "iris_currentAlphaTest"), 0.5F);
                        final var uniforms = new BedrockIrisAlphaUniforms(program);
                        for (float alpha : new float[] {0F, 127F / 255F, 0.5F, 128F / 255F, 1F}) {
                            texture(0, source, alpha, 1F - alpha);
                            texture(1, override, 1F, 1F);
                            for (float outputAlpha : new float[] {0F, 0.25F, 0.5F, 0.75F, 1F}) {
                                glUniform1f(glGetUniformLocation(program, "outputAlpha"), outputAlpha);
                                // Reuse the same program in both directions, without recompilation.
                                for (float reference : new float[] {0.5F, Float.NaN, 0.5F, Float.NaN}) {
                                    BedrockShaderAlpha.bind(reference, uniforms::bind);
                                    glClearColor(1, 0, 0, 1);
                                    glClear(GL_COLOR_BUFFER_BIT);
                                    glDrawArrays(GL_TRIANGLES, 0, 3);
                                    final boolean kept = Float.isNaN(reference) ? compare(function, outputAlpha) : alpha > 0.5F;
                                    try (var stack = MemoryStack.stackPush()) {
                                        final var pixel = stack.malloc(4);
                                        glReadPixels(0, 0, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, pixel);
                                        assertEquals(kept ? 0 : 255, Byte.toUnsignedInt(pixel.get(0)),
                                            () -> function + " source=" + alpha + " output=" + outputAlpha + " native=" + !Float.isNaN(reference));
                                        assertEquals(kept ? 255 : 0, Byte.toUnsignedInt(pixel.get(1)));
                                        if (kept) {
                                            assertEquals(Math.round(outputAlpha * 255), Byte.toUnsignedInt(pixel.get(3)), 1);
                                        }
                                    }
                                }
                            }
                        }
                    } finally {
                        glUseProgram(0);
                        glDeleteProgram(program);
                    }
                }
            }
        } finally {
            glDeleteTextures(source);
            glDeleteTextures(override);
            glDeleteVertexArrays(vao);
        }
    }

    private static boolean compare(final AlphaTestFunction function, final float alpha) {
        return switch (function) {
            case NEVER -> false;
            case LESS -> alpha < 0.5F;
            case EQUAL -> alpha == 0.5F;
            case LEQUAL -> alpha <= 0.5F;
            case GREATER -> alpha > 0.5F;
            case NOTEQUAL -> alpha != 0.5F;
            case GEQUAL -> alpha >= 0.5F;
            case ALWAYS -> true;
        };
    }

    private static void texture(final int unit, final int texture, final float first, final float second) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, texture);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        try (var stack = MemoryStack.stackPush()) {
            final var pixels = stack.floats(0F, 1F, 0F, first, 0F, 1F, 0F, second);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, 2, 1, 0, GL_RGBA, GL_FLOAT, pixels);
        }
    }

    private static int program(final AlphaTestFunction function, final boolean fallback) {
        final String attribute = fallback ? "UV0" : "iris_UV0";
        final String vertex = """
            #version 330 core
            layout(location=0) in vec2 %s;
            out vec2 packUv;
            void main() {
                packUv = vec2(0.75, 0.5);
                vec2 pos = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
                gl_Position = vec4(pos * 2.0 - 1.0, 0.0, 1.0);
            }
            """.formatted(attribute);
        final String fragment = """
            #version 330 core
            uniform sampler2D gtexture;
            uniform float outputAlpha;
            uniform float iris_currentAlphaTest;
            in vec2 packUv;
            out vec4 fragColor;
            void main() {
                fragColor = vec4(texture(gtexture, packUv).rgb, outputAlpha);
                %s
            }
            """.formatted(BedrockIrisAlpha.javaAlphaTest(
                new AlphaTest(function, 0.5F).toExpression("fragColor.a", "iris_currentAlphaTest", "")));
        final int vs = shader(GL_VERTEX_SHADER, transformed(vertex, PatchShaderType.VERTEX, fallback));
        final int fs = shader(GL_FRAGMENT_SHADER, transformed(fragment, PatchShaderType.FRAGMENT, fallback));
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

    private static String transformed(final String source, final PatchShaderType type, final boolean fallback) {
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

}
