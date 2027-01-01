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

import com.google.common.collect.HashBiMap;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import net.raphimc.viabedrock.ItemFixtures;
import net.raphimc.viabedrock.api.chunk.blockstate.BlockItemDescriptor;
import net.raphimc.viabedrock.api.model.BedrockBlockState;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemVersion;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.ItemEntry;
import net.raphimc.viabedrock.protocol.model.ItemRegistry;
import net.raphimc.viabedrock.protocol.model.recipe.ItemDescriptor;
import net.raphimc.viabedrock.protocol.model.recipe.ItemDescriptorType;
import net.raphimc.viabedrock.protocol.model.recipe.RecipeType;
import net.raphimc.viabedrock.protocol.model.recipe.RecipeOutputKey;
import net.raphimc.viabedrock.protocol.model.recipe.ShapedRecipe;
import net.raphimc.viabedrock.protocol.model.recipe.ShapelessRecipe;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.types.item.BedrockItemType;
import net.raphimc.viabedrock.protocol.types.item.NetworkItemStackDescriptorType;
import net.raphimc.viabedrock.protocol.types.item.NetworkItemStackFixtures;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CraftingDataTrackerTest {

    private static BedrockBlockState blockState(final String identifier, final String axis) {
        final var tag = new CompoundTag();
        tag.putString("name", identifier);
        final var properties = new CompoundTag();
        properties.putString("pillar_axis", axis);
        tag.put("states", properties);
        return BedrockBlockState.fromNbt(tag);
    }

    @Test
    void wireMetadataResolvesToCanonicalBlockRecipeIdentity() throws Exception {
        // PoF's aux-8 ingredient and canonical aux-0 inventory state resolve to the same native Block.
        final int itemId = -819;
        final var user = Mockito.mock(UserConnection.class);
        final var rewriter = Mockito.mock(ItemRewriter.class, Mockito.CALLS_REAL_METHODS);
        final var blocks = Mockito.mock(BlockStateRewriter.class);
        final String identifier = "minecraft:stripped_oak_wood";
        final var registry = new ItemRegistry(new ItemEntry[]{new ItemEntry(identifier, itemId, false, ItemVersion.Legacy, null)});
        ItemFixtures.installRegistryWithIds(rewriter, registry);
        final var defaultBlock = blockState(identifier, "y");
        final var variantBlock = blockState(identifier, "x");
        Mockito.when(blocks.blockState(123)).thenReturn(defaultBlock);
        Mockito.when(blocks.blockState(124)).thenReturn(variantBlock);
        Mockito.when(blocks.blockItemNumericId(123)).thenReturn(itemId & 0xFFFF);
        Mockito.when(blocks.blockItemNumericId(124)).thenReturn(itemId & 0xFFFF);
        Mockito.when(blocks.registeredRuntimeId(defaultBlock)).thenReturn(123);
        Mockito.when(blocks.registeredRuntimeId(variantBlock)).thenReturn(124);
        Mockito.doReturn(user).when(rewriter).user();
        Mockito.when(user.get(ItemRewriter.class)).thenReturn(rewriter);
        Mockito.when(user.get(BlockStateRewriter.class)).thenReturn(blocks);
        Mockito.when(blocks.blockItemState(Mockito.eq(identifier), Mockito.anyShort()))
                .thenAnswer(call -> (short) call.getArgument(1) == 1 ? variantBlock : defaultBlock);
        Mockito.when(blocks.blockItemRecipeDescriptor(123)).thenReturn(
                new BlockItemDescriptor(1074, (short) 0));
        Mockito.when(blocks.blockItemRecipeDescriptor(124)).thenReturn(
                new BlockItemDescriptor(1074, (short) 1));
        Mockito.when(blocks.blockItemRecipeDescriptor(Mockito.eq(identifier), Mockito.anyShort())).thenReturn(
                new BlockItemDescriptor(1074, (short) 0));
        assertEquals(new RecipeOutputKey(registry.definition(itemId), (short) 8),
                rewriter.recipeOutputKey(new BedrockItem(itemId, (short) 8, (byte) 1)));
        assertEquals(new RecipeOutputKey(registry.definition(itemId), (short) 0),
                rewriter.recipeOutputRegistrationKey(new BedrockItem(itemId, (short) 8, (byte) 1)));
        assertEquals(new RecipeOutputKey(registry.definition(itemId), Short.MAX_VALUE),
                rewriter.recipeOutputRegistrationKey(new BedrockItem(itemId, Short.MAX_VALUE, (byte) 1)));
        final var ingredient = new ItemDescriptor.ItemNameDescriptor("minecraft:stripped_oak_wood", 8);
        for (final var codec : List.of(new BedrockItemType(0, false, rewriter),
                new NetworkItemStackDescriptorType(0, true, rewriter))) {
            for (final int auxiliary : new int[]{0, 8}) {
                final BedrockItem decoded = NetworkItemStackFixtures.decode(codec, itemId, 1, auxiliary, 123);
                assertEquals(0, decoded.data());
                assertEquals(123, decoded.blockRuntimeId());
                final BedrockItem[] grid = BedrockItem.emptyArray(4);
                grid[2] = decoded;
                assertArrayEquals(new int[]{0, 0, 1, 0}, CraftingDataTracker.matchShapeless(
                        List.of(ingredient), grid, (ingredientIndex, descriptor, item) -> descriptor.matchesItem(user, item)));
                decoded.setBlockRuntimeId(124);
                assertNull(CraftingDataTracker.matchShapeless(List.of(ingredient), grid,
                        (ingredientIndex, descriptor, item) -> descriptor.matchesItem(user, item)));
            }
        }
    }

    @Test
    void overlappingShapelessDescriptorsFindValidAssignment() {
        final BedrockItem[] grid = BedrockItem.emptyArray(9);
        grid[0] = new BedrockItem(1, (short) 0, (byte) 2);
        grid[1] = new BedrockItem(2);
        final int[] amounts = CraftingDataTracker.matchShapeless(
                List.of(new TestDescriptor(0, 1), new TestDescriptor(1, 2)),
                grid, (ingredientIndex, descriptor, item) -> descriptor.matchesItem(null, item)
                        && item.amount() >= descriptor.amount());
        assertArrayEquals(new int[] {2, 1, 0, 0, 0, 0, 0, 0, 0}, amounts);
    }

    @Test
    void shapedMatchKeepsTheIngredientCountAtTheMirroredSlot() {
        final BedrockItem[] grid = BedrockItem.emptyArray(9);
        grid[3] = new BedrockItem(2);
        grid[4] = new BedrockItem(1, (short) 0, (byte) 3);
        final ShapedRecipe recipe = new ShapedRecipe(
                "test", UUID.randomUUID(), "crafting_table", 0,
                new ItemDescriptor[][] {{new TestDescriptor(1, 3), new TestDescriptor(2, 1)}},
                List.of(new BedrockItem(3)), true);
        final int[] amounts = CraftingDataTracker.matchShaped(
                recipe, grid, (ingredientIndex, descriptor, item) -> descriptor.matchesItem(null, item)
                        && item.amount() >= descriptor.amount());
        assertArrayEquals(new int[] {0, 0, 0, 1, 3, 0, 0, 0, 0}, amounts);
    }

    @Test
    void playerGridMatchesShiftedTwoByTwoRecipeButRejectsThreeWideRecipe() {
        final BedrockItem[] grid = BedrockItem.emptyArray(4);
        grid[2] = new BedrockItem(1);
        grid[3] = new BedrockItem(2);
        final ShapedRecipe twoWide = new ShapedRecipe(
                "two-wide", UUID.randomUUID(), "crafting_table", 0,
                new ItemDescriptor[][] {{new TestDescriptor(1, 1), new TestDescriptor(2, 1)}},
                List.of(new BedrockItem(3)), false);
        assertArrayEquals(new int[] {0, 0, 1, 1}, CraftingDataTracker.matchShaped(
                twoWide, grid, 2, (ingredientIndex, descriptor, item) -> descriptor.matchesItem(null, item)));

        final ShapedRecipe threeWide = new ShapedRecipe(
                "three-wide", UUID.randomUUID(), "crafting_table", 0,
                new ItemDescriptor[][] {{new TestDescriptor(1, 1), new TestDescriptor(2, 1),
                        new TestDescriptor(1, 1)}}, List.of(new BedrockItem(3)), false);
        assertNull(CraftingDataTracker.matchShaped(
                threeWide, grid, 2, (ingredientIndex, descriptor, item) -> descriptor.matchesItem(null, item)));
    }

    @Test
    void extraItemsRejectRecipe() {
        final BedrockItem[] grid = BedrockItem.emptyArray(9);
        grid[0] = new BedrockItem(1);
        grid[1] = new BedrockItem(2);
        assertNull(CraftingDataTracker.matchShapeless(
                List.of(new TestDescriptor(1, 1)), grid,
                (ingredientIndex, descriptor, item) -> descriptor.matchesItem(null, item)));
    }

    @Test
    void recipeDisplayIdsSurviveCatalogUpdatesWithoutReusingRemovedIds() {
        final CraftingDataTracker tracker = new CraftingDataTracker(user());
        final UUID recipeId = UUID.randomUUID();
        final CraftingDataStorage first = recipe("first", recipeId, 10, false);
        final CraftingDataStorage updated = recipe("first", recipeId, 20, false);
        final CraftingDataStorage replacement = recipe("second", UUID.randomUUID(), 10, false);

        final int firstId = tracker.displayIdFor(first);
        assertEquals(firstId, tracker.displayIdFor(first));
        assertNotEquals(firstId, tracker.displayIdFor(updated));
        assertNotEquals(firstId, tracker.displayIdFor(replacement));
    }

    @Test
    void recipeDisplayIdentityIncludesTheCookingStation() {
        final CraftingDataTracker tracker = new CraftingDataTracker(user());
        final UUID id = UUID.randomUUID();
        final var furnace = new CraftingDataStorage(RecipeType.SHAPELESS, 7,
                new ShapelessRecipe("cooking", id, "furnace", 0,
                        List.of(new ItemDescriptor.ItemNameDescriptor("test:input", 0)), List.of(new BedrockItem(2))), true);
        final var smoker = new CraftingDataStorage(RecipeType.SHAPELESS, 8,
                new ShapelessRecipe("cooking", id, "smoker", 0,
                        List.of(new ItemDescriptor.ItemNameDescriptor("test:input", 0)), List.of(new BedrockItem(2))), true);
        assertNotEquals(tracker.displayIdFor(furnace), tracker.displayIdFor(smoker));
        assertNotEquals(tracker.displayIdFor(furnace), tracker.displayIdFor(
                new CraftingDataStorage(furnace.type(), 9, furnace.recipe(), true)));
    }

    @Test
    void recipeToastListsEachDistinctResultOnceInUnlockOrder() {
        final List<CraftingDataStorage> recipes = List.of(
                toastRecipe(1, "planks", "crafting_table", new BedrockItem(5, (short) 1, (byte) 4)),
                toastRecipe(2, "planks_alt", "crafting_table", new BedrockItem(5, (short) 1, (byte) 4)),
                toastRecipe(3, "planks_other", "crafting_table", new BedrockItem(5, (short) 2, (byte) 4)),
                toastRecipe(4, "cooked", "furnace", new BedrockItem(9)),
                toastRecipe(5, "stick", "crafting_table", new BedrockItem(280)));

        final CraftingDataTracker tracker = new CraftingDataTracker(user());
        tracker.updateCraftingDataList(recipes, true);
        final var toasts = tracker.recipeToasts(2,
                List.of("stick", "cooked", "planks", "unknown", "stick", "planks_alt", "planks_other"), false, true, true);
        assertEquals(List.of(5, 4, 1, 3), toasts.keySet().stream().map(CraftingDataStorage::networkId).toList());
        final var entries = toasts.values();
        assertEquals(List.of(280, 9, 5, 5), entries.stream().map(BedrockItem::identifier).toList());
        assertEquals(List.of((short) 0, (short) 0, (short) 1, (short) 2), entries.stream().map(BedrockItem::data).toList());
    }

    @Test
    void craftingResultsTakePrecedenceAndCookingStationsUseFurnaceFirst() {
        final CraftingDataTracker tracker = new CraftingDataTracker(user());
        tracker.updateCraftingDataList(List.of(
                toastRecipe(1, "shared", "smoker", new BedrockItem(2)),
                toastRecipe(2, "shared", "crafting_table", new BedrockItem(3)),
                toastRecipe(3, "metal", "blast_furnace", new BedrockItem(4)),
                toastRecipe(4, "metal", "furnace", new BedrockItem(4)),
                toastRecipe(5, "food", "smoker", new BedrockItem(5)),
                toastRecipe(6, "ore", "blast_furnace", new BedrockItem(6)),
                toastRecipe(7, "excluded", "campfire", new BedrockItem(7))), true);
        final var toasts = tracker.recipeToasts(2, List.of("shared", "metal", "food", "ore", "excluded"), false, true, true);
        assertEquals(List.of("crafting_table", "furnace", "smoker", "blast_furnace"),
                toasts.keySet().stream().map(data -> data.recipe().getRecipeTag()).toList());
    }

    private static CraftingDataStorage toastRecipe(final int networkId, final String id, final String tag,
                                                    final BedrockItem result) {
        return new CraftingDataStorage(RecipeType.SHAPELESS, networkId, new ShapelessRecipe(id, UUID.randomUUID(), tag, 0,
                List.of(new ItemDescriptor.ItemNameDescriptor("test:input", 0)), List.of(result)), false);
    }

    @Test
    void onlyNewlyUnlockedRecipesOutsideCreativeWithBothRulesRaiseToasts() {
        final CraftingDataTracker tracker = new CraftingDataTracker(user());
        tracker.updateCraftingDataList(List.of(recipe("a", UUID.randomUUID(), 1, false)), true);
        final List<String> ids = List.of("a");
        assertFalse(tracker.recipeToasts(2, ids, false, true, true).isEmpty());
        assertTrue(tracker.recipeToasts(1, ids, false, true, true).isEmpty());
        assertTrue(tracker.recipeToasts(2, ids, true, true, true).isEmpty());
        assertTrue(tracker.recipeToasts(2, ids, false, false, true).isEmpty());
        assertTrue(tracker.recipeToasts(2, ids, false, true, false).isEmpty());
    }

    @Test
    void stationOnlyRecipeCannotGrantLaterCraftingRecipesWithTheSameName() {
        final CraftingDataTracker tracker = new CraftingDataTracker(user());
        final CraftingDataStorage station = toastRecipe(6, "cut", "stonecutter", new BedrockItem(2));
        final CraftingDataStorage table = recipe("cut", UUID.randomUUID(), 2, false);
        tracker.updateCraftingDataList(List.of(station), true);
        tracker.updateUnlockedRecipes(1, List.of("cut"));
        tracker.updateCraftingDataList(List.of(table), false);
        assertFalse(tracker.isRecipeUnlocked(table));
        tracker.updateUnlockedRecipes(2, List.of("cut"));
        assertTrue(tracker.isRecipeUnlocked(table));
    }

    @Test
    void unknownUnlockDoesNotGrantRecipesRegisteredLater() {
        final CraftingDataTracker tracker = new CraftingDataTracker(user());
        final CraftingDataStorage known = recipe("known", UUID.randomUUID(), 1, false);
        final CraftingDataStorage later = recipe("later", UUID.randomUUID(), 2, false);
        tracker.updateCraftingDataList(List.of(known), true);
        tracker.updateUnlockedRecipes(1, List.of("later", "known"));
        tracker.updateCraftingDataList(List.of(later), false);
        assertTrue(tracker.isRecipeUnlocked(known));
        assertFalse(tracker.isRecipeUnlocked(later));

        tracker.updateUnlockedRecipes(2, List.of("later"));
        assertTrue(tracker.isRecipeUnlocked(later));
    }

    @Test
    void initialRecipeBatchesAccumulateUntilExplicitlyRemoved() {
        final CraftingDataTracker tracker = new CraftingDataTracker(user());
        final CraftingDataStorage first = recipe("first", UUID.randomUUID(), 1, false);
        final CraftingDataStorage second = recipe("second", UUID.randomUUID(), 2, false);
        tracker.updateCraftingDataList(List.of(first, second), true);
        tracker.updateUnlockedRecipes(1, List.of("first"));
        tracker.updateUnlockedRecipes(1, List.of("second"));
        tracker.updateUnlockedRecipes(1, List.of());
        assertTrue(tracker.isRecipeUnlocked(first));
        assertTrue(tracker.isRecipeUnlocked(second));

        tracker.updateUnlockedRecipes(3, List.of("second"));
        assertTrue(tracker.isRecipeUnlocked(first));
        assertFalse(tracker.isRecipeUnlocked(second));
        tracker.updateUnlockedRecipes(4, List.of());
        assertFalse(tracker.isRecipeUnlocked(first));
    }

    @Test
    void unlockUpdatesAddRemoveAndClearRecipeAvailability() {
        final CraftingDataTracker tracker = new CraftingDataTracker(user());
        final CraftingDataStorage locked = recipe("locked", UUID.randomUUID(), 1, false);
        final CraftingDataStorage automatic = recipe("automatic", UUID.randomUUID(), 2, true);
        tracker.updateCraftingDataList(List.of(locked, automatic), true);
        assertFalse(tracker.isRecipeUnlocked(locked));
        assertTrue(tracker.isRecipeUnlocked(automatic));

        tracker.updateUnlockedRecipes(2, List.of("locked"));
        assertTrue(tracker.isRecipeUnlocked(locked));
        tracker.updateUnlockedRecipes(3, List.of("locked"));
        assertFalse(tracker.isRecipeUnlocked(locked));
        tracker.updateUnlockedRecipes(1, List.of("locked"));
        assertTrue(tracker.isRecipeUnlocked(locked));
        tracker.updateUnlockedRecipes(4, List.of());
        assertFalse(tracker.isRecipeUnlocked(locked));
    }

    @Test
    void nativeCatalogKeepsUndisplayedRecipesAndRejectsStaleOrForeignOwnership() {
        final var tracker = new CraftingDataTracker(user());
        final var locked = recipe("locked", UUID.randomUUID(), 1, false);
        final var automatic = recipe("automatic", UUID.randomUUID(), 2, true);
        tracker.updateCraftingDataList(List.of(locked, automatic), true);
        final var catalog = tracker.recipeCatalog(data -> true);
        final int lockedId = catalog.entries().get(0).id();
        final int automaticId = catalog.entries().get(1).id();
        assertTrue(catalog.current(tracker));
        assertFalse(catalog.current(new CraftingDataTracker(user())));
        assertNull(tracker.getDisplayedRecipe(automaticId));
        assertSame(automatic, catalog.recipe(automaticId));
        assertNull(catalog.recipe(lockedId));
        assertNull(catalog.recipe(-1));
        assertThrows(UnsupportedOperationException.class, () -> catalog.entries().clear());

        tracker.updateUnlockedRecipes(2, List.of(locked.recipe().getUniqueId()));
        assertFalse(catalog.current(tracker));
        assertNull(catalog.recipe(automaticId));
        final var unlocked = tracker.recipeCatalog(data -> true);
        assertSame(locked, unlocked.recipe(lockedId));
        assertSame(automatic, unlocked.recipe(automaticId));
        tracker.updateUnlockedRecipes(0, List.of());
        assertTrue(unlocked.current(tracker));
        tracker.updateUnlockedRecipes(3, List.of(locked.recipe().getUniqueId()));
        assertNull(unlocked.recipe(lockedId));
        assertNull(tracker.recipeCatalog(data -> true).recipe(lockedId));
    }

    @Test
    void nativeCatalogRefreshKeepsIdentitiesButNeverRetargetsAnOlderSnapshot() {
        final var tracker = new CraftingDataTracker(user());
        final UUID id = UUID.randomUUID();
        final var original = recipe("first", id, 1, true);
        final var replaced = recipe("first", id, 2, true);
        tracker.updateCraftingDataList(List.of(original), true);
        final var catalog = tracker.recipeCatalog(data -> true);
        final int identity = catalog.entries().getFirst().id();
        tracker.updateCraftingDataList(List.of(replaced), true);
        final var refreshed = tracker.recipeCatalog(data -> true);
        assertNotEquals(identity, refreshed.entries().getFirst().id());
        assertNull(catalog.recipe(identity));
        assertSame(replaced, refreshed.recipe(refreshed.entries().getFirst().id()));
        tracker.updateCraftingDataList(List.of(), true);
        assertNull(refreshed.recipe(identity));
        final var newRecipe = recipe("new", UUID.randomUUID(), 1, true);
        tracker.updateCraftingDataList(List.of(newRecipe), false);
        assertNotEquals(identity, tracker.recipeCatalog(data -> true).entries().getFirst().id());
    }

    @Test
    void nativeRegistrationKeepsFirstStationIdentityBeforeControllerFiltering() {
        final var tracker = new CraftingDataTracker(user());
        final var first = recipe("duplicate", UUID.randomUUID(), 1, false);
        final var duplicate = recipe("duplicate", UUID.randomUUID(), 2, true);
        final var sameDisplayIdentity = recipe("duplicate", first.recipe().getRecipeId(), 3, true);
        final var otherStation = new CraftingDataStorage(RecipeType.SHAPELESS, 4,
                new ShapelessRecipe(first.recipe().getUniqueId(), first.recipe().getRecipeId(), "furnace", 0,
                        List.of(new ItemDescriptor.ItemNameDescriptor("test:input", 0)), List.of(new BedrockItem(3))), true);
        tracker.updateCraftingDataList(List.of(first, duplicate, sameDisplayIdentity, otherStation), true);

        assertEquals(List.of(first, otherStation), tracker.getCraftingDataList());
        final var catalog = tracker.recipeCatalog(data -> true);
        assertEquals(2, catalog.entries().size());
        final int identity = catalog.entries().getFirst().id();
        assertSame(first, catalog.entries().getFirst().data());
        assertNull(catalog.recipe(identity));
        assertSame(otherStation, catalog.recipe(catalog.entries().getLast().id()));
        // A controller cannot select a later duplicate simply because it does not
        // support the first entry, or because the duplicate is always unlocked.
        assertTrue(tracker.recipeCatalog(data -> data == duplicate).entries().isEmpty());
        tracker.updateUnlockedRecipes(2, List.of(first.recipe().getUniqueId()));
        assertFalse(catalog.current(tracker));
        assertSame(first, tracker.recipeCatalog(data -> true).recipe(identity));

        tracker.updateCraftingDataList(List.of(duplicate), false);
        assertSame(first, tracker.recipeCatalog(data -> true).recipe(identity));
        tracker.updateCraftingDataList(List.of(sameDisplayIdentity), true);
        assertNull(tracker.recipeCatalog(data -> true).recipe(identity));
        assertSame(sameDisplayIdentity, tracker.recipeCatalog(data -> true).recipe(tracker.displayIdFor(sameDisplayIdentity)));
    }

    @Test
    void registrationRejectsConflictsWithoutReservingEitherUnusedKey() {
        final var tracker = new CraftingDataTracker(user());
        final var first = recipe("first", UUID.randomUUID(), 1, true);
        final var conflictingName = recipe("first", UUID.randomUUID(), 2, true);
        final var afterRejectedName = recipe("second", UUID.randomUUID(), 2, true);
        final var conflictingNetworkId = new CraftingDataStorage(RecipeType.SHAPELESS, 1,
                new ShapelessRecipe("third", UUID.randomUUID(), "furnace", 0,
                        List.of(new ItemDescriptor.ItemNameDescriptor("test:input", 0)), List.of(new BedrockItem(3))), true);
        final var afterRejectedNetworkId = new CraftingDataStorage(RecipeType.SHAPELESS, Integer.MIN_VALUE,
                conflictingNetworkId.recipe(), true);
        final var zero = recipe("zero", UUID.randomUUID(), 0, true);
        final var afterZero = recipe("zero", UUID.randomUUID(), -1, true);
        tracker.updateCraftingDataList(List.of(first, conflictingName, afterRejectedName,
                conflictingNetworkId, afterRejectedNetworkId, zero, afterZero), true);
        assertEquals(List.of(first, afterRejectedName, afterRejectedNetworkId, afterZero), tracker.getCraftingDataList());
        assertThrows(UnsupportedOperationException.class, () -> tracker.getCraftingDataList().clear());

        final var replacement = recipe("replacement", UUID.randomUUID(), 2, true);
        tracker.updateCraftingDataList(List.of(replacement), false);
        assertEquals(4, tracker.getCraftingDataList().size());
        tracker.updateCraftingDataList(List.of(replacement), true);
        assertEquals(List.of(replacement), tracker.getCraftingDataList());
        tracker.updateCraftingDataList(List.of(afterRejectedName), false);
        assertEquals(List.of(replacement), tracker.getCraftingDataList());
    }

    @Test
    void javaIngredientResolvesNamesThatSpellTheirAuxiliaryValue() throws Exception {
        // BDS 1.26.60 sends stonecutter_cobblestone_from_stone with the input name "minecraft:stone:0".
        final var rewriter = Mockito.mock(ItemRewriter.class, Mockito.CALLS_REAL_METHODS);
        final var registry = new ItemRegistry(new ItemEntry[]{new ItemEntry("minecraft:stone", 1, false, ItemVersion.Legacy, null)});
        ItemFixtures.installRegistryWithIds(rewriter, registry);
        Mockito.doAnswer(call -> new StructuredItem(100 + ((BedrockItem) call.getArgument(0)).identifier(), 1,
                new StructuredDataContainer())).when(rewriter).javaItem(Mockito.any(BedrockItem.class));

        for (final var name : List.of("minecraft:stone", "minecraft:stone:0")) {
            assertArrayEquals(new int[]{101}, CraftingDataTracker.javaIngredient(rewriter,
                    new ItemDescriptor.ItemNameDescriptor(name, 0)).ids(), name);
        }
        assertNull(CraftingDataTracker.javaIngredient(rewriter, new ItemDescriptor.ItemNameDescriptor("minecraft:missing:0", 0)));
    }

    @Test
    void recipeDisplayUsesDefaultMetadataForWildcardIngredients() {
        assertEquals(0, CraftingDataTracker.javaDisplayAuxValue(-1));
        assertEquals(0, CraftingDataTracker.javaDisplayAuxValue(Short.MAX_VALUE));
        assertEquals(7, CraftingDataTracker.javaDisplayAuxValue(7));
    }

    @Test
    void nativeCatalogDimensionsRemainSeparateFromJavaGridEligibility() {
        final var user = Mockito.mock(UserConnection.class);
        final var rewriter = Mockito.mock(ItemRewriter.class);
        final var names = HashBiMap.<String, Integer>create();
        names.put("minecraft:crafting_table", 100);
        Mockito.when(rewriter.getItems()).thenReturn(names);
        final var javaItem = Mockito.mock(Item.class);
        Mockito.when(javaItem.identifier()).thenReturn(1);
        Mockito.when(rewriter.javaItem(Mockito.any(BedrockItem.class))).thenReturn(javaItem);
        final var tracker = new CraftingDataTracker(user);
        final int[][] dimensions = {{0, Integer.MAX_VALUE}, {Integer.MAX_VALUE, 0}, {4, 4}, {1, 1}};
        final var recipes = new ArrayList<CraftingDataStorage>();
        for (int index = 0; index < dimensions.length; index++) {
            final int width = dimensions[index][0];
            final int height = dimensions[index][1];
            final var ingredients = Collections.<ItemDescriptor>nCopies(
                    Math.toIntExact((long) width * height), new ItemDescriptor.InvalidDescriptor());
            final var shaped = new ShapedRecipe("dimension:" + index, UUID.randomUUID(),
                    "crafting_table", 0, width, height, ingredients, List.of(new BedrockItem(20)), false);
            recipes.add(new CraftingDataStorage(RecipeType.SHAPED, index + 1, shaped, true));
            if (width != 1 || height != 1) {
                assertNull(CraftingDataTracker.matchShaped(shaped, BedrockItem.emptyArray(9),
                        (ingredientIndex, descriptor, item) -> {
                            throw new AssertionError("Ineligible Java grid attempted matching");
                        }));
            }
        }
        tracker.updateCraftingDataList(recipes, true);
        assertEquals(dimensions.length, tracker.recipeCatalog(recipe -> true).entries().size());
        final var displays = tracker.recipeBookDisplays(rewriter);
        assertEquals(1, displays.size());
        assertSame(recipes.getLast(), displays.getFirst().data());
    }

    private static CraftingDataStorage recipe(final String name, final UUID id,
            final int networkId, final boolean alwaysUnlocked) {
        return new CraftingDataStorage(RecipeType.SHAPELESS, networkId,
                new ShapelessRecipe(name, id, "crafting_table", 0,
                        List.of(new ItemDescriptor.ItemNameDescriptor("test:input", 0)), List.of(new BedrockItem(2))),
                alwaysUnlocked);
    }

    private static UserConnection user() {
        return (UserConnection) Proxy.newProxyInstance(
                UserConnection.class.getClassLoader(), new Class<?>[] {UserConnection.class},
                (proxy, method, args) -> null);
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
