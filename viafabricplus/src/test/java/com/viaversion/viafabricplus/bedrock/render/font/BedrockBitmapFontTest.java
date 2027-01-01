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

import com.mojang.blaze3d.font.UnbakedGlyph;
import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntBinaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import com.viaversion.viafabricplus.bedrock.render.BedrockDynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

final class BedrockBitmapFontTest {

    @Test
    void retainsFractionalAdvanceAndAlignsNarrowGlyphsWithoutChangingTheirPixels() {
        assertEquals(new BedrockBitmapFont.Metrics(4, 0), glyph(0x41, 16, 8, 1, 7));
        assertEquals(new BedrockBitmapFont.Metrics(4.5F, 0), glyph(0x436, 16, 8, 1, 8));
        assertEquals(new BedrockBitmapFont.Metrics(4.5F, .5F), glyph(0x5DD, 16, 8, 0, 7));
        assertEquals(new BedrockBitmapFont.Metrics(4, -.5F), glyph(0x41, 16, 8, 2, 8));
        assertEquals(new BedrockBitmapFont.Metrics(4, -.25F), glyph(0x41, 32, 8, 2, 14));
        assertEquals(new BedrockBitmapFont.Metrics(4.5F, -.25F), glyph(0x436, 32, 8, 2, 16));
    }

    @Test
    void keepsNativeWideRangesAndHangulAdvanceIndependentOfPaintedWidth() {
        final int[][] ranges = {{0x1100, 0x11FF}, {0x3000, 0x30FF}, {0x3130, 0x318F}, {0x3200, 0x9FFF},
            {0xA960, 0xA97F}, {0xD7B0, 0xD7FF}, {0xF900, 0xFAFF}, {0xFF01, 0xFF5E}};
        for (final int[] range : ranges) {
            for (int codepoint = range[0]; codepoint <= range[1]; codepoint++) {
                assertEquals(new BedrockBitmapFont.Metrics(9, 0), glyph(codepoint, 16, 8, 2, 6));
            }
        }
        for (int codepoint = 0xAC00; codepoint < 0xD7B0; codepoint++) {
            assertEquals(new BedrockBitmapFont.Metrics(8, 0), glyph(codepoint, 16, 8, 1, 7));
        }
        for (final int codepoint : new int[] {0x10FF, 0x1200, 0x2FFF, 0x3100, 0x312F, 0x3190,
            0x31FF, 0xA000, 0xA95F, 0xA980, 0xD800, 0xF8FF, 0xFB00, 0xFF00, 0xFF5F}) {
            assertEquals(new BedrockBitmapFont.Metrics(3, -.5F), glyph(codepoint, 16, 8, 2, 6));
        }
    }

    @Test
    void retainsEmptyGlyphAndPrivateUseMetrics() {
        final IntBinaryOperator empty = (_, _) -> 0;
        assertEquals(new BedrockBitmapFont.Metrics(4, 0), BedrockBitmapFont.measure(0x4E00, 16, 16, 8, empty));
        assertEquals(new BedrockBitmapFont.Metrics(9, 0), BedrockBitmapFont.measure(0x3000, 16, 16, 8, empty));
        assertEquals(new BedrockBitmapFont.Metrics(15, -8), glyph(0xE000, 32, 32, 9, 23));
        assertEquals(new BedrockBitmapFont.Metrics(10, 1), glyph(0xE100, 16, 16, 0, 9));
    }

    @Test
    void admitsOnlyTheConvertedUnicodeResourceNamespace() {
        assertTrue(BedrockBitmapFont.ownsUnicode(Identifier.fromNamespaceAndPath("viabedrock", "font/glyph_00.png")));
        assertFalse(BedrockBitmapFont.ownsUnicode(Identifier.fromNamespaceAndPath("server", "font/glyph_00.png")));
        assertFalse(BedrockBitmapFont.ownsUnicode(Identifier.fromNamespaceAndPath("viabedrock", "font/bedrock_bitmap/default8_0.png")));
    }

    @Test
    void retainsNativeFloatOperationOrderAtGlyphCellEdges() {
        // Original 1.26.60.5 glyph writer at 0x141590f60, with bitmap height 12 and offset -3.
        final var bitmap = BedrockBitmapFont.Cell.bitmap(1, 4, 8, 12, 128, 128, -3);
        assertEquals(.0625F, bitmap.u0());
        assertEquals(.375F, bitmap.v0());
        assertEquals(.12499219179153442F, bitmap.u1());
        assertEquals(.4687421917915344F, bitmap.v1());
        final var unicode = new BedrockBitmapFont.Cell(16, 64, 16, 16, 256, 256, .5F, 0, 0, .01F);
        assertEquals(.0625F, unicode.u0());
        assertEquals(.25F, unicode.v0());
        assertEquals(.12496093660593033F, unicode.u1());
        assertEquals(.31246092915534973F, unicode.v1());
    }

    @Test
    void retainsPageCoordinatesAndFullCellBoundsAtDifferentResolutions() {
        for (final int resolution : new int[] {256, 512, 1024}) {
            final int size = resolution / 16;
            final var cell = new BedrockBitmapFont.Cell(size * 15, size * 7, size, size,
                    resolution, resolution, 8F / size, -.5F, -4, .01F);
            assertEquals(15F / 16, cell.u0());
            assertEquals(7F / 16, cell.v0());
            assertEquals(7.5F, cell.right());
            assertEquals(4, cell.bottom());
        }
    }

    @Test
    void releasesUnusedAtlasOnceAndClosesInvalidAtlasWithoutUploading() throws Exception {
        final var resources = mock(ResourceManager.class);
        final var pixels = mock(NativeImage.class);
        when(resources.open(any())).thenAnswer(_ -> new ByteArrayInputStream(new byte[0]));
        when(pixels.getWidth()).thenReturn(32);
        when(pixels.getHeight()).thenReturn(32);
        try (var decoder = mockStatic(NativeImage.class)) {
            decoder.when(() -> NativeImage.read(any(InputStream.class))).thenReturn(pixels);
            final var font = BedrockBitmapFont.loadUnicode(resources,
                    Identifier.fromNamespaceAndPath("viabedrock", "font/glyph_00.png"), new int[][] {{65, 66}, {0, 67}}, 8, 7);
            final var glyph = font.getGlyph(65);
            assertNotNull(glyph);
            assertEquals(3, font.getSupportedGlyphs().size());
            font.close();
            font.close();
            verify(pixels).close();
            assertThrows(IllegalStateException.class, () -> glyph.bake(null));

            assertThrows(IOException.class, () -> BedrockBitmapFont.loadUnicode(resources,
                    Identifier.fromNamespaceAndPath("viabedrock", "font/glyph_00.png"), new int[][] {{65, 66, 67}}, 8, 7));
            verify(pixels, times(2)).close();
        }
    }

    @Test
    void joinedAdjacentPagesSelectTheSameGlyphsAsTheOrderedProviderSearch() throws Exception {
        final var resources = mock(ResourceManager.class);
        final var pixels = mock(NativeImage.class);
        when(resources.open(any())).thenAnswer(_ -> new ByteArrayInputStream(new byte[0]));
        when(pixels.getWidth()).thenReturn(32);
        when(pixels.getHeight()).thenReturn(32);
        try (var decoder = mockStatic(NativeImage.class)) {
            decoder.when(() -> NativeImage.read(any(InputStream.class))).thenReturn(pixels);
            final Identifier file = Identifier.fromNamespaceAndPath("viabedrock", "font/glyph_00.png");
            final var first = BedrockBitmapFont.loadUnicode(resources, file, new int[][] {{65, 66}, {0, 0}}, 8, 7);
            final var second = BedrockBitmapFont.loadUnicode(resources, file, new int[][] {{66, 67}, {0, 0}}, 8, 7);
            final var filtered = BedrockBitmapFont.loadUnicode(resources, file, new int[][] {{68, 0}, {0, 0}}, 8, 7);
            final var vanilla = mock(GlyphProvider.class);
            final var uniform = new FontOption.Filter(Map.of(FontOption.UNIFORM, true));
            final List<GlyphProvider.Conditional> providers = List.of(
                    new GlyphProvider.Conditional(vanilla, FontOption.Filter.ALWAYS_PASS),
                    new GlyphProvider.Conditional(first, FontOption.Filter.ALWAYS_PASS),
                    new GlyphProvider.Conditional(second, new FontOption.Filter(Map.of())),
                    new GlyphProvider.Conditional(filtered, uniform),
                    new GlyphProvider.Conditional(vanilla, FontOption.Filter.ALWAYS_PASS));

            final var joined = BedrockBitmapFont.joinPages(providers);
            assertEquals(4, joined.size());
            assertSame(providers.get(0), joined.get(0));
            assertSame(providers.get(3), joined.get(2));
            assertSame(providers.get(4), joined.get(3));
            final GlyphProvider pages = joined.get(1).provider();
            assertSame(first.getGlyph(65), pages.getGlyph(65));
            assertSame(first.getGlyph(66), pages.getGlyph(66));
            assertSame(second.getGlyph(67), pages.getGlyph(67));
            assertNull(pages.getGlyph(68));
            assertEquals(Set.of(65, 66, 67), Set.copyOf(pages.getSupportedGlyphs()));

            final List<GlyphProvider.Conditional> single = List.of(providers.get(0), providers.get(1), providers.get(3));
            assertSame(single, BedrockBitmapFont.joinPages(single));
        }
    }

    @Test
    void sharesOneTextureAcrossGlyphsAndRetiresItWithTheProvider() throws Exception {
        final var resources = mock(ResourceManager.class);
        final var pixels = mock(NativeImage.class);
        final var game = mock(Minecraft.class);
        final var manager = mock(TextureManager.class);
        when(resources.open(any())).thenAnswer(_ -> new ByteArrayInputStream(new byte[0]));
        when(pixels.getWidth()).thenReturn(32);
        when(pixels.getHeight()).thenReturn(32);
        when(game.getTextureManager()).thenReturn(manager);
        try (var decoder = mockStatic(NativeImage.class);
             var singleton = mockStatic(Minecraft.class);
             var renderSystem = mockStatic(RenderSystem.class);
             var renderTypes = mockStatic(GlyphRenderTypes.class);
             var textures = mockConstruction(BedrockDynamicTexture.class)) {
            decoder.when(() -> NativeImage.read(any(InputStream.class))).thenReturn(pixels);
            singleton.when(Minecraft::getInstance).thenReturn(game);
            renderSystem.when(RenderSystem::isOnRenderThread).thenReturn(true);
            renderTypes.when(() -> GlyphRenderTypes.createForColorTexture(any())).thenReturn(mock(GlyphRenderTypes.class));
            final var font = BedrockBitmapFont.loadUnicode(resources,
                    Identifier.fromNamespaceAndPath("viabedrock", "font/glyph_00.png"), new int[][] {{65, 66}, {0, 67}}, 8, 7);
            final var stitcher = mock(UnbakedGlyph.Stitcher.class);
            assertNotNull(font.getGlyph(65).bake(stitcher));
            assertNotNull(font.getGlyph(67).bake(stitcher));
            verifyNoInteractions(stitcher);
            assertEquals(1, textures.constructed().size());
            verify(manager).registerProvider(any(), same(textures.constructed().getFirst()));
            renderSystem.when(RenderSystem::isOnRenderThread).thenReturn(false);
            font.close();
            font.close();
            final var disposal = ArgumentCaptor.forClass(Runnable.class);
            verify(game).execute(disposal.capture());
            verify(manager, never()).release(any());
            disposal.getValue().run();
            verify(manager).release(any());
            verify(pixels, never()).close();
            assertThrows(IllegalStateException.class, () -> font.getGlyph(65).bake(stitcher));
        }
    }

    @Test
    void loadsBitmapPixelsFromTheDescriptorsPackAndRetainsSourceAdvances() throws Exception {
        final var file = Identifier.fromNamespaceAndPath("viabedrock", "font/bedrock_bitmap/default8_0.png");
        final var nativeFile = Identifier.fromNamespaceAndPath("viabedrock", "textures/font/bedrock_bitmap/default8_0_native.png");
        final var resources = mock(ResourceManager.class);
        final var resource = mock(Resource.class);
        final var pack = mock(PackResources.class);
        final var source = mock(GlyphProvider.class);
        final var original = mock(UnbakedGlyph.class);
        final var pixels = mock(NativeImage.class);
        when(resources.getResourceOrThrow(file.withPrefix("textures/"))).thenReturn(resource);
        when(resource.source()).thenReturn(pack);
        when(pack.getResource(PackType.CLIENT_RESOURCES, file.withPrefix("textures/").withSuffix(".mcmeta")))
                .thenAnswer(_ -> (IoSupplier<InputStream>) () -> new ByteArrayInputStream(
                        ("{\"viabedrock:font_atlas\":{\"texture\":\"viabedrock:font/bedrock_bitmap/default8_0_native.png\",\"height\":12,\"y_offset\":-8}}")
                                .getBytes(StandardCharsets.UTF_8)));
        when(pack.getResource(PackType.CLIENT_RESOURCES, nativeFile))
                .thenAnswer(_ -> (IoSupplier<InputStream>) () -> new ByteArrayInputStream(new byte[0]));
        when(pixels.getWidth()).thenReturn(128);
        when(pixels.getHeight()).thenReturn(128);
        when(source.getGlyph(65)).thenReturn(original);
        when(original.info()).thenReturn(GlyphInfo.simple(5.5F));
        final int[][] grid = new int[10][16];
        grid[3][1] = 65;
        try (var decoder = mockStatic(NativeImage.class)) {
            decoder.when(() -> NativeImage.read(any(InputStream.class))).thenReturn(pixels);
            final var font = BedrockBitmapFont.loadBitmap(source, resources, file, grid);
            assertEquals(5.5F, font.getGlyph(65).info().getAdvance());
            verify(source).close();
            verify(pack).getResource(PackType.CLIENT_RESOURCES, nativeFile);
            verify(resources, never()).open(any());
            font.close();
            font.close();
            verify(pixels).close();
            when(pack.getResource(PackType.CLIENT_RESOURCES, nativeFile)).thenReturn(null);
            assertThrows(IOException.class, () -> BedrockBitmapFont.loadBitmap(source, resources, file, grid));
            verify(source, times(2)).close();
            verify(resources, never()).getResourceOrThrow(nativeFile);
        }
        final var cell = BedrockBitmapFont.Cell.bitmap(1, 3, 8, 12, 128, 128, -8);
        assertEquals(8F / 128, cell.u0());
        assertEquals(.12499219179153442F, cell.u1());
        assertEquals(36F / 128, cell.v0());
        assertEquals((48 - .001F) / 128, cell.v1());
        assertEquals(4, cell.bottom());
        final var higherResolution = BedrockBitmapFont.Cell.bitmap(1, 3, 16, 24, 256, 256, -8);
        assertEquals(cell.u0(), higherResolution.u0());
        assertEquals(cell.u1(), higherResolution.u1());
        assertEquals(cell.v0(), higherResolution.v0());
        assertEquals(cell.v1(), higherResolution.v1());
        assertEquals(cell.bottom(), higherResolution.bottom());
    }

    @Test
    void drawsSmoothPagesWithTheNativeAdvanceTableFromTheSamePack() throws Exception {
        final var file = Identifier.fromNamespaceAndPath("viabedrock", "server_ui/0123456789abcdef0123456789abcdef/00.png");
        assertTrue(BedrockBitmapFont.ownsSmooth(file));
        assertFalse(BedrockBitmapFont.ownsSmooth(Identifier.fromNamespaceAndPath("viabedrock", "server_ui/0123/00.png")));
        final var table = Identifier.fromNamespaceAndPath("viabedrock", "textures/server_ui/0123456789abcdef0123456789abcdef/00.fontdata");
        final var resources = mock(ResourceManager.class);
        final var resource = mock(Resource.class);
        final var pack = mock(PackResources.class);
        final var pixels = mock(NativeImage.class);
        // Native smooth_00.fontdata gives H 0.5440528 and i 0.18942732; 1.26.60.5 titles step H by 46.43 px at 8 px per unit.
        final var advances = ByteBuffer.allocate(4 + 1024).order(ByteOrder.LITTLE_ENDIAN);
        advances.putFloat(4 + 'H' * 4, .5440528F).putFloat(4 + 'i' * 4, .18942732F);
        when(resources.getResourceOrThrow(file.withPrefix("textures/"))).thenReturn(resource);
        when(resource.source()).thenReturn(pack);
        when(resource.open()).thenReturn(new ByteArrayInputStream(new byte[0]));
        when(pack.getResource(PackType.CLIENT_RESOURCES, table))
                .thenAnswer(_ -> (IoSupplier<InputStream>) () -> new ByteArrayInputStream(advances.array()));
        when(pixels.getWidth()).thenReturn(512);
        when(pixels.getHeight()).thenReturn(512);
        final int[][] grid = new int[16][16];
        grid[4][8] = 'H';
        grid[6][9] = 'i';
        try (var decoder = mockStatic(NativeImage.class)) {
            decoder.when(() -> NativeImage.read(any(InputStream.class))).thenReturn(pixels);
            final var font = BedrockBitmapFont.loadSmooth(resources, file, grid);
            assertEquals(46.43F / 8, font.getGlyph('H').info().getAdvance(), .02F);
            assertEquals(16.29F / 8, font.getGlyph('i').info().getAdvance(), .02F);
            assertNull(font.getGlyph('A'));
            font.close();
            when(pack.getResource(PackType.CLIENT_RESOURCES, table)).thenReturn(null);
            assertThrows(IOException.class, () -> BedrockBitmapFont.loadSmooth(resources, file, grid));
        }
    }

    @Test
    void keepsJavaBitmapProviderWhenItsWinningPackHasNoNativeDescriptor() throws Exception {
        final var file = Identifier.fromNamespaceAndPath("viabedrock", "font/bedrock_bitmap/default8_0.png");
        final var resources = mock(ResourceManager.class);
        final var resource = mock(Resource.class);
        final var pack = mock(PackResources.class);
        final var source = mock(GlyphProvider.class);
        when(resources.getResourceOrThrow(file.withPrefix("textures/"))).thenReturn(resource);
        when(resource.source()).thenReturn(pack);
        assertSame(source, BedrockBitmapFont.loadBitmap(source, resources, file, new int[16][16]));
        verifyNoInteractions(source);
        verify(resources, never()).open(any());
    }

    private static BedrockBitmapFont.Metrics glyph(final int codepoint, final int cell, final int renderHeight,
                                                   final int left, final int right) {
        return BedrockBitmapFont.measure(codepoint, cell, cell, renderHeight,
                (x, y) -> x >= left && x < right && y == cell - 2 ? 1 : 0);
    }

}
