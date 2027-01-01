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
import com.viaversion.nbt.tag.NumberTag;
import com.viaversion.nbt.tag.StringTag;

import java.util.HashMap;
import java.util.Map;

/** Native equipment values, indexed in Bedrock's head, chest, legs, feet order. */
public record ItemArmorData(int slot, int protection, float toughness, int maxDurability, boolean fireResistant) {

    public static final ItemArmorData NONE = new ItemArmorData(-1, 0, 0F, 0, false);
    private static final Map<String, ItemArmorData> VANILLA = createVanilla();

    public ItemArmorData {
        if (slot < -1 || slot > 3 || protection < 0 || maxDurability < 0 || !Float.isFinite(toughness) || toughness < 0F) {
            throw new IllegalArgumentException("Invalid item armor properties");
        }
    }

    public static ItemArmorData vanilla(final String identifier) {
        return identifier == null ? NONE : VANILLA.getOrDefault(identifier, NONE);
    }

    public static ItemArmorData fromNetworkComponents(final CompoundTag components) {
        if (!(components.get("minecraft:wearable") instanceof CompoundTag wearable)
                || !(wearable.get("slot") instanceof StringTag slot)) {
            return NONE;
        }
        final int index = switch (slot.getValue()) {
            case "slot.armor.head" -> 0;
            case "slot.armor.chest" -> 1;
            case "slot.armor.legs" -> 2;
            case "slot.armor.feet" -> 3;
            default -> -1;
        };
        if (index == -1) {
            return NONE;
        }
        final int protection = wearable.get("protection") instanceof NumberTag value ? Math.max(0, value.asInt()) : 0;
        return new ItemArmorData(index, protection, 0F, 0, false);
    }

    public static Totals total(final ItemArmorData[] equipment) {
        if (equipment.length != 4) {
            throw new IllegalArgumentException("Expected four player armor slots");
        }
        double protection = 0D;
        double toughness = 0D;
        for (int slot = 0; slot < equipment.length; slot++) {
            final ItemArmorData item = equipment[slot];
            if (item.slot == slot) {
                protection += item.protection;
                toughness += item.toughness;
            }
        }
        return new Totals(protection, toughness);
    }

    private static Map<String, ItemArmorData> createVanilla() {
        // Vanilla registry entries omit components. BDS 1.26.51.1 supplies the equippable totals. The 1.26.71.1
        // durability component reports these limits on protocol 2259, including one last use at the limit.
        final Map<String, ItemArmorData> items = new HashMap<>();
        addMaterial(items, "leather", new int[]{1, 3, 2, 1}, 0F, 5);
        addMaterial(items, "chainmail", new int[]{2, 5, 4, 1}, 0F, 15);
        addMaterial(items, "copper", new int[]{2, 4, 3, 1}, 0F, 11);
        addMaterial(items, "iron", new int[]{2, 6, 5, 2}, 0F, 15);
        addMaterial(items, "golden", new int[]{2, 5, 3, 1}, 0F, 7);
        addMaterial(items, "diamond", new int[]{3, 8, 6, 3}, 2F, 33);
        addMaterial(items, "netherite", new int[]{3, 8, 6, 3}, 3F, 37);
        items.put("minecraft:turtle_helmet", new ItemArmorData(0, 2, 0F, 275, false));
        return Map.copyOf(items);
    }

    private static void addMaterial(final Map<String, ItemArmorData> items, final String material,
                                    final int[] protection, final float toughness, final int durabilityFactor) {
        final int[] baseDurability = {11, 16, 15, 13};
        final String[] names = {"helmet", "chestplate", "leggings", "boots"};
        for (int slot = 0; slot < names.length; slot++) {
            items.put("minecraft:" + material + '_' + names[slot], new ItemArmorData(slot, protection[slot],
                    toughness, baseDurability[slot] * durabilityFactor, "netherite".equals(material)));
        }
    }

    public record Totals(double protection, double toughness) {
    }

}
