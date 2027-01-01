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

import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;

import com.viaversion.viafabricplus.bedrock.MinecraftFixture;
import net.minecraft.client.gui.GuiPipeline;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import org.joml.Matrix3x2fStack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

final class NativeUiImagesTest {

    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final String MISSING_TEXTURE = JsonUiProgram.textureId("textures/misc/missing_texture.png");

    @Test
    void drawsNineSliceInteriorsThatSampleOneTexturePointButSkipsEmptyDestinations() {
        // The native 1.26.60.5 Black texture is 2x2 with one-pixel borders and a 2x2 base.
        final JsonObject properties = new JsonObject();
        properties.addProperty("texture", texture(0));
        properties.addProperty("nineslice_size", 1);
        final var node = new NativeUiScene.Node("background", "image", properties, List.of(), Integer.MIN_VALUE);
        final var id = Identifier.parse(texture(0));
        final var graphics = mock(GuiGraphicsExtractor.class);
        when(graphics.pose()).thenReturn(new Matrix3x2fStack(4));
        final var animations = new NativeUiAnimations();
        try (var images = spy(new NativeUiImages());
             var viewport = mockStatic(NativeUiViewport.class)) {
            viewport.when(NativeUiViewport::current).thenReturn(new NativeUiViewport(640, 360, 2, 2));
            doReturn(new NativeUiImages.Image(id, 2, 2, null)).when(images).image(node);
            final var bounds = new NativeUiLayout.Rect(0, 0, 640, 360);
            final var box = new NativeUiLayout.Box(node, bounds, bounds, new NativeUiLayout.Size(2, 2), bounds, 0, List.of());
            images.draw(graphics, box, 0xFFFFFFFF, animations);
            verify(graphics).innerBlit(GuiPipeline.TEXTURED, id, 2, 1278, 2, 718,
                .5F, .5F, .5F, .5F, 0xFFFFFFFF);

            clearInvocations(graphics);
            final var empty = new NativeUiLayout.Rect(0, 0, 0, 360);
            images.draw(graphics, new NativeUiLayout.Box(node, empty, bounds, new NativeUiLayout.Size(2, 2), empty, 0, List.of()),
                0xFFFFFFFF, animations);
            verifyNoInteractions(graphics);
        }
    }

    @Test
    void startsHalfUnitImageEdgesOnTheirPhysicalPixel() {
        // A 1.26.60.5 "A" title background at UI scale 2 starts at 294.5 units, pixel 589 on native.
        final JsonObject properties = new JsonObject();
        properties.addProperty("texture", texture(0));
        final var node = new NativeUiScene.Node("title_background", "image", properties, List.of(), Integer.MIN_VALUE);
        final var id = Identifier.parse(texture(0));
        final var graphics = mock(GuiGraphicsExtractor.class);
        final var pose = new Matrix3x2fStack(4);
        when(graphics.pose()).thenReturn(pose);
        try (var images = spy(new NativeUiImages());
             var viewport = mockStatic(NativeUiViewport.class)) {
            viewport.when(NativeUiViewport::current).thenReturn(new NativeUiViewport(640, 360, 2, 2));
            doReturn(new NativeUiImages.Image(id, 2, 2, null)).when(images).image(node);
            final var bounds = new NativeUiLayout.Rect(294.5F, 113, 51, 51);
            images.draw(graphics, new NativeUiLayout.Box(node, bounds, bounds, new NativeUiLayout.Size(2, 2), bounds, 0, List.of()),
                0xFFFFFFFF, new NativeUiAnimations());
            verify(graphics).innerBlit(GuiPipeline.TEXTURED, id, 589, 691, 226, 328, 0, 1, 0, 1, 0xFFFFFFFF);
            assertEquals(1F, pose.m00());
        }
    }

    @Test
    void clippedBarExcludesThePixelCenteredOnItsRightEdge() {
        // The middle slice of a 1.26.70.3 bundle bar with ten ingots ends at pixel 40.5.
        final JsonObject properties = new JsonObject();
        properties.addProperty("texture", texture(0));
        properties.addProperty("clip_direction", "left");
        properties.addProperty("clip_pixelperfect", false);
        properties.addProperty("clip_ratio", 54F / 64);
        final var node = new NativeUiScene.Node("weight_bar_fill", "image", properties, List.of(), Integer.MIN_VALUE);
        final var id = Identifier.parse(texture(0));
        final var graphics = mock(GuiGraphicsExtractor.class);
        final var pose = new Matrix3x2fStack(4);
        when(graphics.pose()).thenReturn(pose);
        try (var images = spy(new NativeUiImages());
             var viewport = mockStatic(NativeUiViewport.class)) {
            viewport.when(NativeUiViewport::current).thenReturn(new NativeUiViewport(640, 360, 2, 2));
            doReturn(new NativeUiImages.Image(id, 2, 2, null)).when(images).image(node);
            final var bounds = new NativeUiLayout.Rect(9, 45, 72, 10);
            images.draw(graphics, new NativeUiLayout.Box(node, bounds, bounds, new NativeUiLayout.Size(2, 2), bounds, 0, List.of()),
                0xFFFFFFFF, new NativeUiAnimations());
            verify(graphics).innerBlit(GuiPipeline.TEXTURED, id, 18, 40, 90, 110, 0, 10F / 64, 0, 1, 0xFFFFFFFF);
            assertEquals(1F, pose.m00());
        }
    }

    @ParameterizedTest
    @CsvSource({"16,12", "963,5916"})
    void retainsFrameStripsAcrossMetadataEvictionAndSourceReload(final int width, final int height) throws Exception {
        final var game = mock(Minecraft.class);
        final var resources = mock(ResourceManager.class);
        final var resource = mock(Resource.class);
        final var originalSource = mock(PackResources.class);
        when(game.getResourceManager()).thenReturn(resources);
        when(resources.getResource(any())).thenReturn(Optional.of(resource));
        when(resource.source()).thenReturn(originalSource);
        when(resource.open()).thenAnswer(_ -> new ByteArrayInputStream(PNG_SIGNATURE));
        final var pixels = mock(NativeImage.class);
        when(pixels.getWidth()).thenReturn(width);
        when(pixels.getHeight()).thenReturn(height);
        try (var _ = MinecraftFixture.use(game);
             var decoder = mockStatic(NativeImage.class);
             var images = new NativeUiImages()) {
            decoder.when(() -> NativeImage.read(any(InputStream.class))).thenReturn(pixels);
            final var first = images.image(texture(0));
            for (int i = 1; i < 256; i++) {
                assertNotNull(images.image(texture(i)));
            }
            assertSame(first, images.image(texture(0)));
            assertNotNull(images.image(texture(256)));
            assertSame(first, images.image(texture(0)));
            verify(resource, times(257)).open();
            assertNotNull(images.image(texture(1)));
            verify(resource, times(258)).open();
            assertFalse(images.failed());

            final var replacementSource = mock(PackResources.class);
            when(resource.source()).thenReturn(replacementSource);
            new BedrockUiContext().apply(null, resources, mock(ProfilerFiller.class));
            final var replacement = images.image(texture(0));
            assertNotSame(first, replacement);
            assertSame(replacementSource, replacement.source());
            assertEquals(width, replacement.width());
            assertEquals(height, replacement.height());
            verify(resource, times(259)).open();
        }
    }

    @Test
    void hidesAuthoredMissingDecorationsAndRecoversRequiredImagesWhenTheirSourceChanges() throws Exception {
        final var game = mock(Minecraft.class);
        final var resources = mock(ResourceManager.class);
        when(game.getResourceManager()).thenReturn(resources);
        when(resources.getResource(any())).thenReturn(Optional.empty());
        try (var _ = MinecraftFixture.use(game);
             var decoder = mockStatic(NativeImage.class);
             var images = new NativeUiImages()) {
            final JsonObject properties = new JsonObject();
            properties.addProperty("texture", texture(0));
            properties.addProperty("allow_debug_missing_texture", false);
            final var decoration = new NativeUiScene.Node("decoration", "image", properties, List.of(), Integer.MIN_VALUE);
            assertNull(images.image(decoration));
            assertFalse(images.failed());
            properties.remove("allow_debug_missing_texture");
            assertNull(images.image(decoration));
            assertTrue(images.failed());
            assertEquals(texture(0), images.missing());
            verify(resources).getResource(Identifier.parse(MISSING_TEXTURE));
            assertThrows(IllegalArgumentException.class, () -> images.image(texture(0)));

            final var resource = mock(Resource.class);
            when(resources.getResource(any())).thenReturn(Optional.of(resource));
            when(resource.source()).thenReturn(mock(PackResources.class));
            when(resource.open()).thenThrow(new IOException());
            assertThrows(IllegalArgumentException.class, () -> images.image(texture(0)));
            assertThrows(IllegalArgumentException.class, () -> images.image(texture(0)));
            verify(resource).open();

            final var pixels = mock(NativeImage.class);
            when(pixels.getWidth()).thenReturn(16);
            when(pixels.getHeight()).thenReturn(12);
            when(resource.source()).thenReturn(mock(PackResources.class));
            doAnswer(_ -> new ByteArrayInputStream(PNG_SIGNATURE)).when(resource).open();
            decoder.when(() -> NativeImage.read(any(InputStream.class))).thenReturn(pixels);
            final var restored = images.image(texture(0));
            assertNotNull(restored);
            assertEquals(16, restored.width());
            assertEquals(12, restored.height());
        }
    }

    @Test
    void absentAuthoredImagesDrawTheNativeMissingTextureInsteadOfFailingTheScene() throws Exception {
        final var game = mock(Minecraft.class);
        final var resources = mock(ResourceManager.class);
        final var placeholder = mock(Resource.class);
        when(game.getResourceManager()).thenReturn(resources);
        when(resources.getResource(any())).thenReturn(Optional.empty());
        when(resources.getResource(Identifier.parse(MISSING_TEXTURE))).thenReturn(Optional.of(placeholder));
        when(placeholder.source()).thenReturn(mock(PackResources.class));
        when(placeholder.open()).thenAnswer(_ -> new ByteArrayInputStream(PNG_SIGNATURE));
        final var pixels = mock(NativeImage.class);
        when(pixels.getWidth()).thenReturn(16);
        when(pixels.getHeight()).thenReturn(16);
        try (var _ = MinecraftFixture.use(game);
             var decoder = mockStatic(NativeImage.class);
             var images = new NativeUiImages()) {
            decoder.when(() -> NativeImage.read(any(InputStream.class))).thenReturn(pixels);
            final JsonObject properties = new JsonObject();
            properties.addProperty("texture", texture(1));
            final var icon = new NativeUiScene.Node("icon", "image", properties, List.of(), Integer.MIN_VALUE);
            final var image = images.image(icon);
            assertNotNull(image);
            assertEquals(Identifier.parse(MISSING_TEXTURE), image.id());
            assertEquals(texture(1), images.missing());
            assertTrue(images.failed());
        }
    }

    @ParameterizedTest
    @CsvSource({"8192,8192", "16385,1"})
    void decodedImagesKeepThePixelBudgetAndDimensionBound(final int width, final int height) throws Exception {
        final var game = mock(Minecraft.class);
        final var resources = mock(ResourceManager.class);
        final var resource = mock(Resource.class);
        when(game.getResourceManager()).thenReturn(resources);
        when(resources.getResource(any())).thenReturn(Optional.of(resource));
        when(resource.source()).thenReturn(mock(PackResources.class));
        when(resource.open()).thenAnswer(_ -> new ByteArrayInputStream(PNG_SIGNATURE));
        final var pixels = mock(NativeImage.class);
        when(pixels.getWidth()).thenReturn(width);
        when(pixels.getHeight()).thenReturn(height);
        try (var _ = MinecraftFixture.use(game);
             var decoder = mockStatic(NativeImage.class);
             var images = new NativeUiImages()) {
            decoder.when(() -> NativeImage.read(any(InputStream.class))).thenReturn(pixels);
            assertThrows(IllegalArgumentException.class, () -> images.image(texture(0)));
            assertTrue(images.failed());
            verify(pixels).close();
        }
    }

    @ParameterizedTest
    @CsvSource({"png,false", "jpg,true"})
    void decodesJpegPixelsFromExplicitAndExtensionlessPackImages(final String extension, final boolean optional) throws Exception {
        final var image = new BufferedImage(5, 3, BufferedImage.TYPE_INT_RGB);
        final var encoded = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "jpg", encoded));
        final var game = mock(Minecraft.class);
        final var resources = mock(ResourceManager.class);
        final var resource = mock(Resource.class);
        when(game.getResourceManager()).thenReturn(resources);
        when(game.getTextureManager()).thenReturn(mock(TextureManager.class));
        final String path = "textures/ui/screenshot_frame";
        final var id = Identifier.parse(JsonUiProgram.textureId(path + "." + extension));
        when(resources.getResource(id)).thenReturn(Optional.of(resource));
        when(resource.source()).thenReturn(mock(PackResources.class));
        when(resource.open()).thenAnswer(_ -> new ByteArrayInputStream(encoded.toByteArray()));
        try (var _ = MinecraftFixture.use(game);
             var decoder = mockStatic(NativeImage.class);
             var images = new NativeUiImages()) {
            final var decoded = optional ? images.optionalImage(JsonUiProgram.textureId(path)) : images.image(id.toString());
            assertNotNull(decoded);
            assertEquals(id, decoded.id());
            assertEquals(5, decoded.width());
            assertEquals(3, decoded.height());
            assertFalse(images.failed());
            decoder.verify(() -> NativeImage.read(any(InputStream.class)), never());
        }
    }

    private static String texture(final int index) {
        return "viabedrock:textures/server_ui/icon_" + index + ".png";
    }

}
