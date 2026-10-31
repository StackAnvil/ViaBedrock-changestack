/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package net.raphimc.viabedrock.protocol.types.inventory;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.recipe.ItemDescriptor;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ItemStackAutoCraftTypeTest {

    @Test
    void workbenchBulkCraftMatchesNative2225IngredientDescriptors() {
        // Official 1.26.60.5: Shift-click Chest with 30 oak and two birch planks.
        // The selected candidate crafts three chests with eight named oak ingredients.
        final var oak = new ItemDescriptor.ItemNameDescriptor("minecraft:oak_planks", 0);
        final var ingredients = new ArrayList<ItemDescriptor>(List.of(oak, oak, oak, oak, oak, oak, oak, oak));
        final var action = new ItemStackRequestAction.CraftRecipeAutoAction(4065, 3, ingredients);
        ingredients.clear();
        final ByteBuf buffer = Unpooled.buffer();
        try {
            new ItemStackActionType(new ItemStackRequestResultType(id -> null, 0)).write(buffer, action);
            final byte[] actual = new byte[buffer.readableBytes()];
            buffer.readBytes(actual);
            assertArrayEquals(HexFormat.of().parseHex("""
                0b0de11f03080101146d696e6563726166743a6f616b5f706c616e6b730001000101146d696e6563726166743a6f616b5f706c61
                6e6b730001000101146d696e6563726166743a6f616b5f706c616e6b730001000101146d696e6563726166743a6f616b5f706c61
                6e6b730001000101146d696e6563726166743a6f616b5f706c616e6b730001000101146d696e6563726166743a6f616b5f706c61
                6e6b730001000101146d696e6563726166743a6f616b5f706c616e6b730001000101146d696e6563726166743a6f616b5f706c61
                6e6b73000100
                """.replaceAll("\\s", "")), actual);
            assertEquals(8, action.ingredients().size());
        } finally {
            buffer.release();
        }
    }

    @Test
    void descriptorUnionPreservesUnsignedCountsAndMolangVersion() {
        // Protocol-2225 RecipeIngredient schema, distinct from CraftingData's map/count format.
        final var action = new ItemStackRequestAction.CraftRecipeAutoAction(-1, 255, List.of(
                new ItemDescriptor.InvalidDescriptor(),
                new ItemDescriptor.MolangDescriptor("q.all_tags('x')", 13, 300),
                new ItemDescriptor.ItemTagDescriptor("planks", 65535)));
        final ByteBuf buffer = Unpooled.buffer();
        try {
            new ItemStackActionType(new ItemStackRequestResultType(id -> null, 0)).write(buffer, action);
            final byte[] actual = new byte[buffer.readableBytes()];
            buffer.readBytes(actual);
            assertArrayEquals(HexFormat.of().parseHex(
                    "0b0dffffffff0fff030000010002020f712e616c6c5f7461677328277827290d002c01030306706c616e6b73ffff"), actual);
        } finally {
            buffer.release();
        }
    }

    @Test
    void automaticCraftRejectsValuesThatWouldWrapOnTheWire() {
        final var ingredient = new ItemDescriptor.ItemNameDescriptor("minecraft:oak_planks", 0);
        assertThrows(IllegalArgumentException.class,
                () -> new ItemStackRequestAction.CraftRecipeAutoAction(0, 1, List.of(ingredient)));
        for (final int count : new int[]{0, 256}) {
            assertThrows(IllegalArgumentException.class,
                    () -> new ItemStackRequestAction.CraftRecipeAutoAction(1, count, List.of(ingredient)));
        }
        for (final int amount : new int[]{0, 65536}) {
            assertThrows(IllegalArgumentException.class,
                    () -> new ItemStackRequestAction.CraftRecipeAutoAction(1, 1, List.of(ingredient.withAmount(amount))));
        }
        assertThrows(IllegalArgumentException.class,
                () -> new ItemStackRequestAction.CraftRecipeAutoAction(1, 1,
                        List.of(new ItemDescriptor.MolangDescriptor("q.all_tags('x')", 65549, 1))));
    }

}
