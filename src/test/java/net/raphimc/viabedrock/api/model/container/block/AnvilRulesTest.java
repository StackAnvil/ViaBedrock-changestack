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
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Anvil previews from native 1.26.60.5 readings and BDS stack rename controls. */
class AnvilRulesTest {

    private static final int SHARPNESS = 9;
    private static final int SMITE = 10;
    private static final int UNBREAKING = 17;
    private static final int IMPALING = 29;
    private static final Map<Integer, String> IDS = Map.of(1, "minecraft:iron_sword", 2, "minecraft:iron_ingot",
            3, "minecraft:enchanted_book", 4, "minecraft:trident", 5, "minecraft:wooden_sword", 6, "minecraft:spruce_planks",
            7, "minecraft:stone");
    private static final AnvilRules.Items ITEMS = new AnvilRules.Items() {
        @Override
        public String id(final BedrockItem item) {
            return IDS.get(item.identifier());
        }

        @Override
        public List<String> tags(final BedrockItem item) {
            return item.identifier() == 6 ? List.of("minecraft:planks") : List.of();
        }
    };

    private static BedrockItem item(final int id, final int amount, final int damage, final int repairCost, final int... enchantments) {
        final CompoundTag tag = new CompoundTag();
        if (damage > 0) {
            tag.putInt("Damage", damage);
        }
        if (repairCost > 0) {
            tag.putInt("RepairCost", repairCost);
        }
        if (enchantments.length > 0) {
            final ListTag<CompoundTag> list = new ListTag<>(CompoundTag.class);
            for (int i = 0; i < enchantments.length; i += 2) {
                final CompoundTag enchantment = new CompoundTag();
                enchantment.putShort("id", (short) enchantments[i]);
                enchantment.putShort("lvl", (short) enchantments[i + 1]);
                list.add(enchantment);
            }
            tag.put("ench", list);
        }
        return new BedrockItem(id, (short) 0, (byte) amount, tag);
    }

    private static AnvilRules.Preview preview(final BedrockItem left, final BedrockItem right, final String name) {
        return AnvilRules.vanilla().preview(left, right, name, ITEMS);
    }

    private static int level(final BedrockItem item, final int enchantment) {
        for (final CompoundTag entry : item.tag().getListTag("ench", CompoundTag.class)) {
            if (entry.getShort("id") == enchantment) {
                return entry.getShort("lvl");
            }
        }
        return 0;
    }

    @Test
    void clearingStackNamePreservesOtherDisplayDataAndLeavesTheInputUntouched() {
        final var stack = item(7, 4, 0, 0);
        final var display = new CompoundTag();
        display.putString("Name", "old");
        display.putString("colorHint", "blue");
        stack.tag().put("display", display);
        assertTrue(preview(stack, BedrockItem.empty(), null).result().isEmpty());
        assertTrue(preview(stack, BedrockItem.empty(), "old").result().isEmpty());

        final var cleared = preview(stack, BedrockItem.empty(), "");
        assertEquals(1, cleared.cost());
        assertEquals(4, cleared.result().amount());
        final var result = cleared.result().tag().getCompoundTag("display");
        assertFalse(result.contains("Name"));
        assertEquals("blue", result.getString("colorHint"));
        assertEquals("old", display.getString("Name"));
    }

    @Test
    void repairMaterialRestoresQuarterPerUnitAndCostsOneLevelPerUnit() {
        final var iron = preview(item(1, 1, 100, 0), item(2, 4, 0, 0), "");
        assertEquals(2, iron.cost());
        assertEquals(2, iron.consumed());
        assertEquals(0, iron.result().tag().getInt("Damage"));
        // Any planks repair wooden tools; stone does not repair an iron sword.
        assertEquals(2, preview(item(5, 1, 20, 0), item(6, 4, 0, 0), "").cost());
        assertTrue(preview(item(1, 1, 100, 0), item(7, 4, 0, 0), "").result().isEmpty());
    }

    @Test
    void combiningTwoDamagedSwordsAddsTwelvePercentAndCostsTwo() {
        final var combined = preview(item(1, 1, 200, 0), item(1, 1, 200, 0), "");
        assertEquals(2, combined.cost());
        assertEquals(120, combined.result().tag().getInt("Damage"));
    }

    @Test
    void enchantmentsCostTheirMultiplierPerGainedLevel() {
        final var merged = preview(item(1, 1, 0, 0, SHARPNESS, 1), item(3, 1, 0, 0, SHARPNESS, 1), "");
        assertEquals(1, merged.cost());
        assertEquals(2, level(merged.result(), SHARPNESS));
        assertEquals(1, preview(item(1, 1, 0, 0, SHARPNESS, 2), item(3, 1, 0, 0, SHARPNESS, 3), "").cost());
        assertEquals(3, preview(item(1, 1, 0, 0), item(3, 1, 0, 0, UNBREAKING, 3), "").cost());
        assertTrue(preview(item(1, 1, 0, 0, SHARPNESS, 5), item(3, 1, 0, 0, SHARPNESS, 5), "").result().isEmpty());
        // Native charges impaling 2 on an item and 1 on a book.
        assertEquals(2, preview(item(4, 1, 0, 0), item(4, 1, 0, 0, IMPALING, 1), "").cost());
        assertEquals(1, preview(item(4, 1, 0, 0), item(3, 1, 0, 0, IMPALING, 1), "").cost());
    }

    @Test
    void conflictingEnchantmentsAreSkippedWithoutPenalty() {
        assertTrue(preview(item(1, 1, 0, 0, SMITE, 1), item(3, 1, 0, 0, SHARPNESS, 1), "").result().isEmpty());
        final var mixed = preview(item(1, 1, 0, 0, SMITE, 1), item(3, 1, 0, 0, SHARPNESS, 1, UNBREAKING, 2), "");
        assertEquals(2, mixed.cost());
        assertEquals(0, level(mixed.result(), SHARPNESS));
        assertEquals(2, level(mixed.result(), UNBREAKING));
    }

    @Test
    void renamingAgainCostsTheSameWithAndWithoutPriorRepairs() {
        final var plain = preview(item(7, 4, 0, 0), BedrockItem.empty(), "pages");
        final var repaired = preview(item(1, 1, 0, 1), BedrockItem.empty(), "north");
        assertEquals(1, preview(plain.result(), BedrockItem.empty(), "notes").cost());
        assertEquals(2, preview(repaired.result(), BedrockItem.empty(), "north2").cost());
    }

    @Test
    void priorWorkDoublesPlusOneAndRenamesAreClamped() {
        // Native repaired one sword three times for 1, 2 and 4 levels.
        var sword = item(1, 1, 240, 0);
        final int[] costs = new int[3];
        for (int step = 0; step < 3; step++) {
            final var repaired = preview(sword, item(2, 1, 0, 0), "");
            costs[step] = repaired.cost();
            sword = repaired.result();
            sword.tag().putInt("Damage", 240);
        }
        assertEquals(List.of(1, 2, 4), List.of(costs[0], costs[1], costs[2]));
        assertEquals(2, preview(item(1, 1, 0, 1), BedrockItem.empty(), "Blade").cost());
        assertEquals(39, preview(item(1, 1, 0, 63), BedrockItem.empty(), "Blade").cost());
        assertTrue(preview(item(1, 1, 0, 0), BedrockItem.empty(), "").result().isEmpty());
    }

}
