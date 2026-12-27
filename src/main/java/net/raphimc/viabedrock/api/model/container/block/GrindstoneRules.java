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

import java.util.Map;

/** Bedrock 1.26.70.3 computes the grindstone preview on the client and checks the requested result on the server. */
final class GrindstoneRules {

    private GrindstoneRules() {
    }

    static boolean accepts(final BedrockItem item, final ItemRewriter items) {
        return !AnvilRules.enchantments(item.tag()).isEmpty()
                || AnvilRules.vanilla().maxDurability(items.itemIdentifier(item)) > 0;
    }

    static BedrockItem preview(final BedrockItem first, final BedrockItem second, final ItemRewriter items) {
        final BedrockItem input = first.isEmpty() ? second : first;
        final boolean pair = !first.isEmpty() && !second.isEmpty();
        if (input.isEmpty() || input.amount() != 1 || pair && (second.amount() != 1 || first.identifier() != second.identifier())) {
            return BedrockItem.empty();
        }

        final Map<Integer, Integer> enchantments = AnvilRules.enchantments(input.tag());
        if (pair) {
            AnvilRules.enchantments(second.tag()).forEach((id, level) -> enchantments.merge(id, level, Math::max));
        }
        final boolean removed = enchantments.keySet().removeIf(id -> id != Enchant_Type.CurseOfBinding.getValue()
                && id != Enchant_Type.CurseOfVanishing.getValue());
        if (!pair && !removed) {
            return BedrockItem.empty();
        }

        final String identifier = items.itemIdentifier(input);
        if (!pair && enchantments.isEmpty() && "minecraft:enchanted_book".equals(identifier)) {
            // A plain book starts fresh. A book with a retained curse keeps its name and other tags.
            final Integer book = items.getItems().get("minecraft:book");
            return book != null ? new BedrockItem(book) : BedrockItem.empty();
        }

        final BedrockItem result = input.copy();
        result.setNetId(null);
        final CompoundTag tag = result.tag() != null ? result.tag() : new CompoundTag();
        if (pair) {
            final int maximum = AnvilRules.vanilla().maxDurability(identifier);
            if (maximum <= 0) {
                return BedrockItem.empty();
            }
            final int damage = AnvilRules.damage(tag) + AnvilRules.damage(second.tag());
            tag.putInt("Damage", Math.max(0, damage - maximum - maximum / 20));
        }
        tag.remove("ench");
        AnvilRules.writeEnchantments(tag, enchantments);
        tag.putInt("RepairCost", (1 << enchantments.size()) - 1);
        result.setTag(tag);
        return result;
    }

}
