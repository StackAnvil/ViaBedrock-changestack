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

import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class StockHudSpritesTest {

    @Test
    void serverSlotOverridesOnlyItsOwnPixelsAndMissingSlotsLeaveTheJavaBarIntact() {
        final var base = new HashMap<String, byte[]>();
        final byte[] white = pixel(0xFFFFFFFF);
        base.put("textures/ui/hotbar_start_cap.png", white);
        base.put("textures/ui/hotbar_end_cap.png", white);
        for (int i = 0; i < 9; i++) {
            base.put("textures/ui/hotbar_" + i + ".png", white);
        }
        final var server = Map.of("textures/ui/hotbar_4.png", pixel(0xFFFF0000), "textures/ui/locator_arrow_up.png", white);
        final var output = new InMemoryContent();
        StockHudSprites.write(new JsonUiProgram(base, List.of(server)), output);
        final String path = "assets/minecraft/textures/gui/sprites/hud/hotbar.png";
        final var bar = output.getImage(path).getImage();
        assertEquals(166, bar.getRGB(0, 0) >>> 24);
        assertEquals(0xFFFFFFFF, bar.getRGB(80, 8));
        assertEquals(0xFFFF0000, bar.getRGB(81, 8));
        assertEquals(0xFFFF0000, bar.getRGB(100, 8));
        assertEquals(0xFFFFFFFF, bar.getRGB(101, 8));

        base.remove("textures/ui/hotbar_8.png");
        final var incomplete = new InMemoryContent();
        StockHudSprites.write(new JsonUiProgram(base, List.of(server)), incomplete);
        assertFalse(incomplete.contains(path));
        assertNotNull(incomplete.getImage("assets/minecraft/textures/gui/sprites/hud/locator_bar_arrow_up.png"));
    }

    @Test
    void experienceBackgroundStretchesOnlyTheCenterColumnAndPreservesPackStatusIcons() {
        final var strip = new BufferedImage(13, 5, BufferedImage.TYPE_INT_ARGB);
        strip.setRGB(6, 2, 0xFF123456);
        final var content = new InMemoryContent();
        content.putPngImage("strip.png", strip);
        final var server = Map.of("textures/ui/experiencebarempty.png", content.get("strip.png"),
                "textures/ui/poison_heart_flash_half.png", pixel(0xFF345678),
                "textures/ui/hardcore/poison_heart_flash_half.png", pixel(0xFF812345),
                "textures/ui/hardcore/absorption_heart.png", pixel(0xFF987654));
        final var output = new InMemoryContent();
        StockHudSprites.write(new JsonUiProgram(Map.of(), List.of(server)), output);
        final String hud = "assets/minecraft/textures/gui/sprites/hud/";
        final var bar = output.getImage(hud + "experience_bar_background.png").getImage();
        assertEquals(0, bar.getRGB(5, 2));
        assertEquals(0xFF123456, bar.getRGB(6, 2));
        assertEquals(0xFF123456, bar.getRGB(175, 2));
        assertEquals(0, bar.getRGB(176, 2));
        assertEquals(0xFF345678, output.getImage(hud + "heart/poisoned_half_blinking.png").getImage().getRGB(0, 0));
        assertEquals(0xFF812345, output.getImage(hud + "heart/poisoned_hardcore_half_blinking.png").getImage().getRGB(0, 0));
        assertEquals(0xFF987654, output.getImage(hud + "heart/absorbing_hardcore_full.png").getImage().getRGB(0, 0));
        assertFalse(output.contains(hud + "heart/absorbing_full.png"));
        assertFalse(output.contains(hud + "heart/poisoned_full.png"));
    }

    @Test
    void inventoryHighlightStaysBehindTheStackAndInsideTheSlot() {
        final var server = Map.of("textures/ui/highlight_slot.png", pixel(0xFF00FF00), "textures/ui/empty_armor_slot_helmet.png", pixel(0xFF123456));
        final var output = new InMemoryContent();
        StockInventorySprites.write(new JsonUiProgram(Map.of(), List.of(server)), output);
        final String path = "assets/minecraft/textures/gui/sprites/container/";
        final var back = output.getImage(path + "slot_highlight_back.png").getImage();
        assertEquals(0, back.getRGB(3, 10));
        assertEquals(0xCC00FF00, back.getRGB(4, 10));
        assertEquals(0, back.getRGB(20, 10));
        assertEquals(0, output.getImage(path + "slot_highlight_front.png").getImage().getRGB(10, 10));
        assertEquals(0xFF123456, output.getImage(path + "slot/helmet.png").getImage().getRGB(0, 0));
    }

    private static byte[] pixel(final int color) {
        final var image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, color);
        final var content = new InMemoryContent();
        content.putPngImage("pixel.png", image);
        return content.get("pixel.png");
    }

}
