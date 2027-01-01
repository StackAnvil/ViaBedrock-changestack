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

import net.pistonmaster.stackanvil.inventory.InventoryPlacement;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.IntTag;
import com.viaversion.nbt.tag.Tag;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

public record TradeOffer(int recipeIndex, int networkId, int tier, Ingredient first, Ingredient second,
                         BedrockItem result, int uses, int maxUses, int experience) implements InventoryPlacement.Offer<BedrockItem> {

    public static List<TradeOffer> read(final CompoundTag data,
                                       final Function<CompoundTag, BedrockItem> decoder) {
        final var recipes = data.getListTag("Recipes", CompoundTag.class);
        if (recipes == null || recipes.size() > 1024) {
            throw new IllegalArgumentException("Invalid trade recipe list");
        }
        final List<TradeOffer> offers = new ArrayList<>(recipes.size());
        for (int index = 0; index < recipes.size(); index++) {
            final CompoundTag recipe = recipes.get(index);
            final int maxUses = recipe.get("maxUses") instanceof IntTag limit ? limit.asInt() : 7;
            // Keep the original event index even when Java omits a progress placeholder.
            if (recipe.getInt("tier") == 5 && maxUses == 0
                    && !recipe.contains("netId") && !recipe.contains("buyA")
                    && !recipe.contains("buyB") && !recipe.contains("sell")) {
                continue;
            }
            final Ingredient first = ingredient(recipe.getCompoundTag("buyA"), recipe.getInt("buyCountA"), decoder);
            final CompoundTag secondTag = recipe.getCompoundTag("buyB");
            final int secondCount = recipe.getInt("buyCountB");
            final Ingredient second = secondTag != null && secondTag.isEmpty() && secondCount == 0
                    ? null : ingredient(secondTag, secondCount, decoder);
            final CompoundTag resultTag = recipe.getCompoundTag("sell");
            if (first == null || resultTag == null) {
                throw new IllegalArgumentException("Trade has no cost or result");
            }
            final BedrockItem result = decoder.apply(resultTag);
            final int networkId = recipe.getInt("netId");
            if (result.isEmpty() || networkId == 0) {
                throw new IllegalArgumentException("Trade has an invalid result or recipe ID");
            }
            result.setData(resultTag.getShort("Damage"));
            offers.add(new TradeOffer(index, networkId, Math.max(0, recipe.getInt("tier")), first, second,
                    result, Math.max(0, recipe.getInt("uses")), Math.max(0, maxUses),
                    Math.max(0, recipe.getInt("traderExp"))));
        }
        return List.copyOf(offers);
    }

    private static Ingredient ingredient(final CompoundTag tag, final int baseCount,
                                         final Function<CompoundTag, BedrockItem> decoder) {
        if (tag == null) {
            return null;
        }
        final BedrockItem item = decoder.apply(tag);
        if (item.isEmpty()) {
            throw new IllegalArgumentException("Trade has an invalid ingredient");
        }
        final short damage = tag.getShort("Damage");
        final boolean wildcard = damage == Short.MAX_VALUE;
        item.setData(wildcard ? 0 : damage);
        return new Ingredient(item, wildcard, baseCount > 0 ? baseCount : item.amount());
    }

    public boolean available(final int traderTier) {
        return this.tier <= traderTier && this.uses < this.maxUses;
    }

    public boolean sameExchange(final TradeOffer other) {
        return other != null && this.networkId == other.networkId && this.first.equals(other.first)
                && Objects.equals(this.second, other.second) && this.result.equals(other.result);
    }

    public TradeOffer used(final int count) {
        return new TradeOffer(this.recipeIndex, this.networkId, this.tier, this.first, this.second, this.result,
                (int) Math.min(this.maxUses, (long) this.uses + count), this.maxUses, this.experience);
    }

    public int crafts(final BedrockItem firstItem, final BedrockItem secondItem, final int traderTier) {
        if (!this.available(traderTier) || !this.first.matches(firstItem)
                || (this.second == null ? !secondItem.isEmpty() : !this.second.matches(secondItem))) {
            return 0;
        }
        final int firstCrafts = firstItem.amount() / this.first.item.amount();
        final int secondCrafts = this.second == null ? Integer.MAX_VALUE : secondItem.amount() / this.second.item.amount();
        return Math.min(this.maxUses - this.uses, Math.min(firstCrafts, secondCrafts));
    }

    public record Ingredient(BedrockItem item, boolean wildcardDamage, int baseCount) implements InventoryPlacement.Ingredient<BedrockItem> {

        public boolean matches(final BedrockItem candidate) {
            return !candidate.isEmpty() && candidate.identifier() == this.item.identifier()
                    && (this.wildcardDamage || candidate.data() == this.item.data())
                    && (!this.item.hasBlockState() || candidate.hasBlockState() && candidate.blockRuntimeId() == this.item.blockRuntimeId())
                    && includes(candidate.tag(), this.item.tag());
        }

        private static boolean includes(final CompoundTag actual, final CompoundTag required) {
            if (required == null || required.isEmpty()) {
                return true;
            }
            if (actual == null) {
                return false;
            }
            for (final var entry : required.entrySet()) {
                final Tag value = actual.get(entry.getKey());
                if (entry.getValue() instanceof CompoundTag nested) {
                    if (!(value instanceof CompoundTag compound) || !includes(compound, nested)) {
                        return false;
                    }
                } else if (!entry.getValue().equals(value)) {
                    return false;
                }
            }
            return true;
        }
    }

}
