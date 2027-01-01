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
package com.viaversion.viafabricplus.bedrock.inventory;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.raphimc.viabedrock.protocol.rewriter.ItemDataRewriter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class CartographyPreviewTest {

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        for (final var item : new Item[]{Items.FILLED_MAP, Items.GLASS_PANE, Items.COMPASS, Items.MAP, Items.PAPER}) {
            if (!item.builtInRegistryHolder().areComponentsBound()) {
                item.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
            }
        }
    }

    @Test
    void glassAboveTheMapShowsTheSameLockAsGlassBelowIt() {
        final var map = bedrockItem(Items.FILLED_MAP, "minecraft:filled_map");
        final var glass = bedrockItem(Items.GLASS_PANE, "minecraft:glass_pane");
        assertSame(map, CartographyPreview.input(0, glass, map));
        assertSame(glass, CartographyPreview.input(1, glass, map));
        assertSame(map, CartographyPreview.input(0, map, glass));
        assertSame(glass, CartographyPreview.input(1, map, glass));
    }

    @Test
    void makingAnEmptyLocatorMapShowsNeitherTheCloneNorAnExtension() {
        final var compass = bedrockItem(Items.COMPASS, "minecraft:compass");
        assertTrue(CartographyPreview.input(1, compass, bedrockItem(Items.MAP, "minecraft:empty_map")).isEmpty());
        assertTrue(CartographyPreview.input(1, compass, bedrockItem(Items.PAPER, "minecraft:paper")).isEmpty());
    }

    @Test
    void javaMenusKeepTheirOriginalPreviewEvenWithoutTheMap() {
        final var paper = new ItemStack(Items.PAPER);
        assertSame(paper, CartographyPreview.input(1, ItemStack.EMPTY, paper));
    }

    private static ItemStack bedrockItem(final Item item, final String identifier) {
        final var tag = new CompoundTag();
        tag.putString(ItemDataRewriter.BEDROCK_IDENTIFIER_TAG, identifier);
        final var stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

}
