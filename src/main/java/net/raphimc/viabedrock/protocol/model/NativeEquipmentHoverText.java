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
package net.raphimc.viabedrock.protocol.model;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.ShortTag;
import net.raphimc.viabedrock.api.model.NativeItemHoverText;

import java.util.function.Function;

/** The common vanilla equipment hover sections, before the stack's authored lore. */
public final class NativeEquipmentHoverText {

    private NativeEquipmentHoverText() { }

    public static String selected(final String identifier, final String name, final boolean custom,
                                  final CompoundTag data, final Function<String, String> translate) {
        if (identifier == null || name == null || name.isEmpty()) {
            return null;
        }
        try {
            final String text = BuiltinItemDescriptions.selectedName(identifier, name, custom, data, translate);
            return text.length() <= 32768 ? text : null;
        } catch (final IllegalArgumentException malformed) {
            return null;
        }
    }

    public static String describe(final boolean empty, final String identifier, final CompoundTag data,
                                  final Function<String, String> translate) {
        return describe(empty, identifier, data, translate, null);
    }

    public static String describe(final boolean empty, final String identifier, final CompoundTag tag,
                                  final Function<String, String> translate, final String ordinaryName) {
        if (empty || identifier == null) {
            return NativeItemHoverText.custom(empty, tag);
        }
        final CompoundTag data = tag == null ? new CompoundTag() : tag;
        final ItemArmorData armor = ItemArmorData.vanilla(identifier);
        final Integer attack = attackDamage(identifier);
        final boolean bow = identifier.equals("minecraft:bow") || identifier.equals("minecraft:crossbow");
        if (armor.slot() < 0 && attack == null && !bow) {
            return NativeItemHoverText.describe(false, data, null, ordinaryName);
        }
        final String secondary;
        try {
            secondary = BuiltinItemDescriptions.enchantments(data, translate);
        } catch (final IllegalArgumentException malformed) {
            return null;
        }
        final StringBuilder sections = new StringBuilder();
        if (!secondary.isEmpty()) {
            if (!secondary.equals("§r\n")) {
                sections.append('\n');
            }
            sections.append(secondary, 0, secondary.length() - 1);
        }
        if (armor.protection() > 0) {
            sections.append("§r");
            attribute(sections, armor.protection(), "armor", translate);
            if (armor.toughness() > 0) {
                attribute(sections, (int) armor.toughness(), "armorToughness", translate);
            }
            if (identifier.startsWith("minecraft:netherite_")) {
                attribute(sections, 1, "knockbackResistance", translate);
            }
        }
        if (identifier.startsWith("minecraft:leather_") && data.contains("customColor")) {
            sections.append("\n\n").append(translate.apply("item.dyed"));
        }
        if (attack != null) {
            int sharpness = 0;
            if (data.get("ench") instanceof ListTag<?> entries) {
                for (final var entry : entries) {
                    if (entry instanceof CompoundTag fields && fields.get("id") instanceof ShortTag id
                            && (id.asShort() & 0xFF) == 9 && fields.get("lvl") instanceof ShortTag level) {
                        sharpness = level.asShort();
                        break;
                    }
                }
            }
            attribute(sections, attack + (int) (1.25F * sharpness), "attackDamage", translate);
        }
        return NativeItemHoverText.describe(false, data, new NativeItemHoverText.Description(
                data.get("ench") instanceof ListTag<?> ? "§b" : "§f", sections.toString()), ordinaryName);
    }

    private static void attribute(final StringBuilder text, final int amount, final String name,
                                  final Function<String, String> translate) {
        text.append("\n§9+").append(amount).append(' ').append(translate.apply("attribute.name.generic." + name)).append("§r");
    }

    private static Integer attackDamage(final String identifier) {
        if (!identifier.startsWith("minecraft:")) {
            return null;
        }
        final String name = identifier.substring(10);
        final int split = name.indexOf('_');
        if (split < 0) {
            return null;
        }
        final int tier = switch (name.substring(0, split)) {
            case "wooden", "golden" -> 0;
            case "stone" -> 1;
            case "iron" -> 2;
            case "diamond" -> 3;
            case "netherite" -> 4;
            default -> -1;
        };
        if (tier < 0) {
            return null;
        }
        return switch (name.substring(split + 1)) {
            case "sword" -> 4 + tier;
            case "axe" -> 3 + tier;
            case "pickaxe" -> 2 + tier;
            case "shovel" -> 1 + tier;
            default -> null;
        };
    }

}
