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

import com.viaversion.viaversion.api.connection.UserConnection;

import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.recipe.ItemDescriptor;
import net.raphimc.viabedrock.protocol.model.recipe.ItemDescriptorType;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CraftingTableContainerTest {

    @Test
    void recipePlacementBacktracksInventorySourcesWithoutConsumingClearedGridItems() {
        final BedrockItem[] inventory = BedrockItem.emptyArray(36);
        inventory[0] = new BedrockItem(1, (short) 0, (byte) 4);
        inventory[0].setNetId(17);
        inventory[1] = new BedrockItem(2, (short) 0, (byte) 2);
        inventory[1].setNetId(18);
        inventory[9] = new BedrockItem(1);
        inventory[9].setNetId(19);

        final List<CraftingTableContainer.PlacementIngredient> ingredients = List.of(
                new CraftingTableContainer.PlacementIngredient(32, new TestDescriptor(0, 1)),
                new CraftingTableContainer.PlacementIngredient(33, new TestDescriptor(1, 2)),
                new CraftingTableContainer.PlacementIngredient(34, new TestDescriptor(1, 2)));
        final boolean[] clearedGridItems = new boolean[36];
        clearedGridItems[9] = true;
        final CraftingTableContainer.PlacementPlan plan = CraftingTableContainer.planPlacement(
                ingredients, inventory, clearedGridItems, item -> 64,
                (descriptor, item) -> descriptor.matchesItem(null, item), 1);

        assertArrayEquals(new int[] {1, 0, 0}, plan.sources());
        assertArrayEquals(new int[] {1, 2, 2}, plan.amounts());
        assertNull(CraftingTableContainer.planPlacement(ingredients, inventory,
                clearedGridItems, item -> 64,
                (descriptor, item) -> descriptor.matchesItem(null, item), 2));
    }

    private record TestDescriptor(int id, int amount) implements ItemDescriptor {

        @Override
        public ItemDescriptorType getType() {
            return ItemDescriptorType.ITEM_NAME;
        }

        @Override
        public boolean matchesItem(final UserConnection user, final BedrockItem item) {
            return !item.isEmpty() && (this.id == 0 || this.id == item.identifier());
        }

        @Override
        public ItemDescriptor withAmount(final int amount) {
            return new TestDescriptor(this.id, amount);
        }
    }

}
