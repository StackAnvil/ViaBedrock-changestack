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
package com.viaversion.viafabricplus.bedrock.appearance;

import com.mojang.blaze3d.vertex.PoseStack;
import com.viaversion.viafabricplus.bedrock.render.BedrockGuiActorContext;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockGuiActorContextTest {

    @Test
    void foldedWingsStayNearTheTorsoWhenEnteringWaterAndResetOnTheNextStandingFrame() {
        try (var context = new BedrockGuiActorContext(UUID.randomUUID(), UUID.randomUUID())) {
            context.swimmingWings(.01F, 0);
            assertEquals(0, context.wingTransform().m31(), .02F);
            context.swimmingWings(1, 0);
            final var pose = new PoseStack();
            pose.scale(-.9375F, -.9375F, .9375F);
            pose.translate(0, -1.501F, 0);
            pose.mulPose(context.wingTransform());
            assertEquals(.3F, pose.last().pose().m31(), .001F);
            context.camera(0, 0);
            assertNull(context.wingTransform());
        }
    }

    @Test
    void portraitFadeModulatesTheFinishedPremultipliedTextureWithoutChangingAnotherPerspective() {
        try (var fading = new BedrockGuiActorContext(UUID.randomUUID(), UUID.randomUUID());
                var ordinary = new BedrockGuiActorContext(UUID.randomUUID(), UUID.randomUUID())) {
            fading.opacity(.5F);
            assertEquals(0x80808080, fading.compositeColor(0xFFFFFFFF));
            assertEquals(0x40201008, fading.compositeColor(0x80402010));
            assertEquals(0x80402010, ordinary.compositeColor(0x80402010));
            fading.opacity(0);
            assertEquals(0, fading.compositeColor(0xFFFFFFFF));
            assertThrows(IllegalArgumentException.class, () -> fading.opacity(Float.NaN));
        }
    }

    @Test
    void restoresPictureSubmissionAfterNestedFailureWithoutCreatingAnActorPerspective() {
        assertFalse(BedrockGuiActorContext.inPicture());
        assertNull(BedrockGuiActorContext.current());
        assertThrows(IllegalArgumentException.class, () -> BedrockGuiActorContext.picture(() -> {
            assertTrue(BedrockGuiActorContext.inPicture());
            assertThrows(IllegalStateException.class, () -> BedrockGuiActorContext.picture(() -> {
                assertTrue(BedrockGuiActorContext.inPicture());
                throw new IllegalStateException();
            }));
            assertTrue(BedrockGuiActorContext.inPicture());
            assertNull(BedrockGuiActorContext.current());
            throw new IllegalArgumentException();
        }));
        assertFalse(BedrockGuiActorContext.inPicture());
        assertNull(BedrockGuiActorContext.current());
    }

    @Test
    void keepsGuiClockAndScriptVariablesSeparateFromWorldAndOtherPortraits() throws Exception {
        final var graph = BedrockActorAnimation.read(JsonParser.parseString("""
            {"animations":{"idle":"animation.idle"},"scripts":{
             "initialize":["v.counter=0;"],"pre_animation":["v.counter=v.counter+1;"],"animate":["idle"]}}
            """).getAsJsonObject(), Map.of(), JsonParser.parseString("""
            {"animation.idle":{"loop":true,"bones":{"head":{"position":["v.counter",0,0]}}}}
            """).getAsJsonObject(), new JsonObject(), "1.10.0");
        final var world = graph.playback();
        final var frame = new BedrockActorAnimation.Frame(Map.of("is_in_ui", true), Map.of());
        final var gui = new BedrockGuiActorContext(UUID.randomUUID(), UUID.randomUUID());
        final var other = new BedrockGuiActorContext(UUID.randomUUID(), UUID.randomUUID());
        final var guiActor = gui.playback(world);
        assertNotSame(world, guiActor);
        assertSame(guiActor, gui.playback(world));
        assertEquals(1, guiActor.sample(0, frame).get("head").position().x());
        assertEquals(2, guiActor.sample(1, frame).get("head").position().x());
        assertEquals(1, world.sample(0, frame).get("head").position().x());
        assertEquals(1, other.playback(world).sample(0, frame).get("head").position().x());
        assertNotSame(guiActor, gui.playback(graph.playback()));
    }

    @Test
    void correctsPipUniformDepthScaleWithoutChangingWorldOrOrdinaryGuiTransforms() {
        for (final int guiScale : new int[] {1, 2, 3}) {
            final var pose = new PoseStack();
            pose.translate(40 * guiScale, 65 * guiScale, 0);
            pose.scale(60 * guiScale, 60 * guiScale, -60 * guiScale);
            pose.pushPose();
            BedrockGuiActorContext.correctPose(pose, 60, guiScale);
            pose.translate(0, 0, -5);
            final var matrix = pose.last().pose();
            assertEquals(60 * guiScale, matrix.m00(), .00001F);
            assertEquals(-60 * guiScale, matrix.m11(), .00001F);
            assertEquals(1, matrix.m22(), .00001F);
            assertEquals(-5, matrix.m32(), .00001F);
            assertEquals(40 * guiScale, matrix.m30(), .00001F);
            pose.popPose();
            assertEquals(-60 * guiScale, pose.last().pose().m22(), .00001F);
        }
    }

    @Test
    void retainsGuiEffectsAndRejectsUnimplementedSubmissionInsteadOfPlayingIntoWorld() throws Exception {
        final var graph = BedrockActorAnimation.read(JsonParser.parseString("{\"sound_effects\":{\"click\":\"gui.click\"}}").getAsJsonObject(),
                Map.of(), new JsonObject(), new JsonObject(), "1.10.0").playback();
        final var gui = new BedrockGuiActorContext(UUID.randomUUID(), UUID.randomUUID());
        gui.requireSupportedEffects();
        final var sound = graph.soundCue(new BedrockAnimationSound(0, "click", "head"));
        gui.sound(sound);
        assertEquals(List.of(sound), gui.sounds());
        assertThrows(IllegalArgumentException.class, gui::requireSupportedEffects);
        gui.camera(0, 0);
        gui.requireSupportedEffects();
    }

    @Test
    void liveMobPortraitUsesTheControlCameraWithoutRotatingWorldFrames() {
        final var frame = new LivingEntityRenderState();
        frame.bodyRot = 85;
        try (var gui = new BedrockGuiActorContext(UUID.randomUUID(), UUID.randomUUID())) {
            gui.camera(12, -24);
            gui.scoped(() -> {
                BedrockGuiActorContext.extracted(frame);
                return null;
            });
            assertSame(gui, BedrockGuiActorContext.frame(frame));
            assertEquals(12F, frame.xRot);
            assertEquals(-24F, frame.bodyRot);
            assertEquals(0F, frame.yRot);
        }
        frame.bodyRot = 85;
        BedrockGuiActorContext.extracted(frame);
        assertNull(BedrockGuiActorContext.frame(frame));
        assertEquals(85F, frame.bodyRot);
    }

    @Test
    void retiresExtractedFramesAndEquipmentResourcesWithoutTouchingAnotherPerspective() {
        final var context = new BedrockGuiActorContext(UUID.randomUUID(), UUID.randomUUID());
        final var other = new BedrockGuiActorContext(UUID.randomUUID(), UUID.randomUUID());
        final var frame = new AvatarRenderState();
        final var otherFrame = new AvatarRenderState();
        context.scoped(() -> {
            BedrockGuiActorContext.extracted(frame);
            return null;
        });
        other.scoped(() -> {
            BedrockGuiActorContext.extracted(otherFrame);
            return null;
        });
        final Object key = new Object();
        final Object equipment = context.resource(key, "appearance", Object::new);
        assertSame(equipment, context.resource(key, "appearance", Object::new));
        assertNotSame(equipment, context.resource(key, "replacement", Object::new));
        final Object replacement = context.resource(new Object(), "appearance", Object::new);
        assertNotSame(equipment, replacement);
        context.close();
        assertNull(BedrockGuiActorContext.frame(frame));
        assertSame(other, BedrockGuiActorContext.frame(otherFrame));
        assertNotSame(replacement, context.resource(key, "appearance", Object::new));
        other.close();
    }

    @Test
    void restoresNestedGuiContextAfterSubmissionFailure() {
        final var outer = new BedrockGuiActorContext(UUID.randomUUID(), UUID.randomUUID());
        final var inner = new BedrockGuiActorContext(UUID.randomUUID(), UUID.randomUUID());
        assertNull(BedrockGuiActorContext.current());
        outer.scoped(() -> {
            assertSame(outer, BedrockGuiActorContext.current());
            assertThrows(IllegalStateException.class, () -> inner.scoped(() -> {
                assertSame(inner, BedrockGuiActorContext.current());
                throw new IllegalStateException("submission failed");
            }));
            assertSame(outer, BedrockGuiActorContext.current());
            return null;
        });
        assertNull(BedrockGuiActorContext.current());
    }

}
