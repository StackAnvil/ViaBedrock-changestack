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
package net.raphimc.viabedrock.api.model.container.block;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import net.raphimc.viabedrock.protocol.data.enums.DyeColor;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.CraftingDataStorage;
import net.raphimc.viabedrock.protocol.storage.CraftingDataTracker.RecipeMatch;

import java.util.List;

final class BannerRecipes {

    private BannerRecipes() {
    }

    static RecipeMatch match(final CraftingDataStorage data, final BedrockItem[] inputs, final ItemRewriter items) {
        final int[] amounts = new int[inputs.length];
        BedrockItem banner = null;
        DyeColor color = null;
        String material = null;
        int mask = 0;
        for (int i = 0; i < inputs.length; i++) {
            mask <<= 1;
            final BedrockItem item = inputs[i];
            if (item.isEmpty()) {
                continue;
            }
            amounts[i] = 1;
            final String name = items.itemIdentifier(item);
            if ("minecraft:banner".equals(name)) {
                if (banner != null || item.tag() != null && item.tag().getInt("Type", 0) != 0) {
                    return null;
                }
                banner = item;
                continue;
            }
            final DyeColor dye = CraftingGridRecipes.dye(name, item.data());
            if (dye != null) {
                mask |= 1;
                if (color == null) {
                    color = dye;
                }
            } else if (material == null && name != null) {
                material = name;
            } else {
                return null;
            }
        }
        if (banner == null || color == null) {
            return null;
        }

        final String pattern;
        if (material == null && inputs.length == 9) {
            pattern = pattern(mask);
        } else if (material != null && Integer.bitCount(mask) == 1) {
            pattern = switch (material) {
                case "minecraft:brick" -> "bri";
                case "minecraft:creeper_head" -> "cre";
                case "minecraft:wither_skeleton_skull" -> "sku";
                case "minecraft:vine" -> "cbo";
                case "minecraft:oxeye_daisy" -> "flo";
                case "minecraft:enchanted_golden_apple" -> "moj";
                default -> null;
            };
        } else {
            return null;
        }
        final BedrockItem result = addLayer(banner, color, pattern);
        return result.isEmpty() ? null : new RecipeMatch(data, amounts, List.of(result));
    }

    // Three rows, top to bottom. A set bit requires dye. The banner occupies one of the clear bits.
    private static String pattern(final int mask) {
        return switch (mask) {
            case 0b111_101_111 -> "bo";
            case 0b000_010_000 -> "mc";
            case 0b101_010_101 -> "cr";
            case 0b110_100_000 -> "ld";
            case 0b011_001_000 -> "rud";
            case 0b000_100_110 -> "lud";
            case 0b000_001_011 -> "rd";
            case 0b101_010_010 -> "gra";
            case 0b010_010_101 -> "gru";
            case 0b111_111_000 -> "hh";
            case 0b000_111_111 -> "hhb";
            case 0b110_110_110 -> "vh";
            case 0b011_011_011 -> "vhr";
            case 0b010_101_010 -> "mr";
            case 0b101_101_000 -> "ss";
            case 0b000_000_100 -> "bl";
            case 0b000_000_001 -> "br";
            case 0b100_000_000 -> "tl";
            case 0b001_000_000 -> "tr";
            case 0b010_111_010 -> "sc";
            case 0b000_000_111 -> "bs";
            case 0b010_010_010 -> "cs";
            case 0b001_010_100 -> "dls";
            case 0b100_010_001 -> "drs";
            case 0b100_100_100 -> "ls";
            case 0b000_111_000 -> "ms";
            case 0b001_001_001 -> "rs";
            case 0b111_000_000 -> "ts";
            case 0b000_010_101 -> "bt";
            case 0b101_010_000 -> "tt";
            case 0b000_101_010 -> "bts";
            case 0b010_101_000 -> "tts";
            default -> null;
        };
    }

    static BedrockItem addLayer(final BedrockItem banner, final DyeColor color, final String pattern) {
        if (banner.isEmpty() || color == null || pattern == null) {
            return BedrockItem.empty();
        }
        final CompoundTag tag = banner.tag() == null ? new CompoundTag() : banner.tag().copy();
        final ListTag<CompoundTag> existing = tag.getListTag("Patterns", CompoundTag.class);
        if (tag.getInt("Type", 0) == 1 || tag.contains("Patterns") && existing == null
                || existing != null && existing.size() >= 6) {
            return BedrockItem.empty();
        }
        final ListTag<CompoundTag> patterns = existing == null ? new ListTag<>(CompoundTag.class) : existing;
        final CompoundTag layer = new CompoundTag();
        layer.putInt("Color", color.bedrockId());
        layer.putString("Pattern", pattern);
        patterns.add(layer);
        tag.put("Patterns", patterns);
        final BedrockItem result = banner.copy();
        result.setAmount(1);
        result.setNetId(null);
        result.setTag(tag);
        return result;
    }

}
