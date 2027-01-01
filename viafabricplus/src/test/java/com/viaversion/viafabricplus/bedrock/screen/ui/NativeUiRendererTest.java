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
import net.pistonmaster.stackanvil.jsonui.NativeUiInput;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import net.pistonmaster.stackanvil.jsonui.NativeUiPresentation;

import com.google.gson.JsonObject;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import com.google.gson.JsonParser;
import java.util.List;
import java.util.Set;
import java.util.ArrayList;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Style;
import org.joml.Matrix3x2fStack;
import java.util.UUID;
import java.util.Map;
import net.pistonmaster.cubeconverter.resource.LanguageTable;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.FormattedCharSequence;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class NativeUiRendererTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void keyboardHoverPanelClearsTheFocusedSlotEvenWhenThePointerIsElsewhere() {
        final var graphics = mock(GuiGraphicsExtractor.class);
        final var images = mock(NativeUiImages.class);
        final var font = mock(Font.class);
        final var text = FormattedCharSequence.forward("Emerald", Style.EMPTY);
        when(font.width(text)).thenReturn(39);
        when(graphics.pose()).thenReturn(new Matrix3x2fStack(4));
        when(images.image(any(NativeUiScene.Node.class))).thenReturn(new NativeUiImages.Image(null, 16, 16, null));
        final var animations = new NativeUiAnimations();
        final var renderer = new NativeUiRenderer(font, images);
        assertTrue(renderer.hoverText(graphics, List.of(text), 323, 192, 640, 360, animations,
            new NativeUiInput.Bounds(332, 183, 18, 18)));
        verify(images).draw(eq(graphics), argThat(box -> box.bounds().equals(new NativeUiLayout.Rect(351, 202, 48, 18))),
            eq(0xFFFFFFFF), eq(animations));
    }

    @Test
    void splashUsesTheHighestUsablePackWithoutTreatingNumbersAsText() {
        final var base = new InMemoryContent();
        base.putString("splashes.json", "{\"splashes\":[\"Lower layer\"]}");
        final var override = new InMemoryContent();
        override.putString("splashes.json", """
            {"splashes":[false,42,"","Copper kite test!",null]}
            """);
        assertEquals(List.of("Copper kite test!"), NativeUiSplash.candidates(List.of(base, override)));
        override.putString("splashes.json", """
            {"canMerge":true,"splashes":["Upper layer"]}
            """);
        assertEquals(List.of("Lower layer", "Upper layer"), NativeUiSplash.candidates(List.of(base, override)));
        override.putString("splashes.json", "{");
        assertEquals(List.of("Lower layer"), NativeUiSplash.candidates(List.of(base, override)));
    }

    @Test
    void longSplashesUseTheNearestWordBreakOrHyphenateWithoutDamagingUnicode() {
        assertEquals(List.of("12345678901234567890"), NativeUiSplash.split("12345678901234567890"));
        assertEquals(List.of("Copper kites above", "the north tower!"), NativeUiSplash.split("Copper kites above the north tower!"));
        assertEquals(List.of("abcdefghij-", "雪klmnopqrst"), NativeUiSplash.split("abcdefghij雪klmnopqrst"));
    }

    @Test
    void splashPulseFitsLongTextToTheViewportAndTheSpaceAboveItsAnchor() {
        assertEquals(1F, NativeUiSplash.scale(0, 80, 120, 640, false));
        assertEquals(1.04F, NativeUiSplash.scale(0.5 / 2.3, 80, 120, 640, false), 0.0001F);
        assertEquals(0.475F, NativeUiSplash.scale(0, 400, 120, 200, false));
        assertEquals(0.5F, NativeUiSplash.scale(0, 100, 20, 200, false));
    }

    @Test
    void trialCountdownUsesPackTextAndOnlyDisplaysWholeSecondsLeftInTheWorld() {
        final var texts = new LanguageTable(Map.of("trial.pauseScreen.remainingTime", "%s left"));
        assertEquals("90:00 left", NativeUiRenderer.trialTime(texts, 1397, 1397));
        assertEquals("89:59 left", NativeUiRenderer.trialTime(texts, 1398, 1397));
        assertEquals("89:42 left", NativeUiRenderer.trialTime(texts, 1745, 1397));
        assertEquals("09:01 left", NativeUiRenderer.trialTime(texts, 97180, 0));
        assertEquals("00:00 left", NativeUiRenderer.trialTime(texts, 108001, 0));
    }

    @Test
    void hoverPanelMovesLeftAndUpAtTheScreenEdgeAndPreservesStyledText() {
        final var graphics = mock(GuiGraphicsExtractor.class);
        final var images = mock(NativeUiImages.class);
        final var font = mock(Font.class);
        final var text = FormattedCharSequence.forward("Iron Ingot", Style.EMPTY);
        when(font.width(text)).thenReturn(52);
        final var renderer = new NativeUiRenderer(font, images);
        final var animations = new NativeUiAnimations();
        assertFalse(renderer.hoverText(graphics, List.of(text), 195, 99, 200, 100, animations));
        verifyNoInteractions(graphics);
        when(graphics.pose()).thenReturn(new Matrix3x2fStack(4));
        when(images.image(any(NativeUiScene.Node.class))).thenReturn(new NativeUiImages.Image(null, 16, 16, null));
        assertTrue(renderer.hoverText(graphics, List.of(text), 195, 99, 200, 100, animations));
        verify(images).draw(eq(graphics), argThat(box -> box.bounds().equals(new NativeUiLayout.Rect(124, 82, 61, 18))),
            eq(0xFFFFFFFF), eq(animations));
        verify(graphics).text(font, text, 129, 87, 0xFFFFFFFF, false);
    }

    @Test
    void horizontalGradientPlacesTheFirstColorOnTheLeftAndKeepsTheControlBounds() {
        final var node = NativeUiScene.parse("""
            {"format":2,"root":{"type":"custom","renderer":"gradient_renderer","gradient_direction":"horizontal",
            "color1":[1,0.5,0],"color2":[0,0,1,0.5]}}
            """, Set.of()).root();
        final var bounds = new NativeUiLayout.Rect(16, 8, 120, 32);
        final var box = new NativeUiLayout.Box(node, bounds, bounds, null, null, 0, List.of());
        final var graphics = mock(GuiGraphicsExtractor.class);
        final var pose = new Matrix3x2fStack(4);
        when(graphics.pose()).thenReturn(pose);
        doAnswer(_ -> {
            assertEquals(16F, pose.m20(), 0.001F);
            assertEquals(40F, pose.m21(), 0.001F);
            assertEquals(136F, pose.m20() + pose.m10(), 0.001F);
            assertEquals(8F, pose.m21() + pose.m01(), 0.001F);
            return null;
        }).when(graphics).fillGradient(0, 0, 1, 1, 0x7FFF7F00, 0x3F0000FF);

        NativeUiRenderer.gradient(graphics, box, 0.5F);
        verify(graphics).fillGradient(0, 0, 1, 1, 0x7FFF7F00, 0x3F0000FF);
        assertEquals(0F, pose.m20());
    }

    @Test
    void flyingItemsDrawBetweenSlotsOutsideTheirZeroSizeControlUnlessClippedOrTransparent() {
        final var node = NativeUiScene.parse("""
            {"format":2,"root":{"type":"custom","renderer":"flying_item_renderer"}}
            """, Set.of("flying_item_renderer")).root();
        final var bounds = new NativeUiLayout.Rect(213.5F, 120, 0, 0);
        final var clip = new NativeUiLayout.Rect(0, 0, 427, 240);
        final var box = new NativeUiLayout.Box(node, bounds, clip, null, null, 0, List.of());
        assertTrue(NativeUiRenderer.visible(new NativeUiPresentation.Draw(box, 1, 1, true)));
        assertFalse(NativeUiRenderer.visible(new NativeUiPresentation.Draw(box, 0, 1, true)));
        final var clipped = new NativeUiLayout.Box(node, bounds, bounds, null, null, 0, List.of());
        assertFalse(NativeUiRenderer.visible(new NativeUiPresentation.Draw(clipped, 1, 1, true)));
    }

    @Test
    void measuresStyledParagraphsAndEmptyLinesInsteadOfLiteralEscapeSequences() {
        final var font = mock(Font.class, RETURNS_DEEP_STUBS);
        when(font.width(any(FormattedText.class))).thenAnswer(call -> (int) Math.ceil(((FormattedText) call.getArgument(0)).getString(32767).length() * 6.5F));
        when(font.getSplitter()).thenReturn(new StringSplitter((_, _) -> 6.5F));
        final var renderer = new NativeUiRenderer(font, mock(NativeUiImages.class));
        final String first = UUID.randomUUID().toString().substring(0, 35);
        final String second = UUID.randomUUID().toString().substring(0, 10);
        final var node = label(first + "\n\n" + second);
        final var size = renderer.intrinsic(node);
        assertEquals(Math.ceil(first.length() * 6.5F), size.width());
        assertEquals(30, size.height());
        final var escaped = label(first + "\\n" + second);
        assertEquals(Math.ceil((first.length() + second.length() + 2) * 6.5F), renderer.intrinsic(escaped).width());
        assertEquals(10, renderer.intrinsic(escaped).height());
        final var terminated = label("WW" + (char) 0 + "WWW\nWWW");
        assertEquals(13, renderer.intrinsic(terminated).width());
        assertEquals(10, renderer.intrinsic(terminated).height());
    }

    @Test
    void retainsWrappingForLiveScenesAndReleasesRetiredNodes() {
        final var font = mock(Font.class, RETURNS_DEEP_STUBS);
        when(font.split(any(FormattedText.class), anyInt())).thenReturn(List.of(FormattedCharSequence.EMPTY));
        final var renderer = new NativeUiRenderer(font, mock(NativeUiImages.class));
        final var root = label(UUID.randomUUID().toString());
        final var title = label(UUID.randomUUID().toString());
        renderer.constrained(root, 100);
        renderer.constrained(title, 100);
        renderer.retain(List.of(root));
        renderer.constrained(root, 100);
        verify(font, times(2)).split(any(FormattedText.class), eq(100));
        renderer.constrained(title, 100);
        verify(font, times(3)).split(any(FormattedText.class), eq(100));
        renderer.constrained(root, 50);
        verify(font).split(any(FormattedText.class), eq(50));
        renderer.reset();
        renderer.constrained(root, 50);
        verify(font, times(2)).split(any(FormattedText.class), eq(50));
    }

    @Test
    void truncatesNativeTextChannelsAndClampsOpacityAtSubmission() {
        final var node = label("A");
        node.properties().add("color", JsonParser.parseString("[0.3,0.5,0.75]"));
        // Bedrock 1.26.60.5 cached-glyph writes truncate each scaled RGBA channel.
        assertEquals(0x7F4C7FBF, NativeUiRenderer.color(node, .5F));
        node.properties().add("color", JsonParser.parseString("[0.25]"));
        assertEquals(0xFF3FFFFF, NativeUiRenderer.color(node, 1));
        node.properties().add("color", JsonParser.parseString("[-0.01,1.01,0.1]"));
        assertEquals(0xFF00FF19, NativeUiRenderer.color(node, 1.2F));
        assertEquals(0x0000FF19, NativeUiRenderer.color(node, -.1F));
    }

    @Test
    void submitsOnlyTheNativeAdmittedLinesAtAdjacentFloatBoundaries() {
        // Native 1.26.60.5 bitmap and MinecraftTen captures, including scaled second and third rows.
        final float[][] samples = {
            {10, .5F, 4, 1}, {10, 1, 8, 1}, {10, 1.5F, 12, 1},
            {10, 1, 18, 2}, {10, 1, 28, 3},
            {11.8125F, .5F, 5, 1}, {11.8125F, .5F, 11, 2}, {11.8125F, .5F, 17, 3},
            {11.8125F, 1, 10, 1}, {11.8125F, 1, 22, 2}, {11.8125F, 1, 34, 3},
            {11.8125F, 1.5F, 15, 1}, {11.8125F, 1.5F, 33, 2}, {11.8125F, 1.5F, 51, 3}
        };
        try (var viewport = mockStatic(NativeUiViewport.class)) {
            viewport.when(NativeUiViewport::current).thenReturn(new NativeUiViewport(640, 360, 2, 2));
            for (final var sample : samples) {
                final var node = label("WWW\nWWW\nWWW");
                node.properties().addProperty("font_line_height", sample[0]);
                node.properties().addProperty("font_scale_factor", sample[1]);
                final var font = drawingFont();
                final var renderer = new NativeUiRenderer(font, mock(NativeUiImages.class));
                final var submitted = new ArrayList<String>();
                final var graphics = graphics(font, submitted, new ArrayList<>());
                renderer.label(graphics, box(node, Math.nextDown(sample[2])), 1);
                assertEquals((int) sample[3] - 1, submitted.size(), "preceding float: " + sample[2]);
                submitted.clear();
                renderer.label(graphics, box(node, sample[2]), 1);
                assertEquals((int) sample[3], submitted.size(), "exact boundary: " + sample[2]);
                if (sample[3] < 3) {
                    assertTrue(submitted.getLast().endsWith("..."));
                } else {
                    assertEquals(List.of("WWW", "WWW", "WWW"), submitted);
                }
                // Height admission does not reduce the complete wrapped measurement or rebuild it on resize.
                assertEquals(3 * sample[0] * sample[1], renderer.constrained(node, 70).height());
                verify(font, times(3)).split(any(FormattedText.class), anyInt());
            }
        }
    }

    @Test
    void keepsFractionalGlyphSpacingWhenAdmissionUsesRoundedRows() {
        try (var viewport = mockStatic(NativeUiViewport.class)) {
            viewport.when(NativeUiViewport::current).thenReturn(new NativeUiViewport(640, 360, 2, 2));
            final var node = label("WWW\nWWW\nWWW");
            node.properties().addProperty("font_line_height", 11.8125F);
            final var font = drawingFont();
            final var positions = new ArrayList<Float>();
            new NativeUiRenderer(font, mock(NativeUiImages.class)).label(
                graphics(font, new ArrayList<>(), positions), box(node, 34), 1);
            assertEquals(List.of(1F, 12.5F, 24.5F), positions);
        }
    }

    @Test
    void submitsSelectedTrueTypeLabelsOnTheirDisplayGrid() {
        try (var viewport = mockStatic(NativeUiViewport.class)) {
            viewport.when(NativeUiViewport::current).thenReturn(new NativeUiViewport(640, 360, 2, 2));
            final var font = drawingFont();
            final var renderer = new NativeUiRenderer(font, mock(NativeUiImages.class));
            final var origins = new ArrayList<NativeUiFont.Origin>();
            final var graphics = mock(GuiGraphicsExtractor.class);
            final var pose = new Matrix3x2fStack(16);
            when(graphics.pose()).thenReturn(pose);
            doAnswer(_ -> {
                origins.add(new NativeUiFont.Origin(pose.m20(), pose.m21()));
                return null;
            }).when(graphics).text(eq(font), any(FormattedCharSequence.class), eq(0), eq(0), anyInt(), eq(false));
            for (final float[] sample : new float[][] {{10, 300}, {90, 300}, {170, 300}, {-10, -3}, {-.125F, -.125F}}) {
                final var node = label("W");
                node.properties().addProperty("font_origin_scale", 1.5F);
                final var bounds = new NativeUiLayout.Rect(sample[0], sample[1], 70, 28);
                final var box = new NativeUiLayout.Box(node, bounds, new NativeUiLayout.Rect(0, 0, 640, 360),
                        new NativeUiLayout.Size(70, 28), bounds, 0, List.of());
                renderer.label(graphics, box, 1);
            }
            assertEquals(List.of(new NativeUiFont.Origin(9.75F, 300.75F), new NativeUiFont.Origin(90, 300.75F),
                    new NativeUiFont.Origin(169.5F, 300.75F), new NativeUiFont.Origin(-9.75F, -1.5F),
                    new NativeUiFont.Origin(0, .75F)), origins);
        }
    }

    @Test
    void keepsTheSelfSizedLineOnOneRowWhenItsNativeWidthFitsTheFractionalBox() {
        try (var viewport = mockStatic(NativeUiViewport.class)) {
            viewport.when(NativeUiViewport::current).thenReturn(new NativeUiViewport(640, 360, 2, 2));
            // Smooth H advances at four times scale give a 92.85-unit line, which native rounds up to a 93-unit box.
            final var font = drawingFont(new StringSplitter((_, _) -> 5.8034F));
            final var renderer = new NativeUiRenderer(font, mock(NativeUiImages.class));
            final var title = label("HHHH");
            title.properties().addProperty("font_size", "extra_large");
            assertEquals(40, renderer.constrained(title, 93).height());
            final var submitted = new ArrayList<String>();
            final var bounds = new NativeUiLayout.Rect(0, 0, 93, 40);
            renderer.label(graphics(font, submitted, new ArrayList<>()), new NativeUiLayout.Box(title, bounds,
                new NativeUiLayout.Rect(0, 0, 640, 360), new NativeUiLayout.Size(93, 40), bounds, 0, List.of()), 1);
            assertEquals(List.of("HHHH"), submitted);
            // A box narrower than the native width still wraps.
            assertEquals(80, renderer.constrained(title, 92).height());
        }
    }

    private static NativeUiLayout.Box box(final NativeUiScene.Node node, final float height) {
        final var bounds = new NativeUiLayout.Rect(0, 0, 70, height);
        return new NativeUiLayout.Box(node, bounds, new NativeUiLayout.Rect(0, 0, 640, 360),
            new NativeUiLayout.Size(70, 30), bounds, 0, List.of());
    }

    private static Font drawingFont() {
        return drawingFont(new StringSplitter((codePoint, _) -> codePoint == '.' ? 2 : 6));
    }

    private static Font drawingFont(final StringSplitter splitter) {
        final var font = mock(Font.class, RETURNS_DEEP_STUBS);
        when(font.getSplitter()).thenReturn(splitter);
        when(font.width(any(FormattedCharSequence.class))).thenAnswer(call -> (int) Math.ceil(splitter.stringWidth((FormattedCharSequence) call.getArgument(0))));
        when(font.split(any(FormattedText.class), anyInt())).thenAnswer(call -> splitter
            .splitLines((FormattedText) call.getArgument(0), (int) call.getArgument(1), Style.EMPTY).stream()
            .map(Language.getInstance()::getVisualOrder).toList());
        return font;
    }

    private static GuiGraphicsExtractor graphics(final Font font, final List<String> text, final List<Float> positions) {
        final var graphics = mock(GuiGraphicsExtractor.class);
        final var pose = new Matrix3x2fStack(16);
        when(graphics.pose()).thenReturn(pose);
        doAnswer(call -> {
            final StringBuilder value = new StringBuilder();
            ((FormattedCharSequence) call.getArgument(1)).accept((_, _, codePoint) -> {
                value.appendCodePoint(codePoint);
                return true;
            });
            text.add(value.toString());
            positions.add(pose.m21());
            return null;
        }).when(graphics).text(eq(font), any(FormattedCharSequence.class), eq(0), eq(0), anyInt(), eq(false));
        return graphics;
    }

    private static NativeUiScene.Node label(final String value) {
        final var properties = new JsonObject();
        properties.addProperty("text", value);
        return new NativeUiScene.Node(UUID.randomUUID().toString(), "label", properties, List.of(), Integer.MIN_VALUE);
    }

}
