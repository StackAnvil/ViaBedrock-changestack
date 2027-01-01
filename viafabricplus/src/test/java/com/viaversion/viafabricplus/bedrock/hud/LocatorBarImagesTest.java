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
package com.viaversion.viafabricplus.bedrock.hud;

import com.viaversion.viafabricplus.bedrock.MinecraftFixture;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Optional;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class LocatorBarImagesTest {

    @Test
    void extensionlessMarkerUsesTheWinningJpegAndDropsItWhenThePackLeaves() throws Exception {
        final var game = mock(Minecraft.class);
        final var resources = mock(ResourceManager.class);
        final var resource = mock(Resource.class);
        final String path = "textures/ui/fixture_waypoint";
        final var jpeg = Identifier.parse(JsonUiProgram.textureId(path + ".jpeg"));
        final var bytes = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(new BufferedImage(7, 5, BufferedImage.TYPE_INT_RGB), "jpg", bytes));
        when(game.getResourceManager()).thenReturn(resources);
        when(game.getTextureManager()).thenReturn(mock(TextureManager.class));
        when(resources.getResource(jpeg)).thenReturn(Optional.of(resource));
        when(resource.source()).thenReturn(mock(PackResources.class));
        when(resource.open()).thenAnswer(_ -> new ByteArrayInputStream(bytes.toByteArray()));
        try (var _ = MinecraftFixture.use(game)) {
            final var images = new LocatorBarImages();
            final var marker = images.image(path);
            assertNotNull(marker);
            assertEquals(jpeg, marker.id());
            assertEquals(7, marker.width());
            assertEquals(5, marker.height());
            assertSame(marker, images.image(path));
            verify(resource).open();
            when(resources.getResource(jpeg)).thenReturn(Optional.empty());
            assertNull(images.image(path));
        }
    }

    @Test
    void markerPlacementRespectsTheChangeInPrecisionAcrossTheHud() {
        // Equal fractional offsets on the left and near the center of the 1280-wide capture.
        assertEquals(240.125F, LocatorBarImages.Image.markerEdge(240.15F));
        assertEquals(317.25F, LocatorBarImages.Image.markerEdge(317.15F));
        assertEquals(317F, LocatorBarImages.Image.markerEdge(317.10F));
        assertEquals(240.25F, LocatorBarImages.Image.markerEdge(240.20F));
    }

    @Test
    void bundledNativeImagesDrawTheBarWithoutAnAcceptedPack() throws Exception {
        // Native 1.26.60.5 ships locator_bg as a 12-by-5 nine-slice image and 7-by-4 height arrows.
        assertSize(LocatorBarImages.BACKGROUND, 12, 5);
        assertSize("textures/ui/locator_arrow_up", 7, 4);
        assertSize("textures/ui/locator_arrow_down", 7, 4);
    }

    @Test
    void missingDefaultDotKeepsMarkersHiddenEvenWithBothArrows() {
        final var images = spy(new LocatorBarImages());
        final var loaded = new LocatorBarImages.Image(Identifier.parse("test:locator"), 1, 1, new Object());
        doReturn(loaded).when(images).image(any());
        assertTrue(images.hasMarkerTextures());

        doReturn(null).when(images).image("textures/ui/locator_bar_dot_3");
        assertFalse(images.hasMarkerTextures());
    }

    @Test
    void missingWaypointUsesThePackFallbackWithoutReplacingAvailableMarkers() {
        final var images = spy(new LocatorBarImages());
        final var fallback = new LocatorBarImages.Image(Identifier.parse("test:missing"), 16, 16, new Object());
        final var custom = new LocatorBarImages.Image(Identifier.parse("test:custom"), 7, 7, new Object());
        doReturn(null).when(images).image(any());
        doReturn(fallback).when(images).image("textures/misc/missing_texture");
        doReturn(custom).when(images).image("textures/ui/custom");
        assertSame(fallback, images.marker("textures/ui/absent"));
        assertSame(custom, images.marker("textures/ui/custom"));
        assertFalse(images.hasBackground());
        assertFalse(images.hasMarkerTextures());
    }

    @Test
    void unresolvedWaypointTextureNamesDoNotGrowTheFailureCacheWithoutBound() throws Exception {
        final var game = mock(Minecraft.class);
        final var resources = mock(ResourceManager.class);
        final var broken = mock(Resource.class);
        final var brokenId = Identifier.parse(JsonUiProgram.textureId("textures/ui/fixture_broken"));
        when(game.getResourceManager()).thenReturn(resources);
        when(resources.getResource(any())).thenReturn(Optional.empty());
        when(resources.getResource(brokenId)).thenReturn(Optional.of(broken));
        when(broken.source()).thenReturn(mock(PackResources.class));
        when(broken.open()).thenThrow(new IOException("Corrupt fixture texture"));
        final var addon = mock(ViaFabricPlusBedrock.class);
        when(addon.logger()).thenReturn(mock(Logger.class));
        try (var _ = MinecraftFixture.use(game);
             var entrypoint = mockStatic(ViaFabricPlusBedrock.class)) {
            entrypoint.when(ViaFabricPlusBedrock::impl).thenReturn(addon);
            final var images = new LocatorBarImages();
            assertNull(images.image("textures/ui/fixture_broken"));
            assertNull(images.image("textures/ui/fixture_broken"));
            verify(broken, times(1)).open();
            // A server can name any number of waypoint textures that neither a pack nor the add-on provides.
            for (int i = 0; i < 256; i++) {
                assertNull(images.image("textures/ui/fixture_missing_" + i));
            }
            assertNull(images.image("textures/ui/fixture_broken"));
            verify(broken, times(2)).open();
        }
    }

    private static void assertSize(final String texture, final int width, final int height) throws Exception {
        final byte[] bytes = LocatorBarImages.builtin(Identifier.parse(JsonUiProgram.textureId(texture)));
        assertNotNull(bytes, texture);
        final var image = ImageIO.read(new ByteArrayInputStream(bytes));
        assertEquals(width, image.getWidth(), texture);
        assertEquals(height, image.getHeight(), texture);
    }

}
