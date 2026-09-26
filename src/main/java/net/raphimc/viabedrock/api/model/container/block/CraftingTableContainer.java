/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2025 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.api.model.container.block;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.libs.mcstructs.text.TextComponent;

import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.TextProcessingEventOrigin;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.data.generated.bedrock.CustomBlockTags;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestSlotInfo;
import net.raphimc.viabedrock.protocol.model.recipe.ShapedRecipe;
import net.raphimc.viabedrock.protocol.model.recipe.ShapelessRecipe;
import net.raphimc.viabedrock.protocol.model.recipe.ItemDescriptor;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.CraftingDataStorage;
import net.raphimc.viabedrock.protocol.storage.CraftingDataTracker;
import net.raphimc.viabedrock.protocol.storage.CraftingDataTracker.RecipeMatch;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.ToIntFunction;

public final class CraftingTableContainer extends Container {

    public CraftingTableContainer(
            final UserConnection user,
            final byte containerId,
            final TextComponent title,
            final BlockPosition position) {
        super(
                user,
                containerId,
                ContainerType.WORKBENCH,
                title,
                position,
                10,
                CustomBlockTags.WORKBENCH);
    }

    @Override
    public FullContainerName getFullContainerName(final int slot) {
        if (slot >= 32 && slot <= 40) {
            return new FullContainerName(ContainerEnumName.CraftingInputContainer, null);
        }
        if (slot == 50) {
            return new FullContainerName(ContainerEnumName.CraftingOutputPreviewContainer, null);
        }
        throw new IllegalArgumentException("Invalid crafting table slot: " + slot);
    }

    @Override
    public int javaSlot(final int slot) {
        return slot == 50 ? 0 : slot >= 32 && slot <= 40 ? slot - 31 : super.javaSlot(slot);
    }

    @Override
    public int bedrockSlot(final int slot) {
        return slot == 0 ? 50 : slot >= 1 && slot <= 9 ? slot + 31 : super.bedrockSlot(slot);
    }

    @Override
    public BedrockItem getItem(final int slot) {
        return this.items[this.javaSlot(slot)];
    }

    @Override
    public boolean setItem(final int slot, final BedrockItem item) {
        return super.setItem(this.javaSlot(slot), item);
    }

    @Override
    public boolean handleClick(
            final int revision,
            final short javaSlot,
            final byte button,
            final ContainerInput action) {
        if (javaSlot != 0) {
            final boolean handled = super.handleClick(revision, javaSlot, button, action);
            if (handled && javaSlot >= 1 && javaSlot <= 9) {
                this.refreshOutput();
            }
            return handled;
        }
        if (action != ContainerInput.PICKUP && action != ContainerInput.QUICK_MOVE) {
            return false;
        }
        if (action == ContainerInput.PICKUP && button != 0) {
            return false;
        }

        final RecipeMatch match =
                this.user.get(CraftingDataTracker.class).getRecipeMatch(this, "crafting_table");
        if (match == null) {
            return false;
        }
        final BedrockItem result = result(match.data());
        if (result.isEmpty()) {
            return false;
        }
        final InventoryTracker inventory = this.user.get(InventoryTracker.class);
        final InventoryContainer player = inventory.getInventoryContainer();
        final boolean toInventory = action == ContainerInput.QUICK_MOVE;
        if (!toInventory && !inventory.getHudContainer().getItem(0).isEmpty()) {
            return false;
        }
        final int destination = toInventory ? firstEmptySlot(player) : 0;
        if (destination < 0) {
            return false;
        }

        final InventoryRequestTracker requests = this.user.get(InventoryRequestTracker.class);
        final int requestId = requests.nextRequestId();
        final List<ItemStackRequestAction> actions = new ArrayList<>();
        actions.add(new ItemStackRequestAction.CraftRecipeAction(match.data().networkId(), 1));
        for (int index = 0; index < match.amounts().length; index++) {
            if (match.amounts()[index] == 0) {
                continue;
            }
            final int slot = index + 32;
            final BedrockItem ingredient = this.getItem(slot);
            if (ingredient.netId() == null) {
                return false;
            }
            actions.add(
                    new ItemStackRequestAction.ConsumeAction(
                            match.amounts()[index],
                            new ItemStackRequestSlotInfo(
                                    this.getFullContainerName(slot),
                                    (byte) slot,
                                    ingredient.netId())));
        }
        final FullContainerName targetName =
                toInventory
                        ? player.getFullContainerName(destination)
                        : inventory.getHudContainer().getFullContainerName(0);
        actions.add(
                new ItemStackRequestAction.PlaceAction(
                        result.amount(),
                        new ItemStackRequestSlotInfo(
                                new FullContainerName(
                                        ContainerEnumName.CreatedOutputContainer, null),
                                (byte) 50,
                                requestId),
                        new ItemStackRequestSlotInfo(targetName, (byte) destination, 0)));
        final ItemStackRequestInfo request =
                new ItemStackRequestInfo(
                        requestId, actions, List.of(), TextProcessingEventOrigin.unknown);
        final List<Container> snapshots =
                toInventory ? List.of(this.copy(), player.copy()) : List.of(this.copy());
        requests.addRequest(
                new InventoryRequestStorage(
                        request, revision, inventory.getHudContainer().copy(), snapshots));
        for (int index = 0; index < match.amounts().length; index++) {
            if (match.amounts()[index] == 0) {
                continue;
            }
            final int slot = index + 32;
            final BedrockItem ingredient = this.getItem(slot);
            this.setItem(slot, this.itemAfterRemovingAmount(ingredient, match.amounts()[index]));
        }
        if (toInventory) {
            player.setItem(destination, result.copy());
        } else {
            inventory.getHudContainer().setItem(0, result.copy());
        }
        this.refreshOutput();
        PacketFactory.sendBedrockInventoryRequest(this.user, new ItemStackRequestInfo[] {request});
        return true;
    }

    public boolean handleRecipePlacement(final CraftingDataStorage recipe,
            final boolean maxItems) {
        final InventoryTracker inventory = this.user.get(InventoryTracker.class);
        final InventoryRequestTracker requests = this.user.get(InventoryRequestTracker.class);
        if (requests.hasPending()) {
            return false;
        }
        final List<PlacementIngredient> ingredients = placementIngredients(recipe);
        if (ingredients == null || ingredients.isEmpty()) {
            return false;
        }
        final InventoryContainer player = inventory.getInventoryContainer();
        final BedrockItem[] available = Arrays.stream(player.getItems())
                .map(BedrockItem::copy).toArray(BedrockItem[]::new);
        final boolean[] clearedIntoInventory = new boolean[available.length];
        final int[] clearDestinations = new int[9];
        Arrays.fill(clearDestinations, -1);
        for (int gridSlot = 0; gridSlot < 9; gridSlot++) {
            final BedrockItem item = this.getItem(32 + gridSlot);
            if (item.isEmpty()) {
                continue;
            }
            if (item.netId() == null) {
                return false;
            }
            final int destination = firstEmptySlot(available);
            if (destination < 0) {
                return false;
            }
            clearDestinations[gridSlot] = destination;
            available[destination] = item.copy();
            clearedIntoInventory[destination] = true;
        }

        PlacementPlan plan = null;
        final int maxCrafts = maxItems ? 64 : 1;
        for (int crafts = maxCrafts; crafts >= 1; crafts--) {
            plan = planPlacement(ingredients, available, clearedIntoInventory,
                    this.user.get(ItemRewriter.class)::maxStackSize,
                    (descriptor, item) -> descriptor.matchesItem(this.user, item), crafts);
            if (plan != null) {
                break;
            }
        }
        if (plan == null) {
            return false;
        }

        final List<ItemStackRequestAction> actions = new ArrayList<>();
        for (int gridSlot = 0; gridSlot < clearDestinations.length; gridSlot++) {
            final int destination = clearDestinations[gridSlot];
            if (destination < 0) {
                continue;
            }
            final int source = 32 + gridSlot;
            final BedrockItem item = this.getItem(source);
            actions.add(new ItemStackRequestAction.PlaceAction(
                    item.amount(), new ItemStackRequestSlotInfo(
                            this.getFullContainerName(source), (byte) source, item.netId()),
                    new ItemStackRequestSlotInfo(
                            player.getFullContainerName(destination), (byte) destination, 0)));
        }
        for (int i = 0; i < ingredients.size(); i++) {
            final int source = plan.sources()[i];
            final int destination = ingredients.get(i).gridSlot();
            final BedrockItem item = player.getItem(source);
            actions.add(new ItemStackRequestAction.PlaceAction(
                    plan.amounts()[i], new ItemStackRequestSlotInfo(
                            player.getFullContainerName(source), (byte) source, item.netId()),
                    new ItemStackRequestSlotInfo(
                            this.getFullContainerName(destination), (byte) destination, 0)));
        }

        final ItemStackRequestInfo request = new ItemStackRequestInfo(
                requests.nextRequestId(), actions, List.of(), TextProcessingEventOrigin.unknown);
        requests.addRequest(new InventoryRequestStorage(request, 0,
                inventory.getHudContainer().copy(), List.of(this.copy(), player.copy())));
        for (int gridSlot = 0; gridSlot < clearDestinations.length; gridSlot++) {
            final int destination = clearDestinations[gridSlot];
            if (destination >= 0) {
                player.setItem(destination, this.getItem(32 + gridSlot).copy());
                this.setItem(32 + gridSlot, BedrockItem.empty());
            }
        }
        for (int i = 0; i < ingredients.size(); i++) {
            final int source = plan.sources()[i];
            final BedrockItem item = player.getItem(source);
            final BedrockItem gridItem = item.copy();
            gridItem.setAmount(plan.amounts()[i]);
            this.setItem(ingredients.get(i).gridSlot(), gridItem);
            player.setItem(source, this.itemAfterRemovingAmount(item, plan.amounts()[i]));
        }
        this.refreshOutput();
        PacketFactory.sendJavaContainerSetContent(this.user, player);
        PacketFactory.sendBedrockInventoryRequest(this.user, new ItemStackRequestInfo[] {request});
        return true;
    }

    private static List<PlacementIngredient> placementIngredients(final CraftingDataStorage data) {
        final List<PlacementIngredient> ingredients = new ArrayList<>();
        if (data.recipe() instanceof ShapedRecipe shaped) {
            final ItemDescriptor[][] pattern = shaped.getPattern();
            for (int y = 0; y < pattern.length; y++) {
                for (int x = 0; x < pattern[y].length; x++) {
                    if (!(pattern[y][x] instanceof ItemDescriptor.InvalidDescriptor)) {
                        ingredients.add(new PlacementIngredient(32 + y * 3 + x, pattern[y][x]));
                    }
                }
            }
        } else if (data.recipe() instanceof ShapelessRecipe shapeless) {
            for (int i = 0; i < shapeless.getIngredients().size() && i < 9; i++) {
                ingredients.add(new PlacementIngredient(32 + i, shapeless.getIngredients().get(i)));
            }
        }
        return ingredients;
    }

    private static int firstEmptySlot(final BedrockItem[] items) {
        for (int slot = 9; slot < items.length; slot++) {
            if (items[slot].isEmpty()) {
                return slot;
            }
        }
        for (int slot = 0; slot < 9; slot++) {
            if (items[slot].isEmpty()) {
                return slot;
            }
        }
        return -1;
    }

    static PlacementPlan planPlacement(final List<PlacementIngredient> ingredients,
            final BedrockItem[] available, final boolean[] clearedIntoInventory,
            final ToIntFunction<BedrockItem> maxStackSize,
            final BiPredicate<ItemDescriptor, BedrockItem> matches, final int crafts) {
        final int[] remaining = Arrays.stream(available).mapToInt(BedrockItem::amount).toArray();
        final int[] sources = new int[ingredients.size()];
        final int[] amounts = new int[ingredients.size()];
        return assignSources(ingredients, available, clearedIntoInventory, maxStackSize,
                matches, crafts, remaining, sources, amounts, 0)
                ? new PlacementPlan(sources, amounts) : null;
    }

    private static boolean assignSources(final List<PlacementIngredient> ingredients,
            final BedrockItem[] available, final boolean[] clearedIntoInventory,
            final ToIntFunction<BedrockItem> maxStackSize,
            final BiPredicate<ItemDescriptor, BedrockItem> matches, final int crafts,
            final int[] remaining, final int[] sources, final int[] amounts, final int index) {
        if (index == ingredients.size()) {
            return true;
        }
        final PlacementIngredient ingredient = ingredients.get(index);
        final long required = (long) ingredient.descriptor().amount() * crafts;
        if (required <= 0 || required > 255) {
            return false;
        }
        final int count = (int) required;
        for (int source = 0; source < available.length; source++) {
            final BedrockItem item = available[source];
            if (clearedIntoInventory[source] || item.isEmpty() || item.netId() == null
                    || remaining[source] < count || maxStackSize.applyAsInt(item) < count
                    || !matches.test(ingredient.descriptor(), item)) {
                continue;
            }
            remaining[source] -= count;
            sources[index] = source;
            amounts[index] = count;
            if (assignSources(ingredients, available, clearedIntoInventory, maxStackSize,
                    matches, crafts, remaining, sources, amounts, index + 1)) {
                return true;
            }
            remaining[source] += count;
        }
        return false;
    }

    private void refreshOutput() {
        final CraftingDataStorage recipe =
                this.user.get(CraftingDataTracker.class).getRecipeData(this, "crafting_table");
        this.setItem(50, recipe == null ? BedrockItem.empty() : result(recipe).copy());
        PacketFactory.sendJavaContainerSetContent(this.user, this);
    }

    private static BedrockItem result(final CraftingDataStorage data) {
        if (data.recipe() instanceof ShapedRecipe recipe) {
            return recipe.getResults().get(0);
        }
        if (data.recipe() instanceof ShapelessRecipe recipe) {
            return recipe.getResults().get(0);
        }
        return BedrockItem.empty();
    }

    private static int firstEmptySlot(final InventoryContainer inventory) {
        for (int slot = 9; slot < inventory.size(); slot++) {
            if (inventory.getItem(slot).isEmpty()) {
                return slot;
            }
        }
        for (int slot = 0; slot < 9; slot++) {
            if (inventory.getItem(slot).isEmpty()) {
                return slot;
            }
        }
        return -1;
    }

    record PlacementIngredient(int gridSlot, ItemDescriptor descriptor) { }

    record PlacementPlan(int[] sources, int[] amounts) { }

}
