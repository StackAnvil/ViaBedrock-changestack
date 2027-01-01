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
package com.viaversion.viafabricplus.bedrock.appearance;

import net.pistonmaster.cubeconverter.image.PackImage;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Optional;

/** Bounded particle atlas decoding for PNG, JPEG and TGA resources. */
final class BedrockParticleTexture {

    private BedrockParticleTexture() {
    }

    static Optional<BufferedImage> read(final BedrockParticleEffect effect, final BedrockResourceLibrary resources) throws IOException {
        return effect.renderable() ? Optional.of(read(resources.particleTexture(effect.texture))) : Optional.empty();
    }

    static BufferedImage read(final byte[] bytes) throws IOException {
        if (bytes == null || bytes.length > 8 * 1024 * 1024) {
            throw new IOException("The Bedrock particle texture is missing or too large");
        }
        try {
            // The caller supplies file contents. TGA has no required signature.
            final String format = PackImage.format("atlas.tga", bytes);
            final BufferedImage image = new PackImage(bytes, format, 4L * 1024 * 1024).texture();
            if (!"tga".equals(format) && (image.getWidth() > 1024 || image.getHeight() > 32768)) {
                throw new IOException("The Bedrock particle texture dimensions are invalid");
            }
            return image;
        } catch (IOException | IllegalArgumentException invalid) {
            throw new IOException("The Bedrock particle texture is invalid", invalid);
        }
    }

}
