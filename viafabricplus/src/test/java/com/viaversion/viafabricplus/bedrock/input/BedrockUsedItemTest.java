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
package com.viaversion.viafabricplus.bedrock.input;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.raphimc.viabedrock.protocol.rewriter.ItemDataRewriter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockUsedItemTest {

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        for (final var item : new Item[]{Items.PAPER, Items.STONE}) {
            if (!item.builtInRegistryHolder().areComponentsBound()) {
                item.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
            }
        }
    }

    @Test
    void differentNativeDefinitionsCannotContinueTheSameCarrierUseCycle() {
        final var timed = food("fixture:timed", 32);
        final var instant = food("fixture:instant", 0);
        assertFalse(BedrockUsedItem.matches(instant, timed));
        assertFalse(BedrockUsedItem.matches(new ItemStack(Items.PAPER), timed));
    }

    @Test
    void countAndComponentUpdatesKeepTheSameNativeUseCycle() {
        final var active = food("fixture:food", 32);
        final var updated = food("fixture:food", 32);
        updated.setCount(12);
        updated.set(DataComponents.CUSTOM_DATA, updated.get(DataComponents.CUSTOM_DATA).update(tag -> tag.putInt("network_id", 42)));
        assertTrue(BedrockUsedItem.matches(updated, active));
    }

    @Test
    void identicalStackInAnotherHotbarSlotEndsTheUseCycle() {
        final var active = food("fixture:food", 32);
        final var held = active.copy();
        final int useSlot = BedrockUsedItem.slot(InteractionHand.MAIN_HAND, 2);
        assertFalse(BedrockUsedItem.continues(held, active, useSlot, BedrockUsedItem.slot(InteractionHand.MAIN_HAND, 3)));
        assertTrue(BedrockUsedItem.continues(held, active, useSlot, BedrockUsedItem.slot(InteractionHand.MAIN_HAND, 2)));
    }

    @Test
    void offhandUseContinuesAcrossHotbarSelection() {
        final var active = food("fixture:food", 32);
        final int useSlot = BedrockUsedItem.slot(InteractionHand.OFF_HAND, 2);
        assertTrue(BedrockUsedItem.continues(active.copy(), active, useSlot, BedrockUsedItem.slot(InteractionHand.OFF_HAND, 5)));
    }

    @Test
    void absentNativeMetadataRetainsJavaItemIdentity() {
        assertTrue(BedrockUsedItem.matches(new ItemStack(Items.PAPER), new ItemStack(Items.PAPER, 2)));
        assertFalse(BedrockUsedItem.matches(new ItemStack(Items.STONE), new ItemStack(Items.PAPER)));
    }

    private static ItemStack food(final String identifier, final int duration) {
        final var tag = new CompoundTag();
        tag.putString(ItemDataRewriter.BEDROCK_IDENTIFIER_TAG, identifier);
        tag.putInt(ItemDataRewriter.BEDROCK_USE_DURATION_TAG, duration);
        final var stack = new ItemStack(Items.PAPER, 64);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

}
