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
package com.viaversion.viafabricplus.bedrock.render;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;

/** Keeps unsupported dedicated item renderers in one coherent hand and camera path. */
final class BedrockFirstPersonItemRendering {

    private BedrockFirstPersonItemRendering() {
    }

    static boolean usesJavaRenderer(final ItemStack main, final ItemStack off) {
        return main.is(Items.FILLED_MAP) || off.is(Items.FILLED_MAP);
    }

    static int crossbowDuration(final ItemStack stack) {
        for (final var entry : stack.getEnchantments().entrySet()) {
            if (entry.getKey().is(Enchantments.QUICK_CHARGE)) {
                return Math.max(1, 25 - 5 * entry.getIntValue());
            }
        }
        return 25;
    }

    static int animationFrame(final ItemStack stack, final boolean using, final float useTicks, final ItemStack opposite) {
        if (stack.is(Items.BOW)) {
            // Bedrock's authored bow stages split its ten-tick visual charge in half.
            if (!using) {
                return 0;
            }
            if (useTicks >= 10F) {
                return 3;
            }
            return useTicks >= 5F ? 2 : 1;
        }
        if (!stack.is(Items.CROSSBOW)) {
            return 0;
        }
        final var projectiles = stack.get(DataComponents.CHARGED_PROJECTILES);
        if (projectiles != null && !projectiles.isEmpty()) {
            return projectiles.contains(Items.FIREWORK_ROCKET) ? 5 : 4;
        }
        if (!using) {
            return 0;
        }
        return crossbowFrame((int) useTicks, crossbowDuration(stack), opposite.is(Items.FIREWORK_ROCKET));
    }

    static int crossbowFrame(final int ticks, final int duration, final boolean rocket) {
        // Bedrock advances through five icon frames. The last one previews the opposite hand's ammunition.
        if (ticks <= 0 || ticks >= duration) {
            return 0;
        }
        final float progress = ticks / (float) duration;
        final float draw = (progress * progress + 2F * progress) / 3F;
        final int frame = (int) (draw * 0.99F * 5F);
        return frame == 4 && rocket ? 5 : frame;
    }

}
