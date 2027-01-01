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

final class StockHudSprites {

    private static final String HUD = "assets/minecraft/textures/gui/sprites/hud/";

    private StockHudSprites() {
    }

    static void write(final JsonUiProgram program, final Content output) {
        hotbar(program, output);
        status(program, output);
        experience(program, output, "experiencebarempty", "experience_bar_background", 6);
        experience(program, output, "experiencebarfull", "experience_bar_progress", 1);
        sprite(program, output, "selected_hotbar_slot", "hotbar_selection");
        sprite(program, output, "locator_bg", "locator_bar_background");
        sprite(program, output, "locator_arrow_up", "locator_bar_arrow_up");
        sprite(program, output, "locator_arrow_down", "locator_bar_arrow_down");
        for (int i = 0; i < 4; i++) {
            sprite(program, output, "locator_bar_dot_" + i, "locator_bar_dot/default_" + i);
        }
    }

    static BufferedImage image(final JsonUiProgram program, final String name) {
        final byte[] bytes = program.texture("textures/ui/" + name);
        return bytes == null ? null : new Content.LazyImage(bytes, "png").getImage();
    }

    private static void sprite(final JsonUiProgram program, final Content output, final String name, final String sprite) {
        final BufferedImage image = image(program, name);
        if (image != null) {
            output.putPngImage(HUD + sprite + ".png", image);
            // Do not interpret static Bedrock artwork as Java's animated arrows or nine-slice background.
            if (sprite.startsWith("locator_bar_arrow_") || sprite.equals("locator_bar_background")) {
                output.putString(HUD + sprite + ".png.mcmeta", "{}");
            }
        }
    }

    private static void status(final JsonUiProgram program, final Content output) {
        sprite(program, output, "bubble", "air");
        sprite(program, output, "bubble_pop", "air_bursting");
        sprite(program, output, "bubble_empty", "air_empty");
        sprite(program, output, "heart_background", "heart/container");
        sprite(program, output, "heart_blink", "heart/container_blinking");
        sprite(program, output, "hunger_background", "food_empty");
        sprite(program, output, "hunger_effect_background", "food_empty_hunger");
        for (final String state : List.of("empty", "half", "full")) {
            sprite(program, output, "armor_" + state, "armor_" + state);
        }
        for (final String state : List.of("half", "full")) {
            sprite(program, output, "hunger_" + state, "food_" + state);
            sprite(program, output, "hunger_effect_" + state, "food_" + state + "_hunger");
        }
        hearts(program, output, "heart", "");
        hearts(program, output, "poison_heart", "poisoned_");
        hearts(program, output, "wither_heart", "withered_");
        hearts(program, output, "absorption_heart", "absorbing_");
        hearts(program, output, "freeze_heart", "frozen_");
        sprite(program, output, "horse_heart", "heart/vehicle_full");
        sprite(program, output, "horse_heart_half", "heart/vehicle_half");
    }

    private static void hearts(final JsonUiProgram program, final Content output, final String name, final String type) {
        heartSprites(program, output, name, type);
        heartSprites(program, output, "hardcore/" + name, type + "hardcore_");
    }

    private static void heartSprites(final JsonUiProgram program, final Content output, final String name, final String type) {
        sprite(program, output, name, "heart/" + type + "full");
        sprite(program, output, name + "_half", "heart/" + type + "half");
        sprite(program, output, name + "_flash", "heart/" + type + "full_blinking");
        sprite(program, output, name + "_flash_half", "heart/" + type + "half_blinking");
    }

    // Bedrock 1.26.70.3 experiencebar{empty,full}.json specifies different caps on the two 13x5 strips.
    private static void experience(final JsonUiProgram program, final Content output, final String name, final String sprite, final int cap) {
        final BufferedImage strip = image(program, name);
        if (strip == null || strip.getWidth() != 13 || strip.getHeight() != 5) {
            return;
        }
        final BufferedImage bar = new BufferedImage(182, 5, BufferedImage.TYPE_INT_ARGB);
        final var graphics = bar.createGraphics();
        try {
            graphics.drawImage(strip, 0, 0, cap, 5, 0, 0, cap, 5, null);
            graphics.drawImage(strip, cap, 0, 182 - cap, 5, cap, 0, 13 - cap, 5, null);
            graphics.drawImage(strip, 182 - cap, 0, 182, 5, 13 - cap, 0, 13, 5, null);
        } finally {
            graphics.dispose();
        }
        output.putPngImage(HUD + sprite + ".png", bar);
    }

    private static void hotbar(final JsonUiProgram program, final Content output) {
        final BufferedImage start = image(program, "hotbar_start_cap");
        final BufferedImage end = image(program, "hotbar_end_cap");
        if (start == null || end == null) {
            return;
        }
        final BufferedImage bar = new BufferedImage(182, 22, BufferedImage.TYPE_INT_ARGB);
        final var graphics = bar.createGraphics();
        try {
            for (int i = 0; i < 9; i++) {
                final BufferedImage slot = image(program, "hotbar_" + i);
                if (slot == null) {
                    return;
                }
                graphics.drawImage(slot, 1 + i * 20, 0, 20, 22, null);
            }
            graphics.setComposite(AlphaComposite.Src.derive(0.65F));
            graphics.drawImage(start, 0, 0, 1, 22, null);
            graphics.drawImage(end, 181, 0, 1, 22, null);
        } finally {
            graphics.dispose();
        }
        output.putPngImage(HUD + "hotbar.png", bar);
    }

}
