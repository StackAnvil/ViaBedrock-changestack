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
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import net.raphimc.viabedrock.protocol.data.JavaRecipeBook;
import net.raphimc.viabedrock.protocol.model.ItemRegistry;
import net.raphimc.viabedrock.protocol.model.ItemEntry;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemVersion;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.HolderSet;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.recipe.ItemDescriptor;
import net.raphimc.viabedrock.protocol.model.recipe.RecipeType;
import net.raphimc.viabedrock.protocol.model.recipe.ShapelessRecipe;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CookingRecipeBookTest {

    @Test
    void recipeDisplaysUseOwnedTagsBeforeConstructingMatchedDefinitions() throws ClassNotFoundException {
        Class.forName(StructuredDataKey.class.getName());
        final var components = new CompoundTag();
        components.put("item_tags", new ListTag<>(List.of(new StringTag("test:crafting"))));
        final var data = new CompoundTag();
        data.put("components", components);
        final var registry = new ItemRegistry(new ItemEntry[]{
            new ItemEntry("minecraft:apple", 257, false, ItemVersion.Legacy, null),
            new ItemEntry("test:collision", 257, true, ItemVersion.DataDriven, data)});
        final var selected = registry.definition("test:collision");
        final var items = mock(ItemRewriter.class);
        when(items.getItemRegistry()).thenReturn(registry);
        when(items.getItems()).thenReturn(registry.ids());
        when(items.createDefinitionItem(any(), eq(0), eq(1))).thenAnswer(call ->
                registry.createDefinitionItem(call.getArgument(0), 0, 1, (definition, auxiliary) -> null));
        when(items.javaItem(any(BedrockItem.class))).thenAnswer(call -> {
            final BedrockItem item = call.getArgument(0);
            return new StructuredItem(item.definition() == selected ? 1777 : 10000 + Math.abs(item.identifier()), 1);
        });
        final var user = mock(UserConnection.class);
        when(user.get(ItemRewriter.class)).thenReturn(items);
        when(user.get(BlockStateRewriter.class)).thenReturn(mock(BlockStateRewriter.class));
        final var tracker = new CraftingDataTracker(user);
        for (final var descriptor : List.of(new ItemDescriptor.ItemTagDescriptor("test:crafting"),
                new ItemDescriptor.MolangDescriptor("q.all_tags('test:crafting')", 13))) {
            tracker.updateCraftingDataList(List.of(recipe(1, "tagged", "furnace", List.of(descriptor), true)), true);
            final var displays = tracker.recipeBookDisplays(items);
            assertEquals(1, displays.size());
            assertArrayEquals(new int[]{1777}, displays.getFirst().ingredients().getFirst().ids());
        }
    }

    @Test
    void catalogUsesStationItemsUnlocksAndSingleInputRecipes() throws ClassNotFoundException {
        Class.forName(StructuredDataKey.class.getName());
        final UserConnection user = mock(UserConnection.class);
        final ItemRewriter items = mock(ItemRewriter.class);
        stubItems(items, Map.of(
                "minecraft:furnace", 11, "minecraft:blast_furnace", 12, "minecraft:smoker", 13,
                "minecraft:input", 2));
        when(items.javaItem(any(BedrockItem.class))).thenAnswer(call -> {
            final BedrockItem item = call.getArgument(0);
            return item.isEmpty() ? StructuredItem.empty() : new StructuredItem(item.identifier() + 100, item.amount());
        });
        final CraftingDataTracker tracker = new CraftingDataTracker(user);
        final var input = new ItemDescriptor.ItemNameDescriptor("minecraft:input", 0);
        final var locked = recipe(1, "locked", "furnace", List.of(input), false);
        tracker.updateCraftingDataList(List.of(
                recipe(2, "furnace", "furnace", List.of(input), true),
                recipe(3, "blast", "blast_furnace", List.of(input), true),
                recipe(4, "smoker", "smoker", List.of(input), true), locked,
                recipe(5, "multiple", "furnace", List.of(input, input), true),
                recipe(6, "unsupported", "campfire", List.of(input), true)), true);
        final var displays = tracker.recipeBookDisplays(items);
        assertEquals(List.of(111, 112, 113), displays.stream()
                .map(CraftingDataTracker.RecipeDisplay::craftingStationId).toList());
        assertEquals(List.of(6, 8, 9), displays.stream().map(display -> display.bookEntry().category()).toList());
        assertTrue(displays.stream().allMatch(display -> display.ingredients().size() == 1
                && display.ingredients().get(0).ids()[0] == 102));
        tracker.updateUnlockedRecipes(2, List.of(locked.recipe().getUniqueId()));
        assertEquals(4, tracker.recipeBookDisplays(items).size());
        tracker.updateUnlockedRecipes(3, List.of(locked.recipe().getUniqueId()));
        assertEquals(3, tracker.recipeBookDisplays(items).size());
    }

    @Test
    void alternativesKeepTheirOwnRecipeIdsAndUseTheJavaTabForTheTranslatedOutput() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var ids = new HashMap<String, Integer>();
        final var names = javaData("via_mappings.json").getAsJsonArray("items");
        for (int i = 0; i < names.size(); i++) {
            ids.put("minecraft:" + names.get(i).getAsString(), i);
        }
        final var book = new JavaRecipeBook();
        book.load(javaData("recipe_book.json"), ids);
        final var items = mock(ItemRewriter.class);
        stubItems(items, Map.of("minecraft:furnace", 11, "minecraft:crafting_table", 12,
                "minecraft:oak_log", 2, "minecraft:birch_log", 4, "minecraft:beef", 21,
                "minecraft:clay", 22, "minecraft:stone", 23, "minecraft:iron_ingot", 24, "minecraft:stick", 25));
        final var results = Map.of(3, "charcoal", 5, "cooked_beef", 6, "terracotta", 7, "iron_sword", 8, "stone_button",
                9, "oak_planks", 10, "birch_planks", 13, "oak_planks", 14, "crafting_table");
        when(items.itemIdentifier(any(BedrockItem.class))).thenAnswer(call -> {
            final BedrockItem item = call.getArgument(0);
            final int id = item.identifier();
            if (id == 13) {
                return "fixture:custom_planks";
            }
            return id == 6 ? "minecraft:hardened_clay" : "minecraft:" + results.get(id);
        });
        when(items.javaItem(any(BedrockItem.class))).thenAnswer(call -> {
            final BedrockItem item = call.getArgument(0);
            final int output = ids.getOrDefault("minecraft:" + results.get(item.identifier()), item.identifier());
            return new StructuredItem(output, item.amount());
        });
        final var tracker = new CraftingDataTracker(mock(UserConnection.class));
        tracker.updateCraftingDataList(List.of(
                alternative(91, "furnace", "oak_log", 3), alternative(92, "furnace", "birch_log", 3),
                alternative(93, "furnace", "beef", 5), alternative(94, "furnace", "clay", 6),
                alternative(95, "crafting_table", "iron_ingot", 7), alternative(96, "crafting_table", "stone", 8),
                alternative(97, "crafting_table", "oak_log", 9), alternative(98, "crafting_table", "birch_log", 10),
                alternative(99, "crafting_table", "oak_log", 13),
                alternative(100, "crafting_table", "oak_log", 14), alternative(101, "crafting_table", "birch_log", 14)), true);
        final var displays = tracker.recipeBookDisplays(items, book);
        assertEquals(List.of(91, 92, 93, 94, 95, 96, 97, 98, 99, 100, 101),
                displays.stream().map(display -> display.data().networkId()).toList());
        assertEquals(List.of(6, 6, 4, 5, 2, 1, 0, 0, 3, 3, 3),
                displays.stream().map(display -> display.bookEntry().category()).toList());
        assertNotNull(displays.get(0).bookEntry().group());
        assertEquals(displays.get(0).bookEntry().group(), displays.get(1).bookEntry().group());
        assertNotNull(displays.get(6).bookEntry().group());
        assertEquals(displays.get(6).bookEntry().group(), displays.get(7).bookEntry().group());
        assertNotEquals(displays.get(0).bookEntry().group(), displays.get(6).bookEntry().group());
        assertNull(displays.get(8).bookEntry().group());
        assertNotNull(displays.get(9).bookEntry().group());
        assertEquals(displays.get(9).bookEntry().group(), displays.get(10).bookEntry().group());
    }

    @Test
    void largeAlternativeListsStayReachableWithoutDroppingDisplayIds() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var items = mock(ItemRewriter.class);
        stubItems(items, Map.of("minecraft:crafting_table", 11, "minecraft:bundle", 2));
        when(items.javaItem(any(BedrockItem.class))).thenAnswer(call -> {
            final BedrockItem item = call.getArgument(0);
            return new StructuredItem(item.identifier() + 100, item.amount());
        });
        when(items.itemIdentifier(any(BedrockItem.class))).thenReturn("minecraft:orange_bundle");
        final var book = new JavaRecipeBook();
        book.load(JsonParser.parseString("""
                {"equipment":{"station":"crafting_table","id":2,"outputs":{"bundle_dye":["orange_bundle"]}}}
                """).getAsJsonObject(), Map.of("minecraft:orange_bundle", 103));
        final var tracker = new CraftingDataTracker(mock(UserConnection.class));
        final var variants = new ArrayList<CraftingDataStorage>();
        for (int id = 1; id <= 38; id++) {
            variants.add(alternative(id, "crafting_table", "bundle", 3));
        }
        tracker.updateCraftingDataList(variants, true);
        final var displays = tracker.recipeBookDisplays(items, book);
        assertEquals(variants, displays.stream().map(CraftingDataTracker.RecipeDisplay::data).toList());
        final var sizes = new HashMap<Integer, Integer>();
        for (final var display : displays) {
            sizes.merge(display.bookEntry().group(), 1, Integer::sum);
        }
        assertEquals(List.of(6, 32), sizes.values().stream().sorted().toList());
    }

    private static JsonObject javaData(final String name) throws Exception {
        try (var input = CookingRecipeBookTest.class.getResourceAsStream("/assets/viabedrock/data/java/" + name)) {
            return JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static CraftingDataStorage alternative(final int id, final String tag, final String input, final int output) {
        return new CraftingDataStorage(RecipeType.SHAPELESS, id, new ShapelessRecipe("fixture:" + id,
                UUID.randomUUID(), tag, 0, List.of(new ItemDescriptor.ItemNameDescriptor("minecraft:" + input, 0)),
                List.of(new BedrockItem(output))), true);
    }

    @Test
    void disablingRecipeUnlocksMakesLockedRecipesVisibleAndSelectableUntilReenabled() throws ClassNotFoundException {
        Class.forName(StructuredDataKey.class.getName());
        final var items = mock(ItemRewriter.class);
        stubItems(items, Map.of("minecraft:furnace", 11, "minecraft:input", 2));
        when(items.javaItem(any(BedrockItem.class))).thenAnswer(call -> {
            final BedrockItem item = call.getArgument(0);
            return item.isEmpty() ? StructuredItem.empty() : new StructuredItem(item.identifier() + 100, item.amount());
        });
        final UserConnection user = mock(UserConnection.class);
        final GameRulesStorage rules = mock(GameRulesStorage.class);
        when(user.get(GameRulesStorage.class)).thenReturn(rules);
        when(rules.getGameRule("recipesUnlock")).thenReturn(true);
        final var tracker = new CraftingDataTracker(user);
        final var original = recipe(1, "cook", "furnace",
                List.of(new ItemDescriptor.ItemNameDescriptor("minecraft:input", 0)), false);
        tracker.updateCraftingDataList(List.of(original), true);
        assertTrue(tracker.prepareJavaRecipeBook(items).isEmpty());

        when(rules.getGameRule("recipesUnlock")).thenReturn(false);
        final int id = tracker.prepareJavaRecipeBook(items).keySet().iterator().next();
        assertSame(original, tracker.getDisplayedRecipe(id));

        when(rules.getGameRule("recipesUnlock")).thenReturn(true);
        assertTrue(tracker.prepareJavaRecipeBook(items).isEmpty());
        assertNull(tracker.getDisplayedRecipe(id));
    }

    @Test
    void publishedBookRejectsRetiredIdsAndUnlockSnapshots() throws ClassNotFoundException {
        Class.forName(StructuredDataKey.class.getName());
        final var items = mock(ItemRewriter.class);
        stubItems(items, Map.of("minecraft:furnace", 11, "minecraft:input", 2));
        when(items.javaItem(any(BedrockItem.class))).thenAnswer(call -> {
            final BedrockItem item = call.getArgument(0);
            return item.isEmpty() ? StructuredItem.empty() : new StructuredItem(item.identifier() + 100, item.amount());
        });
        final var tracker = new CraftingDataTracker(mock(UserConnection.class));
        final var original = recipe(1, "cook", "furnace",
                List.of(new ItemDescriptor.ItemNameDescriptor("minecraft:input", 0)), false);
        tracker.updateCraftingDataList(List.of(original), true);
        tracker.updateUnlockedRecipes(2, List.of("cook"));
        final int oldId = tracker.prepareJavaRecipeBook(items).keySet().iterator().next();
        assertSame(original, tracker.getDisplayedRecipe(oldId));
        tracker.updateUnlockedRecipes(3, List.of("cook"));
        assertNull(tracker.getDisplayedRecipe(oldId));
        assertTrue(tracker.prepareJavaRecipeBook(items).isEmpty());
        tracker.updateUnlockedRecipes(2, List.of("cook"));
        assertEquals(oldId, tracker.prepareJavaRecipeBook(items).keySet().iterator().next());
        final var replacement = new CraftingDataStorage(RecipeType.SHAPELESS, 2,
                new ShapelessRecipe("cook", original.recipe().getRecipeId(), "furnace", 0,
                        List.of(new ItemDescriptor.ItemNameDescriptor("minecraft:input", 0)), List.of(new BedrockItem(4))), false);
        tracker.updateCraftingDataList(List.of(replacement), true);
        assertNull(tracker.getDisplayedRecipe(oldId));
        final int newId = tracker.prepareJavaRecipeBook(items).keySet().iterator().next();
        assertNotEquals(oldId, newId);
        assertNull(tracker.getDisplayedRecipe(oldId));
        assertSame(replacement, tracker.getDisplayedRecipe(newId));
        tracker.updateUnlockedRecipes(0, List.of());
        assertSame(replacement, tracker.getDisplayedRecipe(newId));
        tracker.updateCraftingDataList(List.of(), true);
        assertNull(tracker.getDisplayedRecipe(newId));
    }

    @Test
    void furnaceDisplayHasTheTargetCodecFieldOrderForTypedAndDirectConnections() throws ClassNotFoundException {
        Class.forName(StructuredDataKey.class.getName());
        final var packet = new PacketWrapperImpl(0, null, null);
        final var output = new StructuredItem(320, 2, new StructuredDataContainer());
        final var display = new CraftingDataTracker.RecipeDisplay(null, 0, 0,
                List.of(HolderSet.of(new int[]{319})), output,
                CraftingDataTracker.RecipeBookStation.SMOKER, 321, CraftingDataTracker.RecipeBookStation.SMOKER.fallback());
        // Use deliberately non-default registry IDs so the codec cannot assume slot display order.
        final var slotDisplayIds = Map.of("minecraft:item", 93,
                "minecraft:any_fuel", 92, "minecraft:item_stack", 94);
        CraftingDataTracker.writeRecipeDisplay(packet, display, slotDisplayIds::get);
        packet.resetReader();
        assertEquals(2, packet.passthrough(Types.VAR_INT)); // furnace recipe display
        assertEquals(93, packet.passthrough(Types.VAR_INT)); // input slot display
        assertEquals(319, packet.passthrough(Types.VAR_INT));
        assertEquals(92, packet.passthrough(Types.VAR_INT)); // any fuel, no payload
        assertEquals(94, packet.passthrough(Types.VAR_INT));
        assertSame(output, packet.passthrough(VersionedTypes.V26_4.itemTemplate));
        assertEquals(93, packet.passthrough(Types.VAR_INT));
        assertEquals(321, packet.passthrough(Types.VAR_INT));
        assertEquals(0, packet.passthrough(Types.VAR_INT)); // no timing in Bedrock CraftingData
        assertEquals(0F, packet.passthrough(Types.FLOAT));
        final var buffer = Unpooled.buffer();
        try {
            packet.writeToBuffer(buffer);
            assertEquals(0, Types.VAR_INT.readPrimitive(buffer));
            assertEquals(2, Types.VAR_INT.readPrimitive(buffer));
            assertEquals(93, Types.VAR_INT.readPrimitive(buffer));
            assertEquals(319, Types.VAR_INT.readPrimitive(buffer));
            assertEquals(92, Types.VAR_INT.readPrimitive(buffer));
            assertEquals(94, Types.VAR_INT.readPrimitive(buffer));
            final var decoded = VersionedTypes.V26_4.itemTemplate.read(buffer);
            assertEquals(output.identifier(), decoded.identifier());
            assertEquals(output.amount(), decoded.amount());
            assertEquals(93, Types.VAR_INT.readPrimitive(buffer));
            assertEquals(321, Types.VAR_INT.readPrimitive(buffer));
            assertEquals(0, Types.VAR_INT.readPrimitive(buffer));
            assertEquals(0F, Types.FLOAT.readPrimitive(buffer));
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    private static CraftingDataStorage recipe(final int networkId, final String name, final String tag,
            final List<ItemDescriptor> inputs, final boolean unlocked) {
        return new CraftingDataStorage(RecipeType.SHAPELESS, networkId,
                new ShapelessRecipe(name, UUID.randomUUID(), tag, 0, inputs, List.of(new BedrockItem(3))), unlocked);
    }

    private static void stubItems(final ItemRewriter items, final Map<String, Integer> ids) {
        final var registry = new ItemRegistry(ids.entrySet().stream()
                .map(entry -> new ItemEntry(entry.getKey(), entry.getValue(), false, ItemVersion.Legacy, null))
                .toArray(ItemEntry[]::new));
        when(items.getItemRegistry()).thenReturn(registry);
        when(items.getItems()).thenReturn(registry.ids());
    }

}
