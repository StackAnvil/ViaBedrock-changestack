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

import static org.junit.jupiter.api.Assertions.*;

import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;

import net.raphimc.viabedrock.protocol.model.SkinData;

import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.List;

final class BedrockSkinAnimationTest {

    @Test
    void normalizesNativeVerticalStripGeometryAndBottomOriginMeshUvs() {
        final JsonObject model = model(32, 64);
        final var image = new BufferedImage(32, 64, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(3, 7, 0xFF112233);
        image.setRGB(3, 39, 0xFF445566);
        final var data = new SkinData.AnimationData(image, 1, 2, 1);
        BedrockSkinAnimation.normalizeGeometry(model, data);
        final var uv =
                model.getAsJsonArray("bones")
                        .get(0)
                        .getAsJsonObject()
                        .getAsJsonObject("poly_mesh")
                        .getAsJsonArray("uvs")
                        .get(0)
                        .getAsJsonArray();
        assertEquals(0.5F, uv.get(1).getAsFloat());
        final var animation = new BedrockSkinAnimation(data, parse(model));
        assertEquals(32, animation.frame(0).getHeight());
        assertEquals(0xFF112233, animation.frame(0).getRGB(3, 7));
        assertEquals(0xFF445566, animation.frame(1).getRGB(3, 7));
        assertEquals(0, animation.frameIndex(0));
    }

    @Test
    void handlesHorizontalBodyFramesAndLinearWraparound() {
        final JsonObject model = model(64, 32);
        final var image = new BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(5, 8, 0xFF112233);
        image.setRGB(37, 8, 0xFF445566);
        final var data = new SkinData.AnimationData(image, 2, 2, 0);
        BedrockSkinAnimation.normalizeGeometry(model, data);
        final var animation = new BedrockSkinAnimation(data, parse(model));
        assertEquals(32, animation.frame(0).getWidth());
        assertEquals(0xFF445566, animation.frame(1).getRGB(5, 8));
        assertEquals(0, animation.frameIndex(0));
        assertEquals(0, animation.frameIndex(Math.nextDown(1F / 7)));
        assertEquals(1, animation.frameIndex(Math.nextUp(1F / 7)));
        assertEquals(0, animation.frameIndex(2F / 7));
    }

    @Test
    void acceptsFrameSizedGeometryAndRejectsIncompleteOrUnboundedStrips() {
        final JsonObject model = model(32, 32);
        final var data =
                new SkinData.AnimationData(
                        new BufferedImage(32, 512, BufferedImage.TYPE_INT_ARGB), 2, 16, 0);
        BedrockSkinAnimation.normalizeGeometry(model, data);
        final var animation = new BedrockSkinAnimation(data, parse(model));
        assertEquals(15, animation.frameIndex(15F / 7));
        assertEquals(0, animation.frameIndex(16F / 7));
        assertThrows(IllegalArgumentException.class, () -> animation.frame(16));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        new BedrockSkinAnimation(
                                new SkinData.AnimationData(data.image(), 2, Float.NaN, 0),
                                parse(model)));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        new BedrockSkinAnimation(
                                new SkinData.AnimationData(data.image(), 2, 512, 0), parse(model)));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        new BedrockSkinAnimation(
                                new SkinData.AnimationData(
                                        new BufferedImage(32, 511, BufferedImage.TYPE_INT_ARGB),
                                        2,
                                        16,
                                        0),
                                parse(model)));
    }

    @Test
    void followsBlinkControllerStateBoundariesAndSamplesEachOpenEvaluation() {
        final var draws = new ArrayDeque<Double>(List.of(0.5, 1.0, 0.5, 0.0));
        final var animation =
                new BedrockSkinAnimation(
                        new SkinData.AnimationData(
                                new BufferedImage(32, 64, BufferedImage.TYPE_INT_ARGB), 1, 2, 1),
                        parse(model(32, 32)),
                        draws::removeFirst);
        assertEquals(0, animation.frameIndex(0));
        assertEquals(0, animation.frameIndex(0.1F));
        assertEquals(0, animation.frameIndex(4F)); // High threshold keeps the eyes open.
        assertEquals(0, animation.frameIndex(4F)); // Repeated render passes do not resample.
        assertEquals(0, animation.frameIndex(4.01F)); // Enter blink after a new low threshold.
        assertTrue(draws.isEmpty());
        assertEquals(1, animation.frameIndex(4.02F));
        assertEquals(1, animation.frameIndex(4.11F));
        assertEquals(1, animation.frameIndex(4.12F)); // Exit transition keeps this state's value.
        draws.addAll(List.of(0.5, 1.0));
        assertEquals(0, animation.frameIndex(4.13F));
        assertTrue(draws.isEmpty());
        assertEquals(0, animation.frameIndex(0)); // A new entity lifetime resets the controller.
        assertEquals(0, animation.frameIndex(0.1F));
    }

    @Test
    void appliesBlinkExpressionOnlyToFacesAndKeepsLifetimePhase() {
        final var animation =
                new BedrockSkinAnimation(
                        new SkinData.AnimationData(
                                new BufferedImage(32, 512, BufferedImage.TYPE_INT_ARGB), 2, 16, 1),
                        parse(model(32, 32)),
                        () -> {
                            throw new AssertionError("Body animation sampled blink randomness");
                        });
        assertEquals(6, animation.frameIndex(10));
        assertEquals(13, animation.frameIndex(11));
        assertEquals(0, animation.frameIndex(-1));
        assertThrows(IllegalArgumentException.class, () -> animation.frameIndex(Float.NaN));
        assertThrows(
                IllegalArgumentException.class,
                () -> animation.frameIndex(Float.POSITIVE_INFINITY));
    }

    private static JsonObject model(final int width, final int height) {
        final var model =
                JsonParser.parseString(
                                """
                                {"description":{"identifier":"geometry.animation","texture_width":32,"texture_height":32},
                                 "bones":[{"name":"head","pivot":[0,24,0],"rotation":[0,0,0],
                                  "poly_mesh":{"normalized_uvs":true,"uvs":[[0.25,0.75]]}}]}
                                """)
                        .getAsJsonObject();
        model.getAsJsonObject("description").addProperty("texture_width", width);
        model.getAsJsonObject("description").addProperty("texture_height", height);
        return model;
    }

    private static BedrockGeometryModel parse(final JsonObject model) {
        final JsonObject data = new JsonObject();
        final var models = new JsonArray();
        models.add(model);
        data.add("minecraft:geometry", models);
        return BedrockGeometryModel.fromJson(data).getFirst();
    }

}
