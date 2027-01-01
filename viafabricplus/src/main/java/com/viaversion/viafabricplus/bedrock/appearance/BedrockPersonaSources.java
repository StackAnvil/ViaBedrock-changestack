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

import net.pistonmaster.cubeconverter.resource.TgaTexture;
import java.awt.image.BufferedImage;
import java.io.IOException;

/** Decodes Persona masks and resolves the protocol's layer order. */
final class BedrockPersonaSources {

    private BedrockPersonaSources() {
    }

    static int order(final String type) throws IOException {
        if (!type.startsWith("persona_")) {
            throw new IOException("A texture has an unknown persona piece type");
        }
        final String name =
                "persona_hand".equals(type)
                        ? "hands"
                        : type.substring("persona_".length()).replace("_", "");
        for (final var value
                : net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.persona_PieceType
                        .values()) {
            if (value.name().replace("_", "").equalsIgnoreCase(name)) {
                return value.getValue();
            }
        }
        throw new IOException("A texture has an unknown persona piece type");
    }

    static BufferedImage tga(final byte[] bytes) throws IOException {
        if (bytes == null || bytes.length < 18 || bytes.length > 8 * 1024 * 1024) {
            throw new IOException("The persona tint mask is missing or too large");
        }
        final int type = Byte.toUnsignedInt(bytes[2]);
        final int depth = Byte.toUnsignedInt(bytes[16]);
        if (bytes[1] != 0 || (type != 2 && type != 10) || (depth != 24 && depth != 32)) {
            throw new IOException("Unsupported persona texture map");
        }
        try {
            final var texture = TgaTexture.read(bytes, 4L * 1024 * 1024);
            final var image = new BufferedImage(texture.width(), texture.height(), BufferedImage.TYPE_INT_ARGB);
            image.setRGB(0, 0, texture.width(), texture.height(), texture.argb(), 0, texture.width());
            return image;
        } catch (final IllegalArgumentException invalid) {
            throw new IOException("Invalid persona texture map", invalid);
        }
    }

}
