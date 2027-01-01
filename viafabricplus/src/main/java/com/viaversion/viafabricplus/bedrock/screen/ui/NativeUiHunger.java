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

import net.pistonmaster.stackanvil.jsonui.NativeUiColor;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;

import com.viaversion.viafabricplus.bedrock.hud.BedrockHudVisibility;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffects;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.HudElement;

/** One update counter per authored control, independent of other rows in the same scene. */
final class NativeUiHunger {

    private static final Sprites NORMAL = new Sprites("");
    private static final Sprites HUNGER = new Sprites("_hunger");
    private int updates;

    void draw(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final float alpha) {
        this.updates++;
        final var client = Minecraft.getInstance();
        // The authored control can bind its visibility to survival mode or remain visible in Creative.
        if (client.player == null) {
            return;
        }
        final var food = client.player.getFoodData();
        final Row row = Row.layout(food.getFoodLevel(), food.getSaturationLevel(), this.updates);
        final Sprites sprites = client.player.hasEffect(MobEffects.HUNGER) ? HUNGER : NORMAL;
        if (BedrockHudVisibility.hidden(HudElement.Hunger)) {
            return;
        }
        final int color = NativeUiColor.WHITE.argb(alpha);
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(box.bounds().x() + 0.5F, box.bounds().y());
            for (int i = 0; i < 10; i++) {
                final int x = -8 * (i + 1);
                final int y = row.shake() ? ThreadLocalRandom.current().nextInt(2) - 1 : 0;
                graphics.blitSprite(GuiPipeline.TEXTURED, sprites.empty(), x, y, 9, 9, color);
                if (i < row.full() || i == row.full() && row.half()) {
                    graphics.blitSprite(GuiPipeline.TEXTURED, i < row.full() ? sprites.full() : sprites.half(), x, y, 9, 9, color);
                }
            }
        } finally {
            graphics.pose().popMatrix();
        }
    }

    record Row(int full, boolean half, boolean shake) {
        static Row layout(final int food, final float saturation, final int update) {
            final int points = Math.clamp(food, 0, 20);
            return new Row(points / 2, (points & 1) != 0, saturation <= 0 && update % (3L * Math.max(food, 0) + 1) == 0);
        }
    }

    private record Sprites(Identifier empty, Identifier full, Identifier half) {
        private Sprites(final String suffix) {
            this(Identifier.withDefaultNamespace("hud/food_empty" + suffix),
                Identifier.withDefaultNamespace("hud/food_full" + suffix),
                Identifier.withDefaultNamespace("hud/food_half" + suffix));
        }
    }

}
