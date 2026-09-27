/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack.content;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;

import static org.junit.jupiter.api.Assertions.*;

class TgaContentTest {

    @Test
    void decodesTopOriginTrueColorWithAlphaAndConvertsToPng() throws Exception {
        final InMemoryContent content = new InMemoryContent();
        content.put("textures/entity/example.tga", tga(2, 2, 32, 0x28, 2,
            0, 0, 255, 128, 0, 255, 0, 255,
            255, 0, 0, 64, 255, 255, 255, 0));

        final Content.LazyImage texture = content.getShortnameImage("textures/entity/example");
        assertNotNull(texture);
        final BufferedImage image = texture.getImage();
        assertEquals(0x80FF0000, image.getRGB(0, 0));
        assertEquals(0xFF00FF00, image.getRGB(1, 0));
        assertEquals(0x400000FF, image.getRGB(0, 1));
        assertEquals(0x00FFFFFF, image.getRGB(1, 1));
        assertEquals(0x80FF0000, ImageIO.read(new ByteArrayInputStream(texture.getPngBytes())).getRGB(0, 0));
    }

    @Test
    void decodesBottomOriginRunLengthPackets() {
        final InMemoryContent content = new InMemoryContent();
        content.put("textures/entity/example.tga", tga(2, 2, 24, 0, 10,
            0x81, 255, 0, 0,           // two blue pixels on the bottom row
            0x01, 0, 255, 0, 0, 0, 255)); // green and red on the top row

        final BufferedImage image = content.getShortnameImage("textures/entity/example").getImage();
        assertEquals(0xFF00FF00, image.getRGB(0, 0));
        assertEquals(0xFFFF0000, image.getRGB(1, 0));
        assertEquals(0xFF0000FF, image.getRGB(0, 1));
        assertEquals(0xFF0000FF, image.getRGB(1, 1));
    }

    @Test
    void rejectsTruncatedPixelData() {
        final InMemoryContent content = new InMemoryContent();
        content.put("textures/entity/example.tga", tga(2, 2, 32, 0x28, 2, 0, 0, 255, 255));

        final Content.LazyImage texture = content.getShortnameImage("textures/entity/example");
        assertNotNull(texture);
        assertThrows(IllegalArgumentException.class, texture::getImage);
    }

    private static byte[] tga(final int width, final int height, final int bitsPerPixel,
                              final int imageDescriptor, final int imageType, final int... pixels) {
        final byte[] bytes = new byte[18 + pixels.length];
        bytes[2] = (byte) imageType;
        bytes[12] = (byte) width;
        bytes[13] = (byte) (width >>> 8);
        bytes[14] = (byte) height;
        bytes[15] = (byte) (height >>> 8);
        bytes[16] = (byte) bitsPerPixel;
        bytes[17] = (byte) imageDescriptor;
        for (int i = 0; i < pixels.length; i++) {
            bytes[18 + i] = (byte) pixels[i];
        }
        return bytes;
    }

}
