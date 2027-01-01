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
package com.viaversion.viafabricplus.bedrock.screen.ui;

import net.pistonmaster.stackanvil.jsonui.NativeUiFont;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class NativeUiFontTest {

    private static final NativeUiLayout.Metrics METRICS = new NativeUiLayout.Metrics() {
        @Override
        public NativeUiLayout.Size intrinsic(final NativeUiScene.Node node) {
            return NativeUiFont.intrinsic(node, 60, 1);
        }

        @Override
        public NativeUiLayout.Size constrained(final NativeUiScene.Node node, final float width) {
            return NativeUiFont.constrained(node, width, Math.ceilDiv(60, NativeUiFont.wrapWidth(node, width)));
        }
    };

    @Test
    void snapsBitmapLabelOriginsToTheNativeFontPixelGrid() {
        // Native 1.26.60.5 submitted model matrices, four font sizes and quarter-unit offsets.
        final float[][] cases = {
            {45, 35, .5F, 45, 36}, {190.25F, 35.25F, .5F, 190.25F, 36.25F},
            {335.5F, 35.5F, .5F, 335.5F, 36.5F}, {480.75F, 35.75F, .5F, 480.75F, 36.75F},
            {45, 95, 1, 45, 96}, {190.25F, 95.25F, 1, 190, 96},
            {335.5F, 95.5F, 1, 335.5F, 96.5F}, {480.75F, 95.75F, 1, 480.5F, 96.5F},
            {45, 160, 2, 45, 161}, {190.25F, 160.25F, 2, 190, 161},
            {335.5F, 160.5F, 2, 335, 161}, {480.75F, 160.75F, 2, 480, 161},
            {45, 240, 4, 44, 240}, {190.25F, 240.25F, 4, 190, 240},
            {335.5F, 240.5F, 4, 334, 240}, {480.75F, 240.75F, 4, 480, 240}
        };
        for (final float[] sample : cases) {
            assertEquals(new NativeUiFont.Origin(sample[3], sample[4]),
                NativeUiFont.origin(sample[0], sample[1], sample[2], 2));
        }
        assertEquals(new NativeUiFont.Origin(335.5F, 36.5F), NativeUiFont.origin(335.5F, 35.5F, .5F, 1));
        assertEquals(new NativeUiFont.Origin(480.5F, 36.5F), NativeUiFont.origin(480.75F, 35.75F, .5F, 1));
        assertEquals(new NativeUiFont.Origin(45, 36.333336F), NativeUiFont.origin(45.25F, 35.5F, 1, 3));
    }

    @Test
    void measuresNativeFontSizesAndAuthoredFactorsThroughWrappedStackLayout() {
        final JsonObject root = node("stack_panel", 30, "100%c");
        final JsonArray children = new JsonArray();
        for (final String size : new String[] {"small", "normal", "large", "extra_large"}) {
            final JsonObject label = node("label", 30, "default");
            label.addProperty("font_size", size);
            children.add(label);
        }
        root.add("children", children);
        final var box = layout(root);
        final float[] heights = {5, 20, 80, 360};
        float position = 0;
        for (int i = 0; i < heights.length; i++) {
            assertEquals(heights[i], box.children().get(i).bounds().height());
            assertEquals(position, box.children().get(i).bounds().y());
            position += heights[i];
        }
        assertEquals(position, box.bounds().height());

        children.get(3).getAsJsonObject().addProperty("font_scale_factor", .4F);
        children.get(0).getAsJsonObject().addProperty("font_scale_factor", .64F);
        final var scaled = layout(root);
        assertEquals(3.2F, scaled.children().getFirst().bounds().height(), .0001F);
        assertEquals(64F, scaled.children().get(3).bounds().height(), .0001F);
    }

    @Test
    void preservesFixedClippingAndZeroSizeWithoutRemappingResponseControls() {
        final JsonObject root = node("stack_panel", 30, "100%c");
        final JsonObject large = node("label", 30, 12);
        large.addProperty("font_size", "large");
        final JsonObject zero = node("label", "default", "default");
        zero.addProperty("font_scale_factor", 0);
        final JsonObject hidden = node("label", 30, 90);
        hidden.addProperty("font_scale_factor", -1);
        hidden.addProperty("visible", false);
        final JsonObject button = node("button", 30, 20);
        button.addProperty("action", 0);
        final JsonArray children = new JsonArray();
        for (final var child : new JsonObject[] {large, zero, hidden, button}) {
            children.add(child);
        }
        root.add("children", children);
        final var box = layout(root);
        assertEquals(12, box.children().getFirst().visibleBounds().height());
        assertEquals(0, box.children().get(1).bounds().width());
        assertEquals(0, box.children().get(1).bounds().height());
        assertEquals(0, box.children().get(2).bounds().height());
        assertEquals(12, box.children().get(3).bounds().y());
        assertEquals(0, box.children().get(3).node().action());
        hidden.addProperty("visible", true);
        assertThrows(IllegalArgumentException.class, () -> layout(root));
    }

    @Test
    void usesNativeNormalFallbackAndPreservesSmallFactorsWithoutClamping() {
        final JsonObject label = node("label", "default", "default");
        assertEquals(new NativeUiLayout.Rect(0, 0, 60, 10), layout(label).bounds());
        label.addProperty("font_size", "unknown");
        assertEquals(new NativeUiLayout.Rect(0, 0, 60, 10), layout(label).bounds());
        label.addProperty("font_scale_factor", .0625F);
        assertEquals(new NativeUiLayout.Rect(0, 0, 3.75F, .625F), layout(label).bounds());
    }

    @Test
    void keepsFractionalFamilyLineAdvancesThroughWrappedStackLayout() {
        final JsonObject root = node("stack_panel", 30, "100%c");
        final JsonObject title = node("label", 30, "default");
        title.addProperty("font_size", "large");
        title.addProperty("font_line_height", 11.8125F);
        final JsonObject fallback = node("label", 30, "default");
        final JsonArray children = new JsonArray();
        children.add(title);
        children.add(fallback);
        root.add("children", children);
        final var box = layout(root);
        assertEquals(94.5F, box.children().getFirst().bounds().height());
        assertEquals(94.5F, box.children().get(1).bounds().y());
        assertEquals(114.5F, box.bounds().height());
        assertEquals(11.8125F, NativeUiFont.lineHeight(box.children().getFirst().node()));
        assertEquals(10, NativeUiFont.lineHeight(box.children().get(1).node()));
        title.addProperty("font_line_height", -1);
        assertThrows(IllegalArgumentException.class, () -> layout(root));
    }

    @Test
    void keepsTheFractionalOriginOfUnsnappedMsdfLabels() {
        // A title at font scale 4 and UI scale 2 snaps bitmap origins to 2-unit steps; native leaves MSDF origins alone.
        final JsonObject label = node("label", "default", "default");
        label.addProperty("font_size", "extra_large");
        final var bitmap = NativeUiFont.origin(layout(label).node(), 309.5F, 118.25F, 4, 2);
        assertEquals(new NativeUiFont.Origin(308, 118), bitmap);
        label.addProperty("font_origin_snap", false);
        assertEquals(new NativeUiFont.Origin(309.5F, 119.25F), NativeUiFont.origin(layout(label).node(), 309.5F, 118.25F, 4, 2));
    }

    @Test
    void centersMsdfTitlesOnTheNativeHalfWidthGrid() {
        // Paired 1.26.60.5 extra_large smooth titles at UI scale 2: "A" (21-unit box) starts 0.16 units left of its
        // box and "AgB" (60 units) 2.02 units left, as the truncated half width predicts.
        assertEquals(-1F / 6F, NativeUiFont.msdfCenterOffset(21, 21, 4, 2), 1.0E-4F);
        assertEquals(-2F, NativeUiFont.msdfCenterOffset(60, 60, 4, 2), 1.0E-4F);
        // "HHHHHHHH" (186 units) starts 0.34 units left.
        assertEquals(-1F / 3F, NativeUiFont.msdfCenterOffset(186, 186, 4, 2), 1.0E-4F);
    }

    @Test
    void roundsLineWidthsUpAfterScalingLikeNative() {
        // Four smooth H glyphs advance 4 x 5.8034 units; an extra-large title (scale 4) measures ceil(92.85) = 93.
        assertEquals(93F / 4F, NativeUiFont.lineWidth(4 * 5.8034F, 4), 1.0E-6F);
        // Java's whole-unit width would round first: ceil(23.21) x 4 = 96, three units wider.
        assertEquals(10F, NativeUiFont.lineWidth(10, .8F), 1.0E-6F);
        assertEquals(0F, NativeUiFont.lineWidth(10, 0));
    }

    private static NativeUiLayout.Box layout(final JsonObject root) {
        root.addProperty("anchor_from", "top_left");
        root.addProperty("anchor_to", "top_left");
        final JsonObject scene = new JsonObject();
        scene.addProperty("format", 1);
        scene.add("root", root);
        return new NativeUiLayout(METRICS).layout(NativeUiScene.parse(scene.toString(), Set.of()).root(), 200, 500, Map.of());
    }

    private static JsonObject node(final String type, final Object width, final Object height) {
        final JsonObject node = new JsonObject();
        node.addProperty("type", type);
        final JsonArray size = new JsonArray();
        for (final Object value : new Object[] {width, height}) {
            if (value instanceof Number number) {
                size.add(number);
            } else {
                size.add(value.toString());
            }
        }
        node.add("size", size);
        return node;
    }

}
