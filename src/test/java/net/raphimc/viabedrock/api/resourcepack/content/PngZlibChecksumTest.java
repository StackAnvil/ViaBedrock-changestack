/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack.content;

import org.junit.jupiter.api.Test;

import javax.imageio.IIOException;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import java.util.zip.CRC32;

import static org.junit.jupiter.api.Assertions.*;

class PngZlibChecksumTest {

    @Test
    void decodesPackPngWhoseImageDataHasAWrongZlibChecksum() throws Exception {
        final byte[] png = withIdat(texture(), data -> data[data.length - 1] ^= 0x5A);
        assertThrows(IIOException.class, () -> ImageIO.read(new ByteArrayInputStream(png)));

        final var content = new InMemoryContent();
        content.put("entity.png", png);
        final BufferedImage image = content.getImage("entity.png").getImage();

        assertEquals(0xFF12AB34, image.getRGB(0, 0));
        assertEquals(0x7F765432, image.getRGB(1, 0));
        assertEquals(0xFF000000, image.getRGB(0, 1));
        assertEquals(0x00FFFFFF, image.getRGB(1, 1));
    }

    @Test
    void stillRejectsPackPngWithCorruptCompressedPixels() throws Exception {
        // Block type 3 is reserved, so the pixels cannot be inflated.
        final byte[] png = withIdat(texture(), data -> data[2] |= 0x06);
        final var content = new InMemoryContent();
        content.put("entity.png", png);

        assertThrows(RuntimeException.class, () -> content.getImage("entity.png").getImage());
    }

    private static byte[] texture() throws Exception {
        final BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, 0xFF12AB34);
        image.setRGB(1, 0, 0x7F765432);
        image.setRGB(0, 1, 0xFF000000);
        image.setRGB(1, 1, 0x00FFFFFF);
        final ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }

    /** Edits the single IDAT payload in place and keeps its chunk CRC valid. */
    private static byte[] withIdat(final byte[] png, final Consumer<byte[]> edit) {
        final ByteBuffer buffer = ByteBuffer.wrap(png);
        buffer.position(8);
        while (buffer.remaining() >= 12) {
            final int start = buffer.position();
            final int length = buffer.getInt();
            final byte[] type = new byte[4];
            buffer.get(type);
            if (new String(type, StandardCharsets.US_ASCII).equals("IDAT")) {
                final byte[] data = new byte[length];
                buffer.get(data);
                edit.accept(data);
                final CRC32 crc = new CRC32();
                crc.update(type);
                crc.update(data);
                buffer.position(start + 8);
                buffer.put(data).putInt((int) crc.getValue());
                return png;
            }
            buffer.position(start + 12 + length);
        }
        throw new IllegalArgumentException("PNG has no IDAT chunk");
    }

}
