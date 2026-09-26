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

import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.recipe.EnchantData;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnchantmentContainerTest {

    @Test
    void survivalEnchantRequiresCurrentNetworkIdsAndEnoughLapis() {
        final EnchantData option = new EnchantData(7, null, 1, 42);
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

}
