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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import net.raphimc.viabedrock.api.model.container.block.CraftingTableContainer;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.recipe.MultiRecipe;
import net.raphimc.viabedrock.protocol.model.recipe.RecipeType;
import net.raphimc.viabedrock.protocol.model.recipe.ShapelessRecipe;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CraftingTableOutputTest {

    private static RecipeTable recipeTable(final MultiRecipe recipe, final int networkId) {
        final Map<Class<?>, Object> storage = new HashMap<>();
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) -> method.getName().equals("get") ? storage.get(args[0]) : null);
        storage.put(InventoryTracker.class, new InventoryTracker(user));
        storage.put(InventoryRequestTracker.class, new InventoryRequestTracker(user));
        final var items = mock(ItemRewriter.class);
        storage.put(ItemRewriter.class, items);
        when(items.itemIdentifier(any(BedrockItem.class))).thenAnswer(call -> switch (call.<BedrockItem>getArgument(0).identifier()) {
            case 41 -> "minecraft:filled_map";
            case 42 -> "minecraft:empty_map";
            case 44 -> "minecraft:compass";
            case 45 -> "minecraft:written_book";
            case 46 -> "minecraft:writable_book";
            case 47 -> "minecraft:banner";
            case 48 -> "minecraft:shield";
            default -> "minecraft:paper";
        });
        final var tracker = new CraftingDataTracker(user);
        storage.put(CraftingDataTracker.class, tracker);
        final var table = new CraftingTableContainer(user, (byte) 5, null, null);
        table.setItems(BedrockItem.emptyArray(table.size()));
        tracker.updateCraftingDataList(List.of(new CraftingDataStorage(RecipeType.MULTI, networkId, recipe, true)), true);
        final var maps = new MapTracker(user);
        storage.put(MapTracker.class, maps);
        return new RecipeTable(table, tracker, maps, items);
    }

    @Test
    void bannerPatternsUseGridPositionsAndConsumeTheActualMaterial() {
        final var recipe = new MultiRecipe(UUID.fromString("d81aaeaf-e172-4440-9225-868df030d27b"));
        final var fixture = recipeTable(recipe, 2860);
        final var table = fixture.table();
        final var items = fixture.items();
        when(items.itemIdentifier(new BedrockItem(61))).thenReturn("minecraft:red_dye");
        when(items.itemIdentifier(new BedrockItem(62))).thenReturn("minecraft:oxeye_daisy");
        when(items.itemIdentifier(new BedrockItem(63))).thenReturn("minecraft:flower_banner_pattern");
        when(items.itemIdentifier(new BedrockItem(64))).thenReturn("minecraft:blue_dye");
        final var banner = new BedrockItem(47, (short) 4, (byte) 2, null);
        table.setItem(36, banner);
        table.setItem(38, new BedrockItem(61));
        final var square = table.getItem(50);
        assertEquals(47, square.identifier());
        assertEquals(4, square.data());
        assertEquals(1, square.amount());
        assertEquals("bl", square.tag().getListTag("Patterns", CompoundTag.class).get(0).getString("Pattern"));
        assertNull(banner.tag());
        table.setItem(39, new BedrockItem(64));
        assertTrue(table.getItem(50).isEmpty());
        table.setItem(40, new BedrockItem(61));
        final var stripe = table.getItem(50).tag().getListTag("Patterns", CompoundTag.class).get(0);
        assertEquals("bs", stripe.getString("Pattern"));
        assertEquals(1, stripe.getInt("Color"));

        table.setItem(39, BedrockItem.empty());
        table.setItem(40, BedrockItem.empty());
        table.setItem(36, square);
        table.setItem(32, new BedrockItem(63));
        assertTrue(table.getItem(50).isEmpty());
        table.setItem(32, new BedrockItem(62));
        final var layers = table.getItem(50).tag().getListTag("Patterns", CompoundTag.class);
        assertEquals(2, layers.size());
        assertEquals("bl", layers.get(0).getString("Pattern"));
        assertEquals("flo", layers.get(1).getString("Pattern"));
        assertEquals(1, layers.get(1).getInt("Color"));
        assertArrayEquals(new int[]{1, 0, 0, 0, 1, 0, 1, 0, 0}, fixture.tracker().getRecipeMatch(table).amounts());
        table.setItem(33, new BedrockItem(61));
        assertTrue(table.getItem(50).isEmpty());
    }

    @Test
    void rocketCarriesTheFadedStarAndCountsOccupiedPowderSlots() {
        final var fixture = recipeTable(new MultiRecipe(new UUID(0, 2)), 2862);
        final var items = fixture.items();
        final var table = fixture.table();
        final var names = List.of("gunpowder", "red_dye", "blue_dye", "gold_nugget", "diamond", "glowstone_dust",
                "lime_dye", "orange_dye", "firework_star", "feather");
        for (int i = 0; i < names.size(); i++) {
            when(items.itemIdentifier(new BedrockItem(60 + i))).thenReturn("minecraft:" + names.get(i));
        }
        when(items.createNamedItem("minecraft:firework_star", 1, 1)).thenAnswer(call -> new BedrockItem(68));
        when(items.createNamedItem("minecraft:firework_rocket", 0, 3)).thenAnswer(call -> new BedrockItem(70, (short) 0, (byte) 3, null));
        for (int i = 0; i < 6; i++) {
            table.setItem(32 + i, new BedrockItem(60 + i));
        }
        final var star = table.getItem(50);
        assertEquals(68, star.identifier());
        assertEquals(0xFF763968, star.tag().getInt("customColor"));
        final var effect = star.tag().getCompoundTag("FireworksItem");
        assertArrayEquals(new byte[]{1, 4}, effect.getByteArrayTag("FireworkColor").getValue());
        assertEquals(2, effect.getByte("FireworkType"));
        assertEquals(1, effect.getByte("FireworkTrail"));
        assertEquals(1, effect.getByte("FireworkFlicker"));
        table.setItem(38, new BedrockItem(69));
        assertTrue(table.getItem(50).isEmpty());

        table.setItems(BedrockItem.emptyArray(table.size()));
        when(items.itemIdentifier(star)).thenReturn("minecraft:firework_star");
        table.setItem(32, star);
        table.setItem(33, new BedrockItem(66));
        table.setItem(34, new BedrockItem(67));
        final var faded = table.getItem(50);
        assertEquals(68, faded.identifier());
        assertEquals(0xFF763968, faded.tag().getInt("customColor"));
        assertArrayEquals(new byte[0], effect.getByteArrayTag("FireworkFade").getValue());
        when(items.itemIdentifier(faded)).thenReturn("minecraft:firework_star");
        table.setItem(32, faded);
        table.setItem(33, new BedrockItem(43));
        for (int i = 34; i <= 36; i++) {
            table.setItem(i, new BedrockItem(60));
        }
        final var rockets = table.getItem(50);
        assertEquals(3, rockets.amount());
        final var fireworks = rockets.tag().getCompoundTag("Fireworks");
        assertEquals(3, fireworks.getByte("Flight"));
        final var explosion = fireworks.getListTag("Explosions", CompoundTag.class).get(0);
        assertArrayEquals(new byte[]{10, 14}, explosion.getByteArrayTag("FireworkFade").getValue());
        assertArrayEquals(new byte[]{1, 4}, explosion.getByteArrayTag("FireworkColor").getValue());
        table.setItem(37, new BedrockItem(60));
        assertTrue(table.getItem(50).isEmpty());
        table.setItem(37, BedrockItem.empty());
        table.setItem(32, BedrockItem.empty());
        assertTrue(table.getItem(50).tag().getCompoundTag("Fireworks").getListTag("Explosions").isEmpty());
    }

    @Test
    void shieldKeepsDamageAndNameWhenDecoratedAndRejectsAnotherBanner() {
        final var recipe = new MultiRecipe(UUID.fromString("00000000-0000-0000-0000-0000000000c8"));
        final var fixture = recipeTable(recipe, 2861);
        final var table = fixture.table();
        final var shield = new CompoundTag();
        shield.putInt("Damage", 37);
        final var display = new CompoundTag();
        display.putString("Name", "Harbor");
        shield.put("display", display);
        table.setItem(32, new BedrockItem(48, (short) 0, (byte) 1, shield));
        final var banner = new CompoundTag();
        banner.putInt("Type", 0);
        table.setItem(33, new BedrockItem(47, (short) 4, (byte) 1, banner));
        final var decorated = table.getItem(50);
        assertEquals(48, decorated.identifier());
        assertEquals(4, decorated.tag().getInt("Base"));
        assertEquals(37, decorated.tag().getInt("Damage"));
        assertEquals("Harbor", decorated.tag().getCompoundTag("display").getString("Name"));
        assertNull(shield.get("Base"));
        table.setItem(32, decorated);
        assertTrue(table.getItem(50).isEmpty());

        table.setItem(32, new BedrockItem(48));
        assertEquals(0, table.getItem(50).tag().getInt("Damage", -1));
        assertNull(table.getItem(32).tag());
        final var special = new CompoundTag();
        special.putInt("Type", 1);
        table.setItem(33, new BedrockItem(47, (short) 15, (byte) 1, special));
        final var converted = table.getItem(50).tag();
        assertNull(converted.get("Type"));
        final var pattern = converted.getListTag("Patterns", CompoundTag.class).get(0);
        assertEquals("ill", pattern.getString("Pattern"));
        assertEquals(15, pattern.getInt("Color"));

        final var layers = new ListTag<>(CompoundTag.class);
        for (int i = 0; i < 7; i++) {
            layers.add(pattern.copy());
        }
        final var excessive = new CompoundTag();
        excessive.put("Patterns", layers);
        table.setItem(33, new BedrockItem(47, (short) 0, (byte) 1, excessive));
        assertTrue(table.getItem(50).isEmpty());
    }

    @Test
    void bannerDuplicationRequiresOnePlainBannerOfTheSameBaseColor() {
        final var recipe = new MultiRecipe(UUID.fromString("b5c5d105-75a2-4076-af2b-923ea2bf4bf0"));
        final var fixture = recipeTable(recipe, 2859);
        final var table = fixture.table();
        final var tag = new CompoundTag();
        final var flower = new CompoundTag();
        flower.putString("Pattern", "flo");
        flower.putInt("Color", 1);
        tag.put("Patterns", new ListTag<>(List.of(flower)));
        final var banner = new BedrockItem(47, (short) 4, (byte) 3, tag);
        banner.setNetId(7);
        table.setItem(33, new BedrockItem(47, (short) 4, (byte) 1));
        table.setItem(37, banner);
        final var match = fixture.tracker().getRecipeMatch(table);
        assertEquals(2, match.preview().amount());
        assertNull(match.preview().netId());
        assertEquals(tag, match.preview().tag());
        assertEquals(4, match.preview().data());
        assertArrayEquals(new int[]{0, 1, 0, 0, 0, 1, 0, 0, 0}, match.amounts());
        table.setItem(33, new BedrockItem(47, (short) 1, (byte) 1));
        assertTrue(table.getItem(50).isEmpty());
        table.setItem(33, banner.copy());
        assertTrue(table.getItem(50).isEmpty());
        final var base = new CompoundTag();
        base.putInt("Base", 4);
        table.setItem(33, new BedrockItem(47, (short) 1, (byte) 1, base));
        assertEquals(2, table.getItem(50).amount());
        final var special = base.copy();
        special.putInt("Type", 1);
        table.setItem(33, new BedrockItem(47, (short) 1, (byte) 1, special));
        assertTrue(table.getItem(50).isEmpty());
    }

    @Test
    void cloningBooksReturnsTheOriginalAndStopsAfterTwoGenerations() {
        final var recipe = new MultiRecipe(UUID.fromString("d1ca6b84-338e-4f2f-9c6b-76cc8b4bd98d"));
        final var fixture = recipeTable(recipe, 2871);
        final var table = fixture.table();
        final var tag = new CompoundTag();
        tag.putString("author", "Surveyor");
        tag.putString("title", "Harbor");
        tag.putInt("generation", 0);
        final var page = new CompoundTag();
        page.putString("text", "Ship log");
        tag.put("pages", new ListTag<>(List.of(page)));
        final var original = new BedrockItem(45, (short) 0, (byte) 1, tag);
        original.setNetId(4);
        table.setItem(32, original);
        table.setItem(34, new BedrockItem(46));
        table.setItem(35, new BedrockItem(46));
        final var match = fixture.tracker().getRecipeMatch(table);
        final var copies = match.preview();
        assertEquals(2, copies.amount());
        assertEquals(1, copies.tag().getInt("generation"));
        assertEquals("Surveyor", copies.tag().getString("author"));
        assertEquals("Ship log", copies.tag().getListTag("pages", CompoundTag.class).get(0).getString("text"));
        assertEquals("§o§fHarbor§r", copies.tag().getCompoundTag("display").getString("Name"));
        assertEquals(2, match.results().size());
        final var returned = match.results().getLast();
        assertEquals(1, returned.amount());
        assertEquals(tag, returned.tag());
        assertNull(returned.netId());
        assertNull(tag.get("display"));
        assertEquals(0, tag.getInt("generation"));
        table.setItem(32, copies);
        final var second = table.getItem(50);
        assertEquals(2, second.tag().getInt("generation"));
        table.setItem(32, second);
        assertTrue(table.getItem(50).isEmpty());
        table.setItem(32, original);
        table.setItem(33, original.copy());
        assertTrue(table.getItem(50).isEmpty());
    }

    @Test
    void decoratedPotPreservesTheFourSidePatternsAndRejectsExtraIngredients() {
        final var recipe = new MultiRecipe(UUID.fromString("685a742a-c42e-4a4e-88ea-5eb83fc98e5b"));
        final var fixture = recipeTable(recipe, 2872);
        final var table = fixture.table();
        final var items = fixture.items();
        final var names = List.of("minecraft:angler_pottery_sherd", "minecraft:archer_pottery_sherd",
                "minecraft:blade_pottery_sherd", "minecraft:brewer_pottery_sherd");
        when(items.createNamedItem("minecraft:decorated_pot", 0, 1)).thenAnswer(call -> new BedrockItem(61));
        for (int i = 0; i < names.size(); i++) {
            final var sherd = new BedrockItem(50 + i);
            when(items.matchesRecipeTag("minecraft:decorated_pot_sherds", sherd)).thenReturn(true);
            when(items.itemIdentifier(sherd)).thenReturn(names.get(i));
            table.setItem(33 + 2 * i, sherd);
        }
        final var result = table.getItem(50);
        assertEquals(61, result.identifier());
        assertEquals(names, result.tag().getListTag("sherds", StringTag.class).stream().map(StringTag::getValue).toList());
        assertArrayEquals(new int[]{0, 1, 0, 1, 0, 1, 0, 1, 0}, fixture.tracker().getRecipeMatch(table).amounts());
        table.setItem(36, new BedrockItem(43));
        assertTrue(table.getItem(50).isEmpty());
        table.setItem(36, BedrockItem.empty());
        table.setItem(37, new BedrockItem(43));
        assertTrue(table.getItem(50).isEmpty());

        final var brick = new BedrockItem(60);
        when(items.matchesRecipeTag("minecraft:decorated_pot_sherds", brick)).thenReturn(true);
        when(items.itemIdentifier(brick)).thenReturn("minecraft:brick");
        table.setItem(37, brick);
        assertEquals("minecraft:brick", table.getItem(50).tag().getListTag("sherds", StringTag.class).get(2).getValue());
        for (final int slot : List.of(33, 35, 39)) {
            table.setItem(slot, brick.copy());
        }
        assertEquals(61, table.getItem(50).identifier());
        assertNull(table.getItem(50).tag().get("sherds"));
    }

    @Test
    void eightPaperSlotsEnlargeTheCenterMapUsingTheServerFamily() {
        final var recipe = new MultiRecipe(UUID.fromString("d392b075-4ba1-40ae-8789-af868d56f6ce"));
        final var fixture = recipeTable(recipe, 2865);
        final var table = fixture.table();
        final var tag = new CompoundTag();
        tag.putLong("map_uuid", 317);
        final var map = new BedrockItem(41, (short) 0, (byte) 1, tag);
        table.setItem(36, map);
        for (int slot = 32; slot < 40; slot++) {
            if (slot != 36) {
                table.setItem(slot, new BedrockItem(43));
            }
        }
        final var origin = new BlockPosition(0, 0, 0);
        final var family = List.of(317L, -21L, 22L, 4L, 55L);
        fixture.maps().updateData(317, (byte) 0, false, origin, (byte) 0, family);
        assertTrue(table.getItem(50).isEmpty());
        table.setItem(40, new BedrockItem(43));
        final var output = table.getItem(50);
        assertEquals(41, output.identifier());
        assertEquals(-21L, output.tag().getLong("map_uuid"));
        assertEquals(1, output.tag().getByte("map_is_init"));
        assertNull(tag.get("map_is_init"));
        assertEquals(317, tag.getLong("map_uuid"));
        assertEquals(2865, fixture.tracker().getRecipeMatch(table).data().networkId());
        table.setItem(32, map);
        table.setItem(36, new BedrockItem(43));
        assertTrue(table.getItem(50).isEmpty());
        table.setItem(32, new BedrockItem(43));
        fixture.maps().updateData(317, (byte) 0, true, origin, (byte) 0, family);
        table.setItem(36, map);
        assertTrue(table.getItem(50).isEmpty());
    }

    @Test
    void aCompassUpgradesOnlyMapsWithoutPlayerTracking() {
        final var recipe = new MultiRecipe(UUID.fromString("aecd2294-4b94-434b-8667-4499bb2c9327"));
        final var table = recipeTable(recipe, 2868).table();
        table.setItem(32, new BedrockItem(44));
        table.setItem(34, new BedrockItem(42));
        final var empty = table.getItem(50);
        assertEquals(42, empty.identifier());
        assertEquals(2, empty.data());
        table.setItem(34, empty);
        assertTrue(table.getItem(50).isEmpty());

        final var tag = new CompoundTag();
        tag.putLong("map_uuid", 317);
        table.setItem(34, new BedrockItem(41, (short) 0, (byte) 2, tag));
        final var filled = table.getItem(50);
        assertEquals(1, filled.amount());
        assertEquals(317, filled.tag().getLong("map_uuid"));
        assertEquals(1, filled.tag().getByte("map_display_players"));
        assertNull(tag.get("map_display_players"));
        table.setItem(34, filled);
        assertTrue(table.getItem(50).isEmpty());
        table.setItem(34, new BedrockItem(42, (short) 0, (byte) 1, filled.tag()));
        assertTrue(table.getItem(50).isEmpty());
    }

    @Test
    void cloningCountsBlankSlotsAndCopiesOnlyOneFilledMap() {
        final var clone = new MultiRecipe(UUID.fromString("85939755-ba10-4d9d-a4cc-efb7a8e943c4"));
        final var fixture = recipeTable(clone, 2863);
        final var table = fixture.table();
        final var tag = new CompoundTag();
        tag.putLong("map_uuid", 317);
        final var display = new CompoundTag();
        display.putString("Name", "Harbor");
        tag.put("display", display);
        final var filled = new BedrockItem(41, (short) 0, (byte) 1, tag);
        filled.setNetId(14);
        table.setItem(32, new BedrockItem(42, (short) 0, (byte) 3));
        table.setItem(39, filled);
        assertEquals(2, table.getItem(50).amount());
        table.setItem(40, new BedrockItem(42));
        final var match = fixture.tracker().getRecipeMatch(table);
        assertEquals(2863, match.data().networkId());
        assertArrayEquals(new int[]{1, 0, 0, 0, 0, 0, 0, 1, 1}, match.amounts());
        final var result = table.getItem(50);
        assertEquals(41, result.identifier());
        assertEquals(3, result.amount());
        assertEquals(317, result.tag().getLong("map_uuid"));
        assertEquals("Harbor", result.tag().getCompoundTag("display").getString("Name"));
        assertNull(result.netId());
        assertEquals(1, filled.amount());
        table.setItem(33, filled.copy());
        assertTrue(table.getItem(50).isEmpty());
        table.setItem(33, new BedrockItem(43));
        assertTrue(table.getItem(50).isEmpty());
    }

    @Test
    void repairUsesTheRegisteredRecipeAndKeepsOnlyCursesFromBothInputs() {
        final Map<Class<?>, Object> storage = new HashMap<>();
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) -> method.getName().equals("get") ? storage.get(args[0]) : null);
        storage.put(InventoryTracker.class, new InventoryTracker(user));
        storage.put(InventoryRequestTracker.class, new InventoryRequestTracker(user));
        final var items = mock(ItemRewriter.class);
        storage.put(ItemRewriter.class, items);
        when(items.itemIdentifier(any(BedrockItem.class))).thenReturn("minecraft:diamond_boots");
        final var tracker = new CraftingDataTracker(user);
        storage.put(CraftingDataTracker.class, tracker);
        final var table = new CraftingTableContainer(user, (byte) 5, null, null);
        table.setItems(BedrockItem.emptyArray(table.size()));
        final var left = boots(250, 28, 0);
        table.setItem(32, left);
        table.setItem(39, boots(252, 27, 2));
        assertTrue(table.getItem(50).isEmpty());

        final var repair = new MultiRecipe(new UUID(0, 1));
        tracker.updateCraftingDataList(List.of(new CraftingDataStorage(RecipeType.MULTI, 2870, repair, true)), true);
        table.setItem(39, BedrockItem.empty());
        table.setItem(39, boots(252, 27, 2));
        final var result = table.getItem(50);
        assertEquals(30001, result.identifier());
        assertEquals(52, result.tag().getInt("Damage"));
        assertEquals(2, result.tag().size());
        final var ench = result.tag().getListTag("ench", CompoundTag.class);
        assertEquals(List.of((short) 28, (short) 27), ench.stream().map(entry -> entry.getShort("id")).toList());
        assertEquals(250, left.tag().getInt("Damage"));
        final var match = tracker.getRecipeMatch(table);
        assertEquals(2870, match.data().networkId());
        assertArrayEquals(new int[]{1, 0, 0, 0, 0, 0, 0, 1, 0}, match.amounts());
        table.setItem(33, new BedrockItem(42));
        assertTrue(table.getItem(50).isEmpty());
        table.setItem(33, BedrockItem.empty());
        table.setItem(39, new BedrockItem(42));
        assertTrue(table.getItem(50).isEmpty());
    }

    private static BedrockItem boots(final int damage, final int curse, final int ordinary) {
        final var tag = new CompoundTag();
        tag.putInt("Damage", damage);
        tag.putInt("RepairCost", 7);
        tag.putString("custom", "discard");
        final var ench = new ListTag<>(CompoundTag.class);
        for (final int id : new int[]{curse, ordinary}) {
            final var entry = new CompoundTag();
            entry.putShort("id", (short) id);
            entry.putShort("lvl", (short) 1);
            ench.add(entry);
        }
        tag.put("ench", ench);
        return new BedrockItem(30001, (short) 0, (byte) 1, tag);
    }

    @Test
    void replayedIngredientAfterRestoredSnapshotShowsTheResult() {
        final Map<Class<?>, Object> storage = new HashMap<>();
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) -> method.getName().equals("get") ? storage.get(args[0]) : null);
        storage.put(InventoryTracker.class, new InventoryTracker(user));
        storage.put(InventoryRequestTracker.class, new InventoryRequestTracker(user));
        storage.put(ItemRewriter.class, mock(ItemRewriter.class));
        final BedrockItem planks = new BedrockItem(5);
        planks.setAmount(4);
        final var recipe = new ShapelessRecipe("minecraft:oak_planks", UUID.randomUUID(), "crafting_table", 0, List.of(), List.of(planks));
        final var data = new CraftingDataStorage(RecipeType.SHAPELESS, 1, recipe, true);
        final CraftingDataTracker recipes = mock(CraftingDataTracker.class);
        storage.put(CraftingDataTracker.class, recipes);
        final var table = new CraftingTableContainer(user, (byte) 5, null, null);
        when(recipes.getRecipeMatch(any())).thenAnswer(call -> table.getItem(32).isEmpty()
                ? null : new CraftingDataTracker.RecipeMatch(data, new int[]{1}));

        // A completed transfer batch restores the snapshot taken before the log was placed, then replays the accepted place.
        table.setItems(BedrockItem.emptyArray(table.size()));
        assertTrue(table.getItem(50).isEmpty());
        final BedrockItem log = new BedrockItem(17);
        log.setAmount(1);
        table.setItem(32, log);
        assertEquals(planks, table.getItem(50));
        table.setItem(32, BedrockItem.empty());
        assertTrue(table.getItem(50).isEmpty());
    }

    private record RecipeTable(CraftingTableContainer table, CraftingDataTracker tracker, MapTracker maps, ItemRewriter items) {
    }

}
