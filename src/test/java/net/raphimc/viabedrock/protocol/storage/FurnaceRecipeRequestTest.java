/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import net.raphimc.viabedrock.api.model.container.CookingRecipeOutputs;
import net.raphimc.viabedrock.api.model.container.block.BlastFurnaceContainer;
import net.raphimc.viabedrock.api.model.container.block.FurnaceContainer;
import net.raphimc.viabedrock.api.model.container.block.SmokerContainer;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.ItemEntry;
import net.raphimc.viabedrock.protocol.model.ItemRegistry;
import net.raphimc.viabedrock.protocol.model.ItemCookingProperties;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackResponseInfo;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackResponseContainerInfo;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackResponseSlotInfo;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemStackNetResult;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemVersion;
import net.raphimc.viabedrock.protocol.model.recipe.ItemDescriptor;
import net.raphimc.viabedrock.protocol.model.recipe.RecipeType;
import net.raphimc.viabedrock.protocol.model.recipe.ShapelessRecipe;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FurnaceRecipeRequestTest {

    @Test
    void displayedOutputCollectsOnlyMatchingUnlockedAlternativesAndInvalidatesSnapshots() {
        final var fixture = fixture();
        final var user = fixture.user();
        final var tracker = user.get(CraftingDataTracker.class);
        final var station = new FurnaceContainer(user, (byte) 5, null, null);
        final var main = alternative("z-main", 7, "furnace", "test:input", new BedrockItem(4), true);
        final var otherOutput = new BedrockItem(4);
        final var tag = new CompoundTag();
        tag.putInt("custom", 1);
        otherOutput.setTag(tag);
        final var alternate = alternative("a-alternate", 8, "furnace", "test:previous", new BedrockItem(4, (short) 0, (byte) 64), false);
        tracker.updateCraftingDataList(List.of(main, alternate,
                alternative("b-data", 9, "furnace", "test:previous", otherOutput, true),
                alternative("c-foreign", 10, "smoker", "test:previous", new BedrockItem(4), true)), true);
        fixture.inventory().getInventoryContainer().setItem(0, item(3, 1, 40));
        assertEquals(2, station.recipeAvailability(main, false, false));
        final var beforeUnlock = station.recipeCatalog();
        tracker.updateUnlockedRecipes(2, List.of("a-alternate"));
        assertNull(beforeUnlock.inputs(main));
        assertFalse(beforeUnlock.current(tracker));
        assertNull(beforeUnlock.recipe(beforeUnlock.entries().getFirst().id()));
        assertEquals(1, station.recipeAvailability(main, false, false));
        assertEquals(0, station.recipeAvailability(main, true, false));
        final var catalog = station.recipeCatalog();
        assertEquals(List.of(3, 2), catalog.inputs(main).stream().map(BedrockItem::identifier).toList());
        assertEquals(3, catalog.entries().size());
        catalog.inputs(main).getFirst().setAmount(0);
        assertEquals(1, catalog.inputs(main).getFirst().amount());
        assertFalse(catalog.current(new CraftingDataTracker(user)));
        tracker.updateCraftingDataList(List.of(main), true);
        assertNull(catalog.inputs(main));
        assertEquals(2, station.recipeAvailability(main, false, false));
        final var beforeReplacement = station.recipeCatalog();
        final int id = beforeReplacement.entries().getFirst().id();
        assertSame(main, beforeReplacement.recipe(id));
        user.put(new CraftingDataTracker(user));
        assertNull(beforeReplacement.inputs(main));
        assertNull(beforeReplacement.recipe(id));
    }

    private static CraftingDataStorage alternative(final String name, final int networkId, final String station,
                                                   final String ingredient, final BedrockItem output, final boolean unlocked) {
        return new CraftingDataStorage(RecipeType.SHAPELESS, networkId,
                new ShapelessRecipe(name, UUID.randomUUID(), station, 0,
                        List.of(new ItemDescriptor.ItemNameDescriptor(ingredient, 0)), List.of(output)), unlocked);
    }

    @Test
    void placementWaitsForAcknowledgmentAndRejectionRestoresBothInventories() {
        final var fixture = fixture();
        final var user = fixture.user();
        final var inventory = fixture.inventory();
        final var requests = fixture.requests();
        final FurnaceContainer furnace = new FurnaceContainer(user, (byte) 5, null, null);
        inventory.setCurrentContainer(furnace);
        furnace.setItem(0, item(3, 2, 17));
        furnace.setItem(1, item(5, 4, 18));
        furnace.setItem(2, item(6, 1, 19));
        final InventoryContainer player = inventory.getInventoryContainer();
        player.setItem(0, item(2, 8, 20));
        final CraftingDataStorage recipe = recipe();
        final ItemStackRequestInfo[] sent = new ItemStackRequestInfo[1];
        try (var packets = mockStatic(PacketFactory.class)) {
            packets.when(() -> PacketFactory.sendBedrockInventoryRequest(eq(user), any())).thenAnswer(call -> {
                sent[0] = ((ItemStackRequestInfo[]) call.getArgument(1))[0];
                requests.getRequest(sent[0].requestId()).capturePrediction(inventory);
                return null;
            });
            assertTrue(requests.beginInventoryOpen());
            assertFalse(furnace.handleRecipePlacement(recipe, true));
            requests.handleInventoryOpen(player);
            assertTrue(furnace.handleRecipePlacement(recipe, true));
            assertEquals(8, furnace.getItem(0).amount());
            assertTrue(player.getItem(0).isEmpty());
            assertEquals(2, player.getItem(1).amount());
            assertFalse(furnace.handleRecipePlacement(recipe, false));
            final InventoryRequestStorage pending = requests.getRequest(sent[0].requestId());
            assertEquals(2, pending.prevContainers().size());
            assertEquals(3, pending.prevContainers().get(0).getItem(0).identifier());
            assertEquals(2, pending.predictedItem(furnace, 0).identifier());
            requests.restoreRejectedRequest(pending);
            requests.removeRequest(sent[0].requestId());
            assertEquals(item(3, 2, 17), furnace.getItem(0));
            assertEquals(item(2, 8, 20), player.getItem(0));
            assertTrue(player.getItem(1).isEmpty());
            assertEquals(item(5, 4, 18), furnace.getItem(1));
            assertEquals(item(6, 1, 19), furnace.getItem(2));
            inventory.getHudContainer().setItem(0, item(3, 1, 23));
            assertFalse(furnace.handleRecipePlacement(recipe, false));
            inventory.getHudContainer().setItem(0, BedrockItem.empty());
            assertTrue(furnace.handleRecipePlacement(recipe, false));
            final InventoryRequestStorage accepted = requests.getRequest(sent[0].requestId());
            requests.applySuccessfulResponse(new ItemStackResponseInfo(ItemStackNetResult.Success,
                    sent[0].requestId(), List.of(
                        new ItemStackResponseContainerInfo(furnace.getFullContainerName(0),
                                List.of(new ItemStackResponseSlotInfo((byte) 0, (byte) 0, (byte) 1,
                                        90, "", null, 0))),
                        new ItemStackResponseContainerInfo(player.getFullContainerName(0),
                                List.of(new ItemStackResponseSlotInfo((byte) 0, (byte) 0, (byte) 7,
                                        91, "", null, 0))))), accepted);
            requests.removeRequest(sent[0].requestId());
            assertEquals(90, furnace.getItem(0).netId());
            assertEquals(91, player.getItem(0).netId());
            assertTrue(furnace.handleRecipePlacement(recipe, false));
            final var transfer = (ItemStackRequestAction.PlaceAction) sent[0].actions().get(0);
            assertEquals(91, transfer.source().stackNetworkId());
            assertEquals(90, transfer.destination().stackNetworkId());
            assertEquals(1, transfer.count());
            inventory.setCurrentContainerClosed(false);
            assertFalse(furnace.handleRecipePlacement(recipe, false));
            packets.verify(() -> PacketFactory.sendBedrockInventoryRequest(eq(user), any()), times(3));
        }
    }

    @Test
    void availabilityUsesOrderedStationFuelHotbarInventoryAndOptionalCursorProviders() {
        final var fixture = fixture();
        final var inventory = fixture.inventory();
        final var player = inventory.getInventoryContainer();
        final FurnaceContainer[] stations = {
            new FurnaceContainer(fixture.user(), (byte) 5, null, null),
            new BlastFurnaceContainer(fixture.user(), (byte) 6, null, null),
            new SmokerContainer(fixture.user(), (byte) 7, null, null)
        };
        final var tags = List.of("furnace", "blast_furnace", "smoker");
        for (int index = 0; index < stations.length; index++) {
            final var station = stations[index];
            final var recipe = recipe(tags.get(index), item(4, 1, 0));
            fixture.user().get(CraftingDataTracker.class).updateCraftingDataList(List.of(recipe), true);
            for (int provider = 0; provider < 6; provider++) {
                for (int slot = 0; slot < station.size(); slot++) {
                    station.setItem(slot, BedrockItem.empty());
                }
                for (int slot = 0; slot < player.size(); slot++) {
                    player.setItem(slot, BedrockItem.empty());
                }
                inventory.getHudContainer().setItem(0, BedrockItem.empty());
                final var source = item(2, 1, 30);
                switch (provider) {
                    case 0, 1 -> station.setItem(provider, source);
                    case 2 -> player.setItem(0, source);
                    case 3 -> player.setItem(9, source);
                    case 4 -> inventory.getHudContainer().setItem(0, source);
                    case 5 -> station.setItem(2, source);
                    default -> throw new AssertionError();
                }
                assertEquals(provider < 4 ? 1 : 2, station.recipeAvailability(recipe, false, false));
                assertEquals(provider < 4 ? 0 : 3, station.recipeAvailability(recipe, true, false));
                assertEquals(provider < 5 ? 1 : 2, station.recipeAvailability(recipe, false, true));
            }
            station.setItem(2, BedrockItem.empty());
            final var blocked = item(2, 1, 31);
            final var tag = new CompoundTag();
            tag.put("ench", new ListTag<>(CompoundTag.class));
            blocked.setTag(tag);
            player.setItem(0, blocked);
            player.setItem(9, item(2, 64, 32));
            assertEquals(2, station.recipeAvailability(recipe, false, true));
            station.setItem(0, item(2, 1, 33));
            assertEquals(1, station.recipeAvailability(recipe, false, true));
            player.setItem(0, BedrockItem.empty());
            player.setItem(9, BedrockItem.empty());
        }
    }

    @Test
    void declaredIngredientMetadataDoesNotReplaceTheNativeDefaultInputQuery() {
        final var fixture = fixture();
        final var station = new FurnaceContainer(fixture.user(), (byte) 5, null, null);
        final var player = fixture.inventory().getInventoryContainer();
        fixture.inventory().setCurrentContainer(station);
        final var variant = item(2, 64, 30);
        variant.setData((short) 3);
        player.setItem(0, variant);
        player.setItem(9, item(2, 2, 31));
        final var recipe = new CraftingDataStorage(RecipeType.SHAPELESS, 7,
                new ShapelessRecipe("cooking", UUID.randomUUID(), "furnace", 0,
                        List.of(new ItemDescriptor.ItemNameDescriptor("test:input", 3)), List.of(new BedrockItem(4))), true);
        fixture.user().get(CraftingDataTracker.class).updateCraftingDataList(List.of(recipe), true);
        try (var packets = mockStatic(PacketFactory.class)) {
            assertEquals(1, station.recipeAvailability(recipe, false, false));
            assertTrue(station.handleRecipePlacement(recipe, false));
            assertEquals(0, station.getItem(0).data());
            assertEquals(1, station.getItem(0).amount());
            assertEquals(64, player.getItem(0).amount());
            assertEquals(3, player.getItem(0).data());
            assertEquals(1, player.getItem(9).amount());
            packets.verify(() -> PacketFactory.sendBedrockInventoryRequest(eq(fixture.user()), any()), times(1));
        }
    }

    @Test
    void invalidOutputOwnershipAndAirCannotAuthorizeCookingPlacement() {
        final var fixture = fixture();
        final var inventory = fixture.inventory();
        final var station = new FurnaceContainer(fixture.user(), (byte) 5, null, null);
        inventory.setCurrentContainer(station);
        inventory.getInventoryContainer().setItem(0, item(2, 8, 20));
        try (var packets = mockStatic(PacketFactory.class)) {
            for (final var output : List.of(BedrockItem.empty(), item(99, 1, 0), item(7, 1, 0))) {
                final var recipe = recipe("furnace", output);
                fixture.user().get(CraftingDataTracker.class).updateCraftingDataList(List.of(recipe), true);
                assertTrue(station.recipeCatalog().entries().isEmpty());
                assertEquals(3, station.recipeAvailability(recipe, true, true));
                assertFalse(station.handleRecipePlacement(recipe, true));
                assertTrue(station.getItem(0).isEmpty());
                assertEquals(8, inventory.getInventoryContainer().getItem(0).amount());
            }
            packets.verifyNoInteractions();
        }
    }

    private static Fixture fixture() {
        final Map<Class<?>, Object> storage = new HashMap<>();
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("get")) {
                        return storage.get(args[0]);
                    } else if (method.getName().equals("put")) {
                        storage.put(args[0].getClass(), args[0]);
                    }
                    return null;
                });
        final InventoryTracker inventory = new InventoryTracker(user);
        final InventoryRequestTracker requests = new InventoryRequestTracker(user);
        final ItemRewriter items = mock(ItemRewriter.class);
        final var registry = new ItemRegistry(new ItemEntry[]{
            new ItemEntry("test:input", 2, false, ItemVersion.Legacy, null),
            new ItemEntry("test:previous", 3, false, ItemVersion.Legacy, null),
            new ItemEntry("test:output", 4, false, ItemVersion.Legacy, null),
            new ItemEntry("minecraft:air", 7, false, ItemVersion.Legacy, null)});
        when(items.getItemRegistry()).thenReturn(registry);
        when(items.cookingProperties(any())).thenReturn(ItemCookingProperties.NONE);
        when(items.createNetworkItem(anyInt(), anyShort(), anyByte(), anyInt())).thenAnswer(call -> registry.createNetworkItem(
                call.getArgument(0), call.getArgument(1), call.getArgument(2), null, () -> null));
        when(items.recipeKey(any())).thenAnswer(call -> registry.recipeKey(call.getArgument(0), null));
        when(items.maxStackSize(any())).thenReturn(64);
        when(items.matchesRecipeStack(any(), any())).thenAnswer(call -> registry.recipeKey(call.getArgument(0), null)
                .matches(registry.recipeKey(call.getArgument(1), null), ignored -> null));
        when(items.matchesCookingOutput(any(), any())).thenAnswer(call -> CookingRecipeOutputs.matches(
                call.getArgument(0), call.getArgument(1), ignored -> null, ignored -> Set.of()));
        storage.put(CraftingDataTracker.class, new CraftingDataTracker(user));
        storage.put(InventoryTracker.class, inventory);
        storage.put(InventoryRequestTracker.class, requests);
        storage.put(ItemRewriter.class, items);
        requests.setPredictingClick(true);
        return new Fixture(user, inventory, requests);
    }

    private static CraftingDataStorage recipe() {
        return recipe("furnace", new BedrockItem(4));
    }

    private static CraftingDataStorage recipe(final String station, final BedrockItem output) {
        return new CraftingDataStorage(RecipeType.SHAPELESS, 7,
                new ShapelessRecipe("cooking", UUID.randomUUID(), station, 0,
                        List.of(new ItemDescriptor.ItemNameDescriptor("test:input", 0)),
                        List.of(output)), true);
    }

    private static BedrockItem item(final int id, final int amount, final int netId) {
        final BedrockItem item = new BedrockItem(id, (short) 0, (byte) amount);
        item.setNetId(netId);
        return item;
    }

    private record Fixture(UserConnection user, InventoryTracker inventory, InventoryRequestTracker requests) { }

}
