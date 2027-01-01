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

import com.mojang.blaze3d.platform.NativeImage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.raphimc.viabedrock.api.resourcepack.ui.UiTextureLimits;

/** Non-PNG resources, such as JPEG, keep their encoding in the pack and decode only when displayed. */
final class NativeUiJpegTexture extends TextureProvider2d {

    private BufferedImage prepared;

    NativeUiJpegTexture(final BufferedImage prepared) {

        this.prepared = prepared;
    }

    @Override
    public TextureContents prepareState(final ResourceManager resources, final Identifier id) throws IOException {
        BufferedImage image = this.prepared;
        this.prepared = null;
        if (image == null) {
            try (var input = resources.getResourceOrThrow(id).open()) {
                image = decode(input);
            }
        }
        return new TextureContents(pixels(image), null);
    }

    static BufferedImage decode(final InputStream source) throws IOException {
        final byte[] bytes = source.readNBytes(UiTextureLimits.MAX_ENCODED_BYTES + 1);
        if (bytes.length > UiTextureLimits.MAX_ENCODED_BYTES) {
            throw new IOException("Native UI texture exceeds byte limits");
        }
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            final var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IOException("Unsupported native UI image");
            }
            final var reader = readers.next();
            try {
                reader.setInput(input, true, true);
                if (!UiTextureLimits.supportsDimensions(reader.getWidth(0), reader.getHeight(0))) {
                    throw new IOException("Native UI texture exceeds dimension limits");
                }
                final BufferedImage image = reader.read(0);
                if (image == null || !UiTextureLimits.supportsDimensions(image.getWidth(), image.getHeight())) {
                    throw new IOException("Invalid native UI image");
                }
                return image;
            } finally {
                reader.dispose();
            }
        }
    }

    static NativeImage pixels(final BufferedImage image) {
        final NativeImage pixels = new NativeImage(image.getWidth(), image.getHeight(), false);
        try {
            final int[] row = new int[image.getWidth()];
            for (int y = 0; y < image.getHeight(); y++) {
                image.getRGB(0, y, image.getWidth(), 1, row, 0, image.getWidth());
                for (int x = 0; x < image.getWidth(); x++) {
                    pixels.setPixel(x, y, row[x]);
                }
            }
            return pixels;
        } catch (final RuntimeException | Error failure) {
            pixels.close();
            throw failure;
        }
    }

}
