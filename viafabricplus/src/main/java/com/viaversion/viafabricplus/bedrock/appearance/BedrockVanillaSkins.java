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

import com.viaversion.viaversion.libs.gson.JsonObject;
import net.raphimc.viabedrock.api.resourcepack.content.ZipContent;
import net.raphimc.viabedrock.protocol.BedrockProtocol;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;

/** Native classic skin assets, independent of the local protocol's mapping lifecycle. */
public final class BedrockVanillaSkins {

    private BedrockVanillaSkins() {
    }

    public static BufferedImage image(final boolean slim) {
        return Assets.CONTENT.getImage(slim ? "alex.png" : "steve.png").getImage();
    }

    /** Returns a fresh definition so model normalization cannot alter later players. */
    public static JsonObject geometry() {
        return Assets.CONTENT.getSortedJson("geometry.json");
    }

    private static final class Assets {
        private static final ZipContent CONTENT = read();

        private static ZipContent read() {
            try (var input = BedrockProtocol.class.getResourceAsStream(
                    "/assets/viabedrock/skin_packs/vanilla.mcpack")) {
                if (input == null) {
                    throw new IOException("The bundled native skin pack is missing");
                }
                return new ZipContent(input.readAllBytes());
            } catch (final IOException failure) {
                throw new UncheckedIOException("Could not read the bundled native skin pack", failure);
            }
        }
    }

}
