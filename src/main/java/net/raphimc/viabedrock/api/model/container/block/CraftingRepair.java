/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.api.model.container.block;

import com.viaversion.nbt.tag.CompoundTag;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.Enchant_Type;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.CraftingDataStorage;
import net.raphimc.viabedrock.protocol.storage.CraftingDataTracker.RecipeMatch;

import java.util.List;
import java.util.UUID;

/** The crafting grid creates a fresh item, unlike an anvil or grindstone. */
public final class CraftingRepair {

    private static final UUID REPAIR = new UUID(0, 1);

    private CraftingRepair() {
    }

    public static RecipeMatch match(final CraftingDataStorage data, final BedrockItem[] inputs, final ItemRewriter items) {
        if (!REPAIR.equals(data.recipe().getRecipeId())) {
            return null;
        }
        int first = -1;
        int second = -1;
        for (int i = 0; i < inputs.length; i++) {
            if (inputs[i].isEmpty()) {
                continue;
            }
            if (inputs[i].amount() != 1 || second >= 0) {
                return null;
            }
            if (first < 0) {
                first = i;
            } else {
                second = i;
            }
        }
        if (second < 0 || inputs[first].identifier() != inputs[second].identifier()) {
            return null;
        }
        final int maximum = AnvilRules.vanilla().maxDurability(items.itemIdentifier(inputs[first]));
        if (maximum <= 0) {
            return null;
        }

        final var left = inputs[first].tag();
        final var right = inputs[second].tag();
        final int damage = Math.max(0, AnvilRules.damage(left) + AnvilRules.damage(right) - maximum - maximum / 20);
        final var curses = AnvilRules.enchantments(left);
        AnvilRules.enchantments(right).forEach((id, level) -> curses.merge(id, level, Math::max));
        curses.keySet().removeIf(id -> id != Enchant_Type.CurseOfBinding.getValue()
                && id != Enchant_Type.CurseOfVanishing.getValue());
        final var tag = new CompoundTag();
        tag.putInt("Damage", damage);
        AnvilRules.writeEnchantments(tag, curses);
        final var result = new BedrockItem(inputs[first].identifier(), (short) 0, (byte) 1, tag);
        final int[] amounts = new int[inputs.length];
        amounts[first] = 1;
        amounts[second] = 1;
        return new RecipeMatch(data, amounts, List.of(result));
    }

}
