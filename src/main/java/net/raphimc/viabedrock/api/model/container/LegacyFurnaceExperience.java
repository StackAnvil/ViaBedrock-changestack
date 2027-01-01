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
package net.raphimc.viabedrock.api.model.container;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.IntTag;
import com.viaversion.nbt.tag.ShortTag;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;

import java.util.concurrent.ThreadLocalRandom;

/** Bedrock 1.26.70.3 calculates experience from the output, independently of the input recipe. */
final class LegacyFurnaceExperience {

    private LegacyFurnaceExperience() {
    }

    static int collectStored(final CompoundTag tag) {
        if (tag == null) {
            return 0;
        }
        // StoredXPInt takes precedence even if its type is invalid. Both forms use hundredths.
        final long hundredths;
        if (tag.contains("StoredXPInt")) {
            if (!(tag.get("StoredXPInt") instanceof IntTag value)) {
                return 0;
            }
            hundredths = Integer.toUnsignedLong(value.asInt());
            tag.putInt("StoredXPInt", 0);
        } else if (tag.get("StoredXP") instanceof ShortTag value) {
            hundredths = Short.toUnsignedInt(value.asShort());
            tag.putShort("StoredXP", (short) 0);
        } else {
            return 0;
        }
        return round(hundredths / 100F);
    }

    static int forTake(final ItemRewriter items, final BedrockItem output, final int count) {
        final String identifier = items.itemIdentifier(output);
        if (identifier == null || !identifier.startsWith("minecraft:")) {
            return 0;
        }
        final float rate = switch (identifier.substring("minecraft:".length())) {
            case "netherite_scrap" -> 2F;
            case "diamond", "emerald", "gold_ingot" -> 1F;
            case "iron_ingot", "copper_ingot", "redstone" -> 0.7F;
            case "baked_potato", "cooked_beef", "cooked_chicken", "cooked_cod", "cooked_mutton", "cooked_porkchop",
                    "cooked_rabbit", "cooked_salmon", "hardened_clay" -> 0.35F;
            case "brick" -> 0.3F;
            case "bone_meal", "cocoa_beans", "ink_sac", "lapis_lazuli", "quartz",
                    "black_dye", "blue_dye", "brown_dye", "cyan_dye", "gray_dye", "green_dye", "light_blue_dye",
                    "light_gray_dye", "lime_dye", "magenta_dye", "orange_dye", "pink_dye", "purple_dye", "red_dye",
                    "white_dye", "yellow_dye" -> 0.2F;
            case "charcoal", "sponge", "wet_sponge" -> 0.15F;
            case "coal", "copper_nugget", "dried_kelp", "gold_nugget", "iron_nugget", "netherbrick",
                    "popped_chorus_fruit", "resin_brick", "stone", "smooth_stone", "stone_bricks", "mossy_stone_bricks",
                    "cracked_stone_bricks", "chiseled_stone_bricks", "glass", "sandstone", "chiseled_sandstone",
                    "cut_sandstone", "smooth_sandstone", "red_sandstone", "chiseled_red_sandstone", "cut_red_sandstone",
                    "smooth_red_sandstone", "quartz_block", "chiseled_quartz_block", "quartz_pillar", "smooth_quartz",
                    "deepslate", "smooth_basalt", "cracked_deepslate_tiles", "cracked_deepslate_bricks", "leaf_litter" -> 0.1F;
            default -> 0F;
        };
        return round(rate * count);
    }

    private static int round(final float total) {
        final int whole = (int) total;
        return total == whole || ThreadLocalRandom.current().nextFloat() < whole + 1 - total ? whole : whole + 1;
    }

}
