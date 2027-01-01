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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.systems.RenderSystem;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import org.junit.jupiter.api.Test;

final class NativeUiJpegTextureTest {

    @Test
    void jpegPixelsMatchThePreviousPngTransportWithoutAnotherLossyEncoding() throws Exception {
        final byte[] jpeg = jpeg(0xBD3716);
        final var previous = ImageIO.read(new ByteArrayInputStream(new Content.LazyImage(jpeg, "jpg").getPngBytes()));
        final var decoded = NativeUiJpegTexture.decode(new ByteArrayInputStream(jpeg));
        try (var pixels = NativeUiJpegTexture.pixels(decoded)) {
            assertEquals(previous.getWidth(), pixels.getWidth());
            assertEquals(previous.getHeight(), pixels.getHeight());
            assertArrayEquals(previous.getRGB(0, 0, 3, 2, null, 0, 3), pixels.getPixels());
        }
    }

    @Test
    void resourceReloadReadsTheCurrentImageInsteadOfRetainingPreparedPixels() throws Exception {
        final var id = Identifier.parse("viabedrock:textures/server_ui/reload.jpg");
        final var resources = mock(ResourceManager.class);
        final var resource = mock(Resource.class);
        when(resources.getResourceOrThrow(id)).thenReturn(resource);
        when(resource.open()).thenAnswer(_ -> new ByteArrayInputStream(jpeg(0x16AB37)));
        final var prepared = NativeUiJpegTexture.decode(new ByteArrayInputStream(jpeg(0xBD3716)));
        try (var _ = mockStatic(RenderSystem.class, RETURNS_DEEP_STUBS)) {
            final var texture = new NativeUiJpegTexture(prepared);
            try (var initial = texture.prepareState(resources, id)) {
                assertArrayEquals(prepared.getRGB(0, 0, 3, 2, null, 0, 3), initial.image().getPixels());
            }
            verifyNoInteractions(resources);
            final var replacement = ImageIO.read(new ByteArrayInputStream(jpeg(0x16AB37)));
            try (var reloaded = texture.prepareState(resources, id)) {
                assertArrayEquals(replacement.getRGB(0, 0, 3, 2, null, 0, 3), reloaded.image().getPixels());
                assertFalse(reloaded.blur());
                assertFalse(reloaded.clamp());
            }
            verify(resource).open();
        }
    }

    @Test
    void oversizedHeadersAreRejectedBeforeAllocatingDecodedPixels() throws Exception {
        final var reader = mock(ImageReader.class);
        when(reader.getWidth(0)).thenReturn(4097);
        when(reader.getHeight(0)).thenReturn(4097);
        try (var images = mockStatic(ImageIO.class)) {
            images.when(() -> ImageIO.getImageReaders(any())).thenAnswer(_ -> List.of(reader).iterator());
            assertThrows(IOException.class, () -> NativeUiJpegTexture.decode(new ByteArrayInputStream(new byte[1])));
            verify(reader, never()).read(0);
            verify(reader).dispose();
        }
    }

    private static byte[] jpeg(final int color) throws IOException {
        final var image = new BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, color);
        image.setRGB(1, 1, 0xE59732);
        final var bytes = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "jpg", bytes));
        return bytes.toByteArray();
    }

}
