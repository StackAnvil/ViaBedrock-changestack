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
package net.raphimc.viabedrock.api.resourcepack.content;

import net.pistonmaster.cubeconverter.resource.TgaTexture;
import java.awt.image.BufferedImage;

/** Adapt portable ARGB pixels to the resource pack image type. */
final class TgaImage {

    private TgaImage() {
    }

    static BufferedImage read(final byte[] data) {
        final TgaTexture texture = TgaTexture.read(data, ImageDecodingLimit.maxPixels(Runtime.getRuntime().maxMemory()));
        final BufferedImage image = new BufferedImage(texture.width(), texture.height(), BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, texture.width(), texture.height(), texture.argb(), 0, texture.width());
        return image;
    }

}
