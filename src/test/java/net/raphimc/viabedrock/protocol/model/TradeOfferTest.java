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
import net.raphimc.viabedrock.api.model.container.entity.MerchantContainer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TradeOfferTest {

    @Test
    void explicitBlockAtRuntimeZeroRemainsAnIngredientConstraint() {
        final var required = new BedrockItem(7);
        required.setBlockRuntimeId(0);
        final var ingredient = new TradeOffer.Ingredient(required, false, 1);
        final var candidate = new BedrockItem(7);
        assertFalse(ingredient.matches(candidate));
        candidate.setBlockRuntimeId(0);
        assertTrue(ingredient.matches(candidate));
        candidate.setBlockRuntimeId(1);
        assertFalse(ingredient.matches(candidate));
        required.setBlockRuntimeId(null);
        assertTrue(ingredient.matches(candidate));
    }

    @Test
    void decodesDiscountedCostsWildcardDamageAndTaggedResults() {
        final CompoundTag first = item((byte) 16, Short.MAX_VALUE);
        final CompoundTag second = item((byte) 1, (short) 3);
        final CompoundTag result = item((byte) 1, (short) 5);
        final CompoundTag enchant = new CompoundTag();
        enchant.putShort("id", (short) 39);
        enchant.putShort("lvl", (short) 3);
        final CompoundTag resultData = new CompoundTag();
        resultData.put("ench", new ListTag<>(List.of(enchant)));
        result.put("tag", resultData);
        final CompoundTag recipe = new CompoundTag();
        recipe.put("buyA", first);
        recipe.putInt("buyCountA", 24);
        recipe.put("buyB", second);
        recipe.putInt("buyCountB", 2);
        recipe.put("sell", result);
        recipe.putInt("netId", 4925);
        recipe.putInt("tier", 1);
        recipe.putInt("uses", 2);
        recipe.putInt("maxUses", 16);
        recipe.putInt("traderExp", 2);
        final CompoundTag root = new CompoundTag();
        root.put("Recipes", new ListTag<>(List.of(recipe)));

        final TradeOffer offer = TradeOffer.read(root, tag -> new BedrockItem(9, (short) 0,
                tag.getByte("Count"), tag.getCompoundTag("tag"))).get(0);

        assertEquals(16, offer.first().item().amount());
        assertEquals(24, offer.first().baseCount());
        assertTrue(offer.first().wildcardDamage());
        assertEquals(0, offer.first().item().data());
        assertEquals(3, offer.second().item().data());
        assertEquals(5, offer.result().data());
        assertEquals(resultData, offer.result().tag());
        assertFalse(offer.available(0));
        assertTrue(offer.available(1));
        assertFalse(offer.used(14).available(1));
        assertEquals(16, offer.used(Integer.MAX_VALUE).uses());
    }

    @Test
    void defaultsToSevenUsesForMissingOrMistypedLimitsButHonorsExplicitZero() {
        final CompoundTag recipe = new CompoundTag();
        recipe.put("buyA", item((byte) 1, (short) 0));
        recipe.put("sell", item((byte) 1, (short) 0));
        recipe.putInt("netId", 1);
        recipe.putInt("uses", 6);
        final CompoundTag mistyped = recipe.copy();
        mistyped.putInt("netId", 2);
        mistyped.putByte("maxUses", (byte) 1);
        final CompoundTag disabled = recipe.copy();
        disabled.putInt("netId", 3);
        disabled.putInt("uses", 0);
        disabled.putInt("maxUses", 0);
        final CompoundTag root = new CompoundTag();
        root.put("Recipes", new ListTag<>(List.of(recipe, mistyped, disabled)));

        final List<TradeOffer> offers = TradeOffer.read(root, tag -> new BedrockItem(9, (short) 0, tag.getByte("Count")));

        for (final TradeOffer offer : offers.subList(0, 2)) {
            assertTrue(offer.available(0));
            assertFalse(offer.used(1).available(0));
        }
        assertFalse(offers.get(2).available(0));
    }

    @Test
    void hiddenProgressRecipeDoesNotRedirectLegacyStockChanges() {
        final CompoundTag first = new CompoundTag();
        first.put("buyA", item((byte) 2, (short) 0));
        first.put("sell", item((byte) 1, (short) 0));
        first.putInt("netId", 11);
        final CompoundTag placeholder = new CompoundTag();
        placeholder.putInt("tier", 5);
        placeholder.putInt("maxUses", 0);
        final CompoundTag last = first.copy();
        last.putInt("netId", 17);
        final CompoundTag root = new CompoundTag();
        root.put("Recipes", new ListTag<>(List.of(first, placeholder, last)));
        final var offers = TradeOffer.read(root, tag -> new BedrockItem(9, (short) 0, tag.getByte("Count")));
        final var merchant = new MerchantContainer(null, (byte) 2, null, -42, true, true, 0, offers);

        assertEquals(2, merchant.offers().size());
        assertFalse(merchant.notifyTrade(-42, 1));
        assertTrue(merchant.notifyTrade(-42, 2));
        assertTrue(merchant.notifyTrade(-42, 2));
        assertEquals(0, merchant.offers().getFirst().uses());
        assertEquals(17, merchant.offers().getLast().networkId());
        assertEquals(2, merchant.offers().getLast().uses());
    }

    @Test
    void readsSingleIngredientOfferWithEmptySecondCostAndProgressPlaceholder() {
        final CompoundTag recipe = new CompoundTag();
        recipe.put("buyA", item((byte) 2, (short) 0));
        recipe.put("buyB", new CompoundTag());
        recipe.putInt("buyCountB", 0);
        recipe.put("sell", item((byte) 1, (short) 0));
        recipe.putInt("netId", 1);
        recipe.putInt("maxUses", 16);

        final CompoundTag placeholder = new CompoundTag();
        placeholder.putInt("tier", 5);
        placeholder.putInt("maxUses", 0);
        final CompoundTag root = new CompoundTag();
        root.put("Recipes", new ListTag<>(List.of(recipe, placeholder)));

        final List<TradeOffer> offers = TradeOffer.read(root, tag -> new BedrockItem(9, (short) 0, tag.getByte("Count")));

        assertEquals(1, offers.size());
        assertEquals(1, offers.getFirst().networkId());
        assertNull(offers.getFirst().second());
    }

    @Test
    void matchesRequiredTagsWithoutRejectingAdditionalItemData() {
        final CompoundTag required = new CompoundTag();
        final CompoundTag display = new CompoundTag();
        display.putString("Name", "Trade name");
        required.put("display", display);
        final var ingredient = new TradeOffer.Ingredient(new BedrockItem(7, (short) 2, (byte) 4, required), true, 4);
        final CompoundTag actual = required.copy();
        actual.putInt("RepairCost", 2);
        final BedrockItem stack = new BedrockItem(7, (short) 20, (byte) 8, actual);
        assertTrue(ingredient.matches(stack));
        stack.tag().getCompoundTag("display").putString("Name", "Different");
        assertFalse(ingredient.matches(stack));
        assertFalse(ingredient.matches(new BedrockItem(8, (short) 0, (byte) 8)));
    }

    @Test
    void capsCraftsByBothIngredientsStockAndUnlockedTier() {
        final var first = new TradeOffer.Ingredient(new BedrockItem(1, (short) 0, (byte) 16), true, 24);
        final var second = new TradeOffer.Ingredient(new BedrockItem(2), false, 1);
        final TradeOffer offer = new TradeOffer(0, 7, 1, first, second, new BedrockItem(3), 2, 5, 10);
        assertEquals(2, offer.crafts(new BedrockItem(1, (short) 5, (byte) 64), new BedrockItem(2, (short) 0, (byte) 2), 1));
        assertEquals(3, offer.crafts(new BedrockItem(1, (short) 0, (byte) 64), new BedrockItem(2, (short) 0, (byte) 64), 1));
        assertEquals(0, offer.crafts(new BedrockItem(1, (short) 0, (byte) 64), BedrockItem.empty(), 1));
        assertEquals(0, offer.crafts(new BedrockItem(1, (short) 0, (byte) 64), new BedrockItem(2), 0));
    }

    private static CompoundTag item(final byte count, final short damage) {
        final CompoundTag tag = new CompoundTag();
        tag.putByte("Count", count);
        tag.putShort("Damage", damage);
        return tag;
    }

}
