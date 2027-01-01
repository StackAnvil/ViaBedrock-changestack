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
import com.mojang.renderpearl.backend.opengl.GlConst;
import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonObject;
import java.util.HashMap;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.lwjgl.system.MemoryStack;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL33C.*;

@EnabledIfEnvironmentVariable(named = "STACKANVIL_IRIS_ALPHA_GPU_TESTS", matches = "1")
class BedrockActorDepthGpuTest {

    @Test
    void preservesNativeOcclusionAndWritesWithReversedDepthIncludingDiscardedTexels() {
        EglTestContext.run(() -> {
            final int framebuffer = glGenFramebuffers();
            final int color = glGenTextures();
            final int depth = glGenTextures();
            final int source = glGenTextures();
            final int vao = glGenVertexArrays();
            final int dynamic = glGenBuffers();
            final int fog = glGenBuffers();
            final var programs = new HashMap<RenderPipeline, Integer>();
            try (var stack = MemoryStack.stackPush()) {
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
                glDisable(GL_BLEND);
                glDisable(GL_CULL_FACE);
                int controls = 0;
                for (String function : List.of("Always", "Equal", "NotEqual", "Less", "LessEqual", "Greater", "GreaterEqual")) {
                    for (boolean write : new boolean[]{false, true}) {
                        for (boolean test : new boolean[]{false, true}) {
                            for (float alpha : new float[]{0F, 1F}) {
                                for (float nativeDepth : new float[]{.25F, .5F, .75F}) {
                                    final var definition = new JsonObject();
                                    definition.addProperty("depthFunc", function);
                                    final var states = new JsonArray();
                                    if (!write) {
                                        states.add("DisableDepthWrite");
                                    }
                                    if (!test) {
                                        states.add("DisableDepthTest");
                                    }
                                    definition.add("+states", states);
                                    final var materials = new JsonObject();
                                    materials.add("control:entity_alphatest", definition);
                                    final var document = new JsonObject();
                                    document.add("materials", materials);
                                    final var material = BedrockActorMaterialDefinitions.read(List.of(document)).material("control").orElseThrow();
                                    final var pipeline = BedrockActorRenderTypes.selectPipeline(material, true, false);
                                    final int program = programs.computeIfAbsent(pipeline, BedrockActorMaterialsGpuTest::program);
                                    glUseProgram(program);
                                    glUniform1f(glGetUniformLocation(program, "inputDepth"), 1F - 2F * nativeDepth);
                                    glUniform4f(glGetUniformLocation(program, "inputVertex"), 1, 1, 1, 1);
                                    glUniform4f(glGetUniformLocation(program, "inputOverlay"), 0, 0, 0, 1);
                                    final var dynamicData = stack.callocFloat(40);
                                    for (int i = 0; i < 4; i++) {
                                        dynamicData.put(32 + i, 1F);
                                    }
                                    glBindBuffer(GL_UNIFORM_BUFFER, dynamic);
                                    glBufferData(GL_UNIFORM_BUFFER, dynamicData, GL_STATIC_DRAW);
                                    glBindBufferBase(GL_UNIFORM_BUFFER, 0, dynamic);
                                    glUniformBlockBinding(program, glGetUniformBlockIndex(program, "DynamicTransforms"), 0);
                                    final var fogData = stack.callocFloat(12);
                                    fogData.put(5, 1).put(7, 1);
                                    glBindBuffer(GL_UNIFORM_BUFFER, fog);
                                    glBufferData(GL_UNIFORM_BUFFER, fogData, GL_STATIC_DRAW);
                                    glBindBufferBase(GL_UNIFORM_BUFFER, 1, fog);
                                    glUniformBlockBinding(program, glGetUniformBlockIndex(program, "Fog"), 1);
                                    glActiveTexture(GL_TEXTURE0);
                                    glBindTexture(GL_TEXTURE_2D, source);
                                    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
                                    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
                                    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, 1, 1, 0, GL_RGBA, GL_FLOAT, stack.floats(1F, 0F, 0F, alpha));
                                    glDepthMask(true);
                                    glClearDepth(.5);
                                    glClearColor(0, 0, 1, 1);
                                    glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
                                    final var state = pipeline.getDepthStencilState();
                                    if (state == null) {
                                        glDisable(GL_DEPTH_TEST);
                                    } else {
                                        glEnable(GL_DEPTH_TEST);
                                        glDepthFunc(GlConst.toGl(state.depthTest()));
                                        glDepthMask(state.writeDepth());
                                    }
                                    glDrawArrays(GL_TRIANGLES, 0, 3);
                                    final boolean passed = alpha > .5F && (!test || switch (function) {
                                        case "Always" -> true;
                                        case "Equal" -> nativeDepth == .5F;
                                        case "NotEqual" -> nativeDepth != .5F;
                                        case "Less" -> nativeDepth < .5F;
                                        case "LessEqual" -> nativeDepth <= .5F;
                                        case "Greater" -> nativeDepth > .5F;
                                        case "GreaterEqual" -> nativeDepth >= .5F;
                                        default -> throw new AssertionError();
                                    });
                                    final var pixel = stack.mallocFloat(4);
                                    final var depthPixel = stack.mallocFloat(1);
                                    glReadPixels(0, 0, 1, 1, GL_RGBA, GL_FLOAT, pixel);
                                    glReadPixels(0, 0, 1, 1, GL_DEPTH_COMPONENT, GL_FLOAT, depthPixel);
                                    final String control = function + "/" + write + "/" + test + "/" + alpha + "/" + nativeDepth;
                                    assertEquals(passed ? 1F : 0F, pixel.get(0), .000001F, control);
                                    assertEquals(passed ? 0F : 1F, pixel.get(2), .000001F, control);
                                    assertEquals(passed && write && test ? 1F - nativeDepth : .5F, depthPixel.get(0), .000001F, control);
                                    controls++;
                                }
                            }
                        }
                    }
                }
                assertEquals(168, controls);
            } finally {
                glUseProgram(0);
                programs.values().forEach(program -> glDeleteProgram(program));
                glBindFramebuffer(GL_FRAMEBUFFER, 0);
                glDeleteFramebuffers(framebuffer);
                glDeleteTextures(color);
                glDeleteTextures(depth);
                glDeleteTextures(source);
                glDeleteBuffers(dynamic);
                glDeleteBuffers(fog);
                glDeleteVertexArrays(vao);
            }
        });
    }

}
