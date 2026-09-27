/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack.content;

import java.awt.image.BufferedImage;

/** Decodes the true-color TGA textures used by Bedrock resource packs. */
final class TgaImage {

    private static final int HEADER_SIZE = 18;
    private static final int MAX_PIXELS = 4096 * 4096;

    private TgaImage() {
    }

    static BufferedImage read(final byte[] data) {
        if (data.length < HEADER_SIZE) {
            throw new IllegalArgumentException("Truncated TGA header");
        }
        final int imageType = unsigned(data[2]);
        final boolean runLengthEncoded = imageType == 10;
        if ((imageType != 2 && !runLengthEncoded) || unsigned(data[1]) != 0) {
            throw new IllegalArgumentException("Unsupported TGA image type or color map");
        }
        final int width = word(data, 12);
        final int height = word(data, 14);
        final int bitsPerPixel = unsigned(data[16]);
        if (width == 0 || height == 0 || (long) width * height > MAX_PIXELS
            || (bitsPerPixel != 24 && bitsPerPixel != 32)) {
            throw new IllegalArgumentException("Unsupported TGA dimensions or pixel depth");
        }
        final int descriptor = unsigned(data[17]);
        if ((descriptor & 0xC0) != 0) {
            throw new IllegalArgumentException("Unsupported TGA interleaving");
        }
        final boolean rightOrigin = (descriptor & 0x10) != 0;
        final boolean topOrigin = (descriptor & 0x20) != 0;
        final int pixelSize = bitsPerPixel / 8;
        final int pixelCount = width * height;
        final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        final Cursor cursor = new Cursor(data, HEADER_SIZE + unsigned(data[0]));
        int index = 0;
        while (index < pixelCount) {
            final int packet = runLengthEncoded ? cursor.read() : 0;
            final int count = runLengthEncoded ? (packet & 0x7F) + 1 : 1;
            if (count > pixelCount - index) {
                throw new IllegalArgumentException("TGA packet exceeds image bounds");
            }
            final boolean repeated = runLengthEncoded && (packet & 0x80) != 0;
            final int repeatedColor = repeated ? pixel(cursor, pixelSize) : 0;
            for (int i = 0; i < count; i++, index++) {
                final int color = repeated ? repeatedColor : pixel(cursor, pixelSize);
                final int x = rightOrigin ? width - 1 - index % width : index % width;
                final int y = topOrigin ? index / width : height - 1 - index / width;
                image.setRGB(x, y, color);
            }
        }
        return image;
    }

    private static int pixel(final Cursor cursor, final int size) {
        final int blue = cursor.read();
        final int green = cursor.read();
        final int red = cursor.read();
        final int alpha = size == 4 ? cursor.read() : 255;
        return alpha << 24 | red << 16 | green << 8 | blue;
    }

    private static int word(final byte[] data, final int index) {
        return unsigned(data[index]) | unsigned(data[index + 1]) << 8;
    }

    private static int unsigned(final byte value) {
        return Byte.toUnsignedInt(value);
    }

    private static final class Cursor {
        private final byte[] data;
        private int offset;

        private Cursor(final byte[] data, final int offset) {
            this.data = data;
            this.offset = offset;
        }

        private int read() {
            if (this.offset >= this.data.length) {
                throw new IllegalArgumentException("Truncated TGA pixel data");
            }
            return unsigned(this.data[this.offset++]);
        }
    }

}
