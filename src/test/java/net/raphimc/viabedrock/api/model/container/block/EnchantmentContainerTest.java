/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package net.raphimc.viabedrock.api.model.container.block;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.recipe.EnchantData;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnchantmentContainerTest {

    @Test
    void survivalEnchantRequiresCurrentNetworkIdsAndEnoughLapis() {
        final EnchantData option = new EnchantData(7, List.of(), 42);
        final BedrockItem input = new BedrockItem(1);
        final BedrockItem lapis = new BedrockItem(2, (short) 0, (byte) 2);
        input.setNetId(11);
        lapis.setNetId(12);

        assertTrue(EnchantmentContainer.canEnchant(option, input, lapis, 2, true));
        assertFalse(EnchantmentContainer.canEnchant(option, input, lapis, 3, true));
        lapis.setNetId(null);
        assertFalse(EnchantmentContainer.canEnchant(option, input, lapis, 1, true));
        assertTrue(EnchantmentContainer.canEnchant(option, input, lapis, 1, false));
        input.setNetId(null);
        assertFalse(EnchantmentContainer.canEnchant(option, input, lapis, 1, false));
    }

    @Test
    void resultItemKeepsInputDataAndEverySelectedEnchantment() {
        final BedrockItem input = new BedrockItem(1);
        final CompoundTag inputTag = new CompoundTag();
        inputTag.putInt("Damage", 5);
        input.setTag(inputTag);
        input.setNetId(42);
        final EnchantData option = new EnchantData(7, List.of(
                new EnchantData.Enchantment(9, 2), new EnchantData.Enchantment(10, 1)), 77);

        final BedrockItem result = EnchantmentContainer.resultItem(input, option);
        final ListTag<CompoundTag> enchants = result.tag().getListTag("ench", CompoundTag.class);

        assertEquals(5, result.tag().getInt("Damage", -1));
        assertEquals(2, enchants.size());
        assertEquals(9, enchants.get(0).getShortTag("id").asInt());
        assertEquals(2, enchants.get(0).getShortTag("lvl").asInt());
        assertEquals(10, enchants.get(1).getShortTag("id").asInt());
        assertEquals(1, enchants.get(1).getShortTag("lvl").asInt());
        assertNull(result.netId());
        assertNull(input.tag().get("ench"));
        assertEquals(42, input.netId());
    }

}
