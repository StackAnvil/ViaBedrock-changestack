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
package net.raphimc.viabedrock.protocol.rewriter;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import net.raphimc.viabedrock.ComponentFixtures;
import net.raphimc.viabedrock.ItemFixtures;
import net.raphimc.viabedrock.api.model.container.NativeRecipeCounter;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.GameType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemVersion;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.CreativeCatalog;
import net.raphimc.viabedrock.protocol.model.CreativeInventoryModel;
import net.raphimc.viabedrock.protocol.model.ItemEntry;
import net.raphimc.viabedrock.protocol.model.ItemRegistry;
import net.raphimc.viabedrock.protocol.model.PlayerRecipeContext;
import net.raphimc.viabedrock.protocol.model.recipe.ItemDescriptor;
import net.raphimc.viabedrock.protocol.model.recipe.ItemRecipeKey;
import net.raphimc.viabedrock.protocol.model.recipe.Recipe;
import net.raphimc.viabedrock.protocol.model.recipe.RecipeType;
import net.raphimc.viabedrock.protocol.model.recipe.ShapedRecipe;
import net.raphimc.viabedrock.protocol.model.recipe.ShapelessRecipe;
import net.raphimc.viabedrock.protocol.storage.CraftingDataStorage;
import net.raphimc.viabedrock.protocol.storage.CraftingDataTracker;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PreparedPlayerRecipeTest {

    private static final int BASE = 31000;
    private static final int CENTER = 1;
    private static final int AROUND = 2;
    private static final int LEGACY = 3;
    private static final int RING = 4;
    private static final int PLANK_A = 9;
    private static final int PLANK_B = 10;

    @Test
    void preparedAvailabilityAndCountsMatchTheReferenceCounterForEveryOutput() throws Exception {
        final Set<Integer> states = new TreeSet<>();
        for (final boolean workbench : List.of(false, true)) {
            final var context = fixture(workbench);
            final var tracker = context.items().user().get(CraftingDataTracker.class);
            states.addAll(compare(context, tracker));
            // Moving part of a split stack changes every count that reads it in the next preparation.
            context.inventory().getInventoryContainer().setItem(20, BedrockItem.empty());
            context.inventory().getInventoryContainer().setItem(2, item(PLANK_A, 0, 3));
            context.inventory().getInventoryContainer().setItem(30, BedrockItem.empty());
            states.addAll(compare(context, tracker));
        }
        // The fixture reaches craftable, partial and unavailable rows.
        assertEquals(Set.of(0, 1, 2, 3), states);
    }

    @Test
    void secondOpeningReusesCatalogPopulationAndSourceCounts() throws Exception {
        final var context = fixture(true);
        final var items = context.items();
        final var tracker = items.user().get(CraftingDataTracker.class);
        final var entries = new ArrayList<CreativeCatalog.Entry>();
        for (final int output : List.of(AROUND, 5, 6, 7, 8)) {
            entries.add(new CreativeCatalog.Entry(entries.size() + 1, 0, item(output, 0, 1), javaItem(), false, false));
        }
        final var catalog = new CreativeCatalog(List.of(new CreativeCatalog.Group(1, "g", item(AROUND, 0, 1), javaItem())),
                entries, items.getItemRegistry());
        final var field = ItemRewriter.class.getDeclaredField("creativeCatalog");
        field.setAccessible(true);
        field.set(items, catalog);

        final var first = items.creativeInventoryModel((view, output) -> 1);
        first.settle(6, false, false);
        verify(items, atLeastOnce()).matchesStackIdentity(any(), any());
        final int availability = tracker.playerRecipeAvailability(item(AROUND, 0, 1), BedrockItem.empty(), opening(context), false, true);
        clearInvocations(items);

        final var second = items.creativeInventoryModel((view, output) -> 1);
        second.settle(6, false, false);
        verify(items, never()).matchesStackIdentity(any(), any());
        for (final var view : CreativeInventoryModel.View.values()) {
            assertEquals(first.entries(view), second.entries(view), view.name());
        }
        assertEquals(availability, tracker.playerRecipeAvailability(item(AROUND, 0, 1), BedrockItem.empty(), opening(context), false, true));
        verify(items, never()).recipeDescriptor(any());

        // A changed source is read again.
        context.inventory().getInventoryContainer().setItem(13, BedrockItem.empty());
        tracker.playerRecipeAvailability(item(AROUND, 0, 1), BedrockItem.empty(), opening(context), false, true);
        verify(items, atLeastOnce()).recipeDescriptor(any());
    }

    private static Set<Integer> compare(final PlayerRecipeAvailabilityTest.Context context, final CraftingDataTracker tracker) {
        final var items = context.items();
        final var prepared = opening(context);
        prepared.prepare();
        final Set<Integer> states = new TreeSet<>();
        try {
            for (final var output : outputs()) {
                for (final boolean includeCursor : List.of(false, true)) {
                    for (final boolean filtering : List.of(false, true)) {
                        for (final var selected : List.of(BedrockItem.empty(), output)) {
                            final int reference = items.playerRecipeAvailability(() -> tracker.outputCandidates(output,
                                            tracker.recipeContexts(context.owner())).stream().map(tracker::playerRecipeCandidate).toList(),
                                    output, selected, context.owner(), filtering, includeCursor);
                            final String row = output + " cursor=" + includeCursor + " filtering=" + filtering + " selected=" + selected;
                            assertEquals(reference, tracker.playerRecipeAvailability(output, selected, prepared, filtering, includeCursor), row);
                            // Without a preparation every call reads the sources again.
                            assertEquals(reference, tracker.playerRecipeAvailability(output, selected, opening(context), filtering, includeCursor), row);
                            states.add(reference);
                        }
                    }
                    assertEquals(referenceCount(context, tracker, output, includeCursor),
                            tracker.playerRecipeOutputCount(output, prepared, includeCursor), output + " cursor=" + includeCursor);
                }
            }
        } finally {
            prepared.release();
        }
        return states;
    }

    private static int referenceCount(final PlayerRecipeAvailabilityTest.Context context, final CraftingDataTracker tracker,
                                      final BedrockItem output, final boolean includeCursor) {
        final var items = context.items();
        if (!items.isValidRecipeOutput(output)) {
            return 0;
        }
        final List<NativeRecipeCounter.Production> candidates = new ArrayList<>();
        for (final CraftingDataStorage data : tracker.outputCandidates(output, tracker.recipeContexts(context.owner()))) {
            final List<BedrockItem> results = data.recipe() instanceof ShapedRecipe shaped ? shaped.getResults()
                    : ((ShapelessRecipe) data.recipe()).getResults();
            candidates.add(new NativeRecipeCounter.Production(tracker.playerRecipeCandidate(data), results.getFirst().amount()));
        }
        final var sources = context.inventory().craftingSources(context.owner(), includeCursor).stream()
                .sorted(Comparator.comparingInt(source -> switch (source.collection()) {
                    case CraftingInputContainer -> 0;
                    case CursorContainer -> 1;
                    case HotbarContainer -> 2;
                    default -> 3;
                })).toList();
        return NativeRecipeCounter.quantity(candidates, sources, item -> {
            final ItemRecipeKey key = items.recipeKey(item);
            return key == null ? 0 : key.descriptorHash();
        }).outputCount();
    }

    private static PlayerRecipeContext opening(final PlayerRecipeAvailabilityTest.Context context) {
        return PlayerRecipeContext.forContainer(context.items().user(), context.owner());
    }

    private static List<BedrockItem> outputs() {
        final List<BedrockItem> outputs = new ArrayList<>();
        for (int id = 1; id <= 10; id++) {
            outputs.add(item(id, 0, 1));
        }
        outputs.add(item(6, 0, 4));
        outputs.add(item(LEGACY, 1, 1));
        outputs.add(BedrockItem.empty());
        return outputs;
    }

    /**
     * Recipes with tags, auxiliary values, a legacy {@code name:aux} ingredient and two eight-around-center grids,
     * over planks and legacy items split across stacks and collections.
     */
    private static PlayerRecipeAvailabilityTest.Context fixture(final boolean workbench) throws Exception {
        final var context = PlayerRecipeAvailabilityTest.context(workbench, BASE);
        final var items = context.items();
        final var entries = new ArrayList<ItemEntry>();
        for (int id = 1; id <= 8; id++) {
            entries.add(new ItemEntry("test:ordinary_" + id, BASE + id, false, ItemVersion.Legacy, null));
        }
        final var components = new CompoundTag();
        components.put("item_tags", new ListTag<>(List.of(new StringTag("test:planks"))));
        final var data = new CompoundTag();
        data.put("components", components);
        entries.add(new ItemEntry("test:plank_a", BASE + PLANK_A, true, ItemVersion.DataDriven, data));
        entries.add(new ItemEntry("test:plank_b", BASE + PLANK_B, true, ItemVersion.DataDriven, data.copy()));
        ItemFixtures.installRegistry(items, new ItemRegistry(entries.toArray(ItemEntry[]::new)));

        final var user = items.user();
        final var tracker = new CraftingDataTracker(user);
        when(user.get(CraftingDataTracker.class)).thenReturn(tracker);
        RegisteredPlayerRecipeAvailabilityTest.playerAbilities(context);
        when(user.get(EntityTracker.class).getClientPlayer().gameType()).thenReturn(GameType.Survival);
        final var session = mock(GameSessionStorage.class);
        when(session.getLevelGameType()).thenReturn(GameType.Survival);
        when(user.get(GameSessionStorage.class)).thenReturn(session);

        final var planks = new ItemDescriptor.ItemTagDescriptor("test:planks");
        final var center = name("test:ordinary_" + CENTER);
        final var legacy = name("test:ordinary_" + LEGACY + ":1");
        final var ring = name("test:ordinary_" + RING);
        tracker.updateCraftingDataList(List.of(
                shaped(1, 0, 3, 3, List.of(planks, planks, planks, planks, center, planks, planks, planks, planks), AROUND, 1),
                shapeless(2, 1, List.of(new ItemDescriptor.ItemTagDescriptor("test:planks", 2)), AROUND, 1),
                shapeless(3, 0, List.of(legacy, ring), 5, 1),
                shaped(4, 0, 2, 1, List.of(new ItemDescriptor.ItemNameDescriptor("test:ordinary_" + LEGACY, 0), planks), 6, 4),
                shaped(5, 1, 2, 2, List.of(planks, planks, planks, planks), 6, 4),
                shaped(6, 0, 3, 3, List.of(ring, ring, ring, ring, legacy, ring, ring, ring, ring), 7, 1),
                shaped(7, 0, 1, 2, List.of(name("test:ordinary_8"), center), 8, 1)), true);

        final var inventory = context.inventory().getInventoryContainer();
        inventory.setItem(0, item(PLANK_B, 0, 4));
        inventory.setItem(1, item(CENTER, 0, 1));
        inventory.setItem(9, item(PLANK_A, 0, 5));
        inventory.setItem(20, item(PLANK_A, 0, 3));
        inventory.setItem(11, item(LEGACY, 1, 2));
        inventory.setItem(12, item(LEGACY, 0, 1));
        inventory.setItem(13, item(RING, 0, 5));
        inventory.setItem(30, item(RING, 0, 3));
        final var enchanted = item(CENTER, 0, 1);
        final var tag = new CompoundTag();
        tag.put("ench", new ListTag<>(CompoundTag.class));
        enchanted.setTag(tag);
        inventory.setItem(14, enchanted);
        context.inventory().getHudContainer().setItem(0, item(RING, 0, 1));
        if (workbench) {
            context.owner().setItem(32, item(PLANK_A, 0, 1));
        } else {
            context.inventory().getHudContainer().setItem(28, item(PLANK_A, 0, 1));
        }
        return context;
    }

    private static ItemDescriptor name(final String name) {
        return new ItemDescriptor.ItemNameDescriptor(name, 0);
    }

    private static CraftingDataStorage shaped(final int id, final int priority, final int width, final int height,
                                              final List<ItemDescriptor> ingredients, final int output, final int amount) {
        final Recipe recipe = new ShapedRecipe("test:recipe_" + id, new UUID(0, id), "crafting_table", priority,
                width, height, ingredients, List.of(item(output, 0, amount)), false);
        return new CraftingDataStorage(RecipeType.SHAPED, id, recipe, true);
    }

    private static CraftingDataStorage shapeless(final int id, final int priority, final List<ItemDescriptor> ingredients,
                                                 final int output, final int amount) {
        final Recipe recipe = new ShapelessRecipe("test:recipe_" + id, new UUID(0, id), "crafting_table", priority,
                ingredients, List.of(item(output, 0, amount)));
        return new CraftingDataStorage(RecipeType.SHAPELESS, id, recipe, true);
    }

    private static StructuredItem javaItem() throws ReflectiveOperationException {
        final var data = ComponentFixtures.components();
        return new StructuredItem(1, 1, data);
    }

    private static BedrockItem item(final int id, final int data, final int amount) {
        return new BedrockItem(BASE + id, (short) data, (byte) amount);
    }

}
