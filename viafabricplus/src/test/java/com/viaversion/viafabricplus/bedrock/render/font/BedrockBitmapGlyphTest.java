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
package com.viaversion.viafabricplus.bedrock.render.font;

import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.viaversion.viafabricplus.bedrock.MinecraftFixture;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiViewport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.font.glyphs.BakedSheetGlyph;
import net.minecraft.network.chat.Style;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

final class BedrockBitmapGlyphTest {

    @Test
    void packsGuiLocalVerticesBeforeThePoseAndPreservesWorldTextAndLight() {
        final var cell = new BedrockBitmapFont.Cell(16, 64, 16, 16, 256, 256, .5F, 0, 0, .01F);
        final var source = new BakedSheetGlyph(GlyphInfo.simple(4), mock(GlyphRenderTypes.class), mock(GpuTextureView.class),
                cell.u0(), cell.u1(), cell.v0(), cell.v1(), cell.left(), cell.right(), cell.top(), cell.bottom());
        final var bitmap = new BedrockBitmapGlyph(source, cell, BedrockBitmapGlyph.Sampling.POINT);
        final var unicode = new BedrockBitmapGlyph(source, cell, BedrockBitmapGlyph.Sampling.UNICODE);
        final TextRenderable.Styled glyph;
        try (var viewport = mockStatic(NativeUiViewport.class)) {
            viewport.when(NativeUiViewport::current).thenReturn(new NativeUiViewport(1280, 720, 1, 1));
            glyph = unicode.createGlyph(109.01F, 0, -1, 0, Style.EMPTY, 0, 0);
            assertTrue(BedrockBitmapPipeline.isSmoothed(glyph.guiPipeline()));
            assertFalse(BedrockBitmapPipeline.isSmoothed(bitmap.createGlyph(0, 0, -1, 0, Style.EMPTY, 0, 0).guiPipeline()));
            viewport.when(NativeUiViewport::current).thenReturn(new NativeUiViewport(640, 360, 2, 2));
            assertFalse(BedrockBitmapPipeline.isSmoothed(unicode.createGlyph(0, 0, -1, 0, Style.EMPTY, 0, 0).guiPipeline()));
            // Smooth-font coverage pages keep linear sampling at every UI scale.
            assertTrue(BedrockBitmapPipeline.isSmoothed(new BedrockBitmapGlyph(source, cell, BedrockBitmapGlyph.Sampling.COVERAGE)
                    .createGlyph(0, 0, -1, 0, Style.EMPTY, 0, 0).guiPipeline()));
        }
        final var vertices = mock(VertexConsumer.class, RETURNS_SELF);
        final var pose = new Matrix4f().translate(20, 30, 0).scale(2);
        final var client = mock(Minecraft.class);
        final var window = mock(Window.class);
        when(client.getWindow()).thenReturn(window);
        when(window.getGuiScale()).thenReturn(2);
        try (var _ = MinecraftFixture.use(client)) {
            glyph.render(pose, vertices, 0x00A00050, true);
        }
        verify(vertices).addVertex(238F, 30F - 1F / 512, 0F);
        verify(vertices).addVertex(238F, 46F - 1F / 512, 0F);
        verify(vertices, times(2)).addVertex(eq(254F), anyFloat(), eq(0F));
        verify(vertices, times(4)).setUv1(16, 64);
        verify(vertices, times(4)).setUv3(16, 16);
        verify(vertices).setUv(cell.u0(), cell.v0());
        verify(vertices).setUv(cell.u1(), cell.v1());
        verify(vertices, times(4)).setUv2(80, 160);
        assertEquals(109.01F, glyph.activeLeft());
        assertEquals(113.01F, glyph.activeRight());
        assertTrue(BedrockBitmapPipeline.isSmoothed(glyph.guiPipeline()));

        final var world = mock(VertexConsumer.class, RETURNS_SELF);
        glyph.render(pose, world, 0x00A00050, false);
        verify(world, times(2)).addVertex(same(pose), eq(109.01F), anyFloat(), anyFloat());
        verify(world, never()).setUv1(anyInt(), anyInt());
        verify(world).setUv(cell.u0(), cell.v0());
        verify(world, times(4)).setLight(0x00A00050);
    }

    @Test
    void usesFixedItalicEdgesForTallBitmapCellsAndPreservesWorldVertices() {
        final var cell = BedrockBitmapFont.Cell.bitmap(1, 4, 8, 12, 128, 128, -3);
        final var sheet = new BakedSheetGlyph(GlyphInfo.simple(4), mock(GlyphRenderTypes.class), mock(GpuTextureView.class),
                cell.u0(), cell.u1(), cell.v0(), cell.v1(), cell.left(), cell.right(), cell.top(), cell.bottom());
        final var style = Style.EMPTY.withItalic(true);
        final var glyph = new BedrockBitmapGlyph(sheet, cell, BedrockBitmapGlyph.Sampling.POINT).createGlyph(0, 0, -1, 0, style, 0, 0);
        final var pose = new Matrix4f();
        final var client = mock(Minecraft.class);
        final var window = mock(Window.class);
        when(client.getWindow()).thenReturn(window);
        when(window.getGuiScale()).thenReturn(1);
        final var gui = mock(VertexConsumer.class, RETURNS_SELF);
        try (var _ = MinecraftFixture.use(client)) {
            glyph.render(pose, gui, 0, true);
        }
        final var guiX = ArgumentCaptor.forClass(Float.class);
        verify(gui, times(4)).addVertex(guiX.capture(), anyFloat(), anyFloat());
        // Original 1.26.60.5 bitmap writer and quad expansion for height 12 and offset -3.
        assertEquals(List.of(1F, -1F, 7F, 9F), guiX.getAllValues());
        assertTrue(glyph.left() <= -1);
        assertTrue(glyph.right() >= 9);
        assertTrue(glyph.activeLeft() <= -1);
        assertTrue(glyph.activeRight() >= 5);

        final var world = mock(VertexConsumer.class, RETURNS_SELF);
        glyph.render(pose, world, 0, false);
        final var worldX = ArgumentCaptor.forClass(Float.class);
        verify(world, times(4)).addVertex(same(pose), worldX.capture(), anyFloat(), anyFloat());
        assertEquals(List.of(1.75F, -1.25F, 6.75F, 9.75F), worldX.getAllValues());
        assertNotEquals(guiX.getAllValues(), worldX.getAllValues());
    }

}
