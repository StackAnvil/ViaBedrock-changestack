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
package net.raphimc.viabedrock.protocol.rewriter.resourcepack;

import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;

import java.awt.AlphaComposite;
import java.awt.image.BufferedImage;
import java.util.List;

final class StockInventorySprites {

    private static final String CONTAINER = "assets/minecraft/textures/gui/sprites/container/";

    private StockInventorySprites() {
    }

    static void write(final JsonUiProgram program, final Content output) {
        for (final String slot : List.of("helmet", "chestplate", "leggings", "boots", "shield")) {
            final BufferedImage image = StockHudSprites.image(program, "empty_armor_slot_" + slot);
            if (image != null) {
                output.putPngImage(CONTAINER + "slot/" + slot + ".png", image);
            }
        }

        final BufferedImage highlight = StockHudSprites.image(program, "highlight_slot");
        if (highlight == null) {
            return;
        }
        // Java slices a four-pixel frame around a 16x16 slot. Keep the Bedrock highlight behind the item.
        final BufferedImage back = new BufferedImage(24, 24, BufferedImage.TYPE_INT_ARGB);
        final var graphics = back.createGraphics();
        try {
            graphics.setComposite(AlphaComposite.Src.derive(0.8F));
            graphics.drawImage(highlight, 4, 4, 16, 16, null);
        } finally {
            graphics.dispose();
        }
        output.putPngImage(CONTAINER + "slot_highlight_back.png", back);
        output.putPngImage(CONTAINER + "slot_highlight_front.png", new BufferedImage(24, 24, BufferedImage.TYPE_INT_ARGB));
    }

}
