/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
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
