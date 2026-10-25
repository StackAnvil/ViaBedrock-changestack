/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.rewriter;

import com.viaversion.nbt.tag.ByteTag;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.IntTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.model.container.NativeRecipeCounter;
import net.raphimc.viabedrock.api.model.container.block.CraftingTableContainer;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemVersion;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.ItemEntry;
import net.raphimc.viabedrock.protocol.model.ItemRegistry;
import net.raphimc.viabedrock.protocol.model.recipe.ItemRecipeKey;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.zip.GZIPInputStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PlayerRecipeAvailabilityTest {

    @Test
    void usesCurrentSourcesCursorAndGridRequirementsBeforeSelectedFallback() throws Exception {
        final var context = context(false);
        final var items = context.items;
        final var inventory = context.inventory;
        final var output = new BedrockItem(1);
        final var candidate = candidate(items, List.of(new ItemRecipeKey(1, (short) 0)), 0, false, 0, new ArrayList<>());
        inventory.getArmorContainer().setItem(0, new BedrockItem(1));
        inventory.getOffhandContainer().setItem(0, new BedrockItem(1));
        assertEquals(3, items.playerRecipeAvailability(List.of(candidate), output, BedrockItem.empty(), context.owner, false, true));
        inventory.getHudContainer().setItem(0, new BedrockItem(1));
        assertEquals(3, items.playerRecipeAvailability(List.of(candidate), output, BedrockItem.empty(), context.owner, false, false));
        assertEquals(1, items.playerRecipeAvailability(List.of(candidate), output, BedrockItem.empty(), context.owner, false, true));
        assertEquals(0, items.playerRecipeAvailability(List.of(candidate), output, BedrockItem.empty(), context.owner, true, true));
        final var tableOnly = new NativeRecipeCounter.Candidate(0, true, candidate.recipe());
        assertEquals(3, items.playerRecipeAvailability(List.of(tableOnly), output, BedrockItem.empty(), context.owner, false, true));
        assertEquals(2, items.playerRecipeAvailability(List.of(tableOnly), output, new BedrockItem(1), context.owner, false, true));
        assertThrows(IllegalStateException.class, () -> items.playerRecipeAvailability(List.of(candidate), output, BedrockItem.empty(), context.owner.copy(), false, true));
        final var table = context(true);
        table.owner.setItem(40, new BedrockItem(1));
        assertEquals(1, table.items.playerRecipeAvailability(List.of(tableOnly), output, BedrockItem.empty(), table.owner, false, false));
    }

    @Test
    void sortsCandidatesStopsAtFirstCompleteRecipeAndRetainsPartialState() throws Exception {
        final var context = context(false);
        final var visits = new ArrayList<Integer>();
        final var first = candidate(context.items, Arrays.asList(new ItemRecipeKey(1, (short) 0), null,
                new ItemRecipeKey(2, (short) 0)), -1, false, 0, visits);
        final var second = candidate(context.items, List.of(new ItemRecipeKey(1, (short) 0)), 2, false, 1, visits);
        final var sources = List.of(new NativeRecipeCounter.Source(
                ContainerEnumName.InventoryContainer, List.of(new BedrockItem(1))));
        assertEquals(1, NativeRecipeCounter.availability(true, false, false, List.of(second, first), sources,
                item -> context.items.recipeKey(item).descriptorHash(), () -> {
                    throw new AssertionError("Unexpected selected-output query");
                }));
        assertEquals(List.of(0, 1), visits);
        visits.clear();
        assertEquals(2, NativeRecipeCounter.availability(true, false, true, List.of(first), sources,
                item -> context.items.recipeKey(item).descriptorHash(), () -> {
                    throw new AssertionError("Unexpected selected-output query");
                }));
        assertEquals(List.of(0), visits);
        visits.clear();
        assertEquals(3, NativeRecipeCounter.availability(false, true, false, List.of(first), sources,
                ignored -> {
                    throw new AssertionError("Unexpected hash query");
                }, () -> {
                    throw new AssertionError("Unexpected selected-output query");
                }));
        assertTrue(visits.isEmpty());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_PLAYER_AVAILABILITY", matches = ".+")
    void matchesCompleteOriginalAvailabilityWithConcreteMatcherAndCounter() throws Exception {
        try (var input = new InputStreamReader(new GZIPInputStream(Files.newInputStream(
                Path.of(System.getenv("STACKANVIL_NATIVE_PLAYER_AVAILABILITY")))), StandardCharsets.UTF_8)) {
            verify(JsonParser.parseReader(input).getAsJsonObject());
        }
    }

    static int verify(final JsonObject fixture) throws Exception {
        final var rows = fixture.getAsJsonArray("rows");
        assertFalse(rows.isEmpty());
        final var playerContext = context(false);
        final var workbenchContext = context(true);
        for (final var element : rows) {
            final var row = element.getAsJsonObject();
            final var context = row.get("workbench").getAsBoolean() ? workbenchContext : playerContext;
            for (int slot = 0; slot < 36; slot++) {
                context.inventory.getInventoryContainer().setItem(slot, BedrockItem.empty());
            }
            context.inventory.getHudContainer().setItem(0, BedrockItem.empty());
            for (int slot = 28; slot <= 31; slot++) {
                context.inventory.getHudContainer().setItem(slot, BedrockItem.empty());
            }
            if (context.owner instanceof CraftingTableContainer) {
                for (int slot = 32; slot <= 40; slot++) {
                    context.owner.setItem(slot, BedrockItem.empty());
                }
            }
            final var visits = new ArrayList<Integer>();
            final List<NativeRecipeCounter.Candidate> candidates = new ArrayList<>();
            final var recipes = row.getAsJsonArray("recipes");
            for (final var index : row.getAsJsonArray("candidateOrder")) {
                final int id = index.getAsInt();
                final var recipe = recipes.get(id).getAsJsonObject();
                final List<ItemRecipeKey> ingredients = new ArrayList<>();
                for (final var ingredient : recipe.getAsJsonArray("ingredients")) {
                    final var value = ingredient.getAsJsonObject();
                    ingredients.add(value.has("empty") && value.get("empty").getAsBoolean() ? null
                            : new ItemRecipeKey(integer(value, "id", 1), (short) integer(value, "meta", 0)));
                }
                final boolean table = recipe.has("kind") && recipe.get("kind").getAsString().equals("shaped")
                        ? integer(recipe, "width", 1) >= 3 || integer(recipe, "height", 1) >= 3 : ingredients.size() >= 5;
                candidates.add(candidate(context.items, ingredients, integer(recipe, "priority", 0), table, id, visits));
            }
            final var sources = row.getAsJsonArray("sources");
            for (int collection = 0; collection < sources.size(); collection++) {
                final var slots = sources.get(collection).getAsJsonArray();
                assertTrue(collection != 3 || slots.size() <= 1);
                for (int slot = 0; slot < slots.size(); slot++) {
                    final var item = item(slots.get(slot).getAsJsonObject());
                    switch (collection) {
                        case 0 -> {
                            if (context.owner instanceof CraftingTableContainer) {
                                context.owner.setItem(32 + slot, item);
                            } else {
                                context.inventory.getHudContainer().setItem(28 + slot, item);
                            }
                        }
                        case 1 -> context.inventory.getInventoryContainer().setItem(slot, item);
                        case 2 -> context.inventory.getInventoryContainer().setItem(9 + slot, item);
                        case 3 -> context.inventory.getHudContainer().setItem(0, item);
                        default -> throw new AssertionError("Unexpected source collection");
                    }
                }
            }
            final var query = row.getAsJsonObject("query");
            final BedrockItem output = query.has("valid") && !query.get("valid").getAsBoolean() ? BedrockItem.empty() : item(query);
            final int actual = context.items.playerRecipeAvailability(candidates, output, item(row.getAsJsonObject("selected")),
                    context.owner, row.get("filtering").getAsBoolean(), row.get("includeCursor").getAsBoolean());
            assertEquals(row.get("state").getAsInt(), actual, row::toString);
            final List<Integer> expectedVisits = new ArrayList<>();
            for (final var index : row.getAsJsonArray("counterVisits")) {
                expectedVisits.add(index.getAsInt());
            }
            assertEquals(expectedVisits, visits, row::toString);
            clearInvocations(context.items, context.items.user(), context.items.user().get(InventoryRequestTracker.class),
                    context.items.user().get(BlockStateRewriter.class));
        }
        return rows.size();
    }

    private static NativeRecipeCounter.Candidate candidate(final ItemRewriter items, final List<ItemRecipeKey> ingredients,
                                                           final int priority, final boolean table, final int id, final List<Integer> visits) {
        return new NativeRecipeCounter.Candidate(priority, table, new NativeRecipeCounter.Recipe() {
            @Override
            public int ingredientCount() {
                visits.add(id);
                return ingredients.size();
            }

            @Override
            public boolean emptyIngredient(final int index) {
                return ingredients.get(index) == null;
            }

            @Override
            public boolean matchesIngredient(final int index, final BedrockItem item) {
                return items.matchesResolvedRecipeIngredient(ingredients.get(index), item);
            }
        });
    }

    private static Context context(final boolean workbench) throws Exception {
        final var user = mock(UserConnection.class);
        final var inventory = new InventoryTracker(user);
        when(user.get(InventoryTracker.class)).thenReturn(inventory);
        final var requests = mock(InventoryRequestTracker.class);
        when(requests.isPredictingClick()).thenReturn(true);
        when(user.get(InventoryRequestTracker.class)).thenReturn(requests);
        final var blocks = mock(BlockStateRewriter.class);
        when(blocks.restrictionBlocks(any())).thenReturn(Set.of());
        when(user.get(BlockStateRewriter.class)).thenReturn(blocks);
        final var entries = new ItemEntry[4];
        for (int index = 0; index < entries.length; index++) {
            entries[index] = new ItemEntry("test:ordinary_" + (index + 1), index + 1, false, ItemVersion.Legacy, null);
        }
        final var items = mock(ItemRewriter.class, CALLS_REAL_METHODS);
        doReturn(user).when(items).user();
        final var field = ItemRewriter.class.getDeclaredField("registry");
        field.setAccessible(true);
        field.set(items, new ItemRegistry(entries));
        final Container owner = workbench ? new CraftingTableContainer(user, (byte) 5, null, null) : inventory.getInventoryContainer();
        inventory.setCurrentContainer(owner);
        return new Context(inventory, items, owner);
    }

    private static BedrockItem item(final JsonObject value) {
        final var item = new BedrockItem(integer(value, "id", 1), (short) integer(value, "meta", 0), (byte) integer(value, "count", 1));
        if (value.has("tag") && !value.get("tag").isJsonNull()) {
            final var tag = new CompoundTag();
            for (final var entry : value.getAsJsonObject("tag").entrySet()) {
                final var scalar = entry.getValue().getAsJsonArray();
                tag.put(entry.getKey(), switch (scalar.get(0).getAsInt()) {
                    case 1 -> new ByteTag((byte) scalar.get(1).getAsInt());
                    case 9 -> new ListTag<>(IntTag.class);
                    default -> throw new IllegalArgumentException("Unsupported fixture tag type");
                });
            }
            item.setTag(tag);
        }
        return item;
    }

    private static int integer(final JsonObject value, final String name, final int fallback) {
        return value.has(name) ? value.get(name).getAsInt() : fallback;
    }

    private record Context(InventoryTracker inventory, ItemRewriter items, Container owner) { }

}
