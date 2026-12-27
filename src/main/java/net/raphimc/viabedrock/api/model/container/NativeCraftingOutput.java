/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
package net.raphimc.viabedrock.api.model.container;

import com.viaversion.viaversion.api.connection.UserConnection;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.TextProcessingEventOrigin;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestSlotInfo;
import net.raphimc.viabedrock.protocol.model.recipe.ShapedRecipe;
import net.raphimc.viabedrock.protocol.model.recipe.ShapelessRecipe;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.CraftingDataTracker.RecipeMatch;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;

/** Manual output pickup and the separately scoped requests from one native Shift-click. */
public final class NativeCraftingOutput {

    private NativeCraftingOutput() { }

    public static boolean handle(final UserConnection user, final Container owner, final Container grid,
                                 final int firstGridSlot, final RecipeMatch match, final int revision,
                                 final ContainerInput action, final int button, final Runnable updateOutput, final Runnable refreshOutput) {
        final List<BedrockItem> results = switch (match.data().recipe()) {
            case ShapedRecipe shaped -> shaped.getResults();
            case ShapelessRecipe shapeless -> shapeless.getResults();
            default -> List.of();
        };
        return handle(user, owner, grid, firstGridSlot, match.amounts(), results, revision, action, button, updateOutput, refreshOutput, crafts -> {
            final var recipe = new ItemStackRequestAction.CraftRecipeAction(match.data().networkId(), crafts);
            if (owner.type() == ContainerType.STONECUTTER) {
                return List.of(recipe);
            }
            return List.of(recipe, new ItemStackRequestAction.CraftResultsDeprecatedAction(results.stream().map(BedrockItem::copy).toList(), 1));
        });
    }

    public static boolean handleLoom(final UserConnection user, final Container loom, final String pattern, final BedrockItem result,
                                     final int revision, final ContainerInput action, final int button, final Runnable refreshOutput) {
        // A pattern item stays in the loom. Bedrock reports the full output stack once, even when dyeing several banners.
        return handle(user, loom, loom, 9, new int[]{1, 1}, List.of(result), revision, action, button, refreshOutput, refreshOutput, crafts -> {
            final var stack = result.copy();
            stack.setAmount(crafts);
            return List.of(new ItemStackRequestAction.CraftLoomAction(pattern, crafts),
                    new ItemStackRequestAction.CraftResultsDeprecatedAction(List.of(stack), 1));
        });
    }

    private static boolean handle(final UserConnection user, final Container owner, final Container grid,
                                  final int firstGridSlot, final int[] amounts, final List<BedrockItem> results,
                                  final int revision, final ContainerInput action, final int button, final Runnable updateOutput,
                                  final Runnable refreshOutput, final IntFunction<List<ItemStackRequestAction>> craftActions) {
        if (button < 0 || button > (action == ContainerInput.SWAP ? 8 : 1)
                || action != ContainerInput.QUICK_MOVE && action != ContainerInput.PICKUP
                && action != ContainerInput.SWAP && action != ContainerInput.THROW) {
            return false;
        }
        final var requests = user.get(InventoryRequestTracker.class);
        if (!requests.canStartRecipePlacement()) {
            return false;
        }
        final var inventory = user.get(InventoryTracker.class);
        final var items = user.get(ItemRewriter.class);
        var step = plan(results, grid, firstGridSlot, amounts, inventory, items, action, button);
        if (step == null) {
            return false;
        }
        final var hud = inventory.getHudContainer();
        final var player = inventory.getInventoryContainer();
        final var beforeHud = hud.copy();
        final var beforePlayer = player.copy();
        final var beforeOwner = owner == player ? null : owner.copy();
        final var batch = new ArrayList<InventoryRequestStorage>();
        final boolean wasPredicting = requests.isPredictingClick();
        requests.setPredictingClick(true);
        try {
            do {
                final int id = requests.nextRequestId();
                final var request = new ItemStackRequestInfo(id, step.actions(craftActions.apply(step.crafts()), results.size(), id),
                        List.of(), TextProcessingEventOrigin.unknown);
                final var storage = new InventoryRequestStorage(request, revision, hud.copy(),
                        owner == player ? List.of(player.copy()) : List.of(owner.copy(), player.copy()));
                step.apply(id);
                updateOutput.run();
                storage.capturePrediction(inventory);
                batch.add(storage);
                // Native 1.26.60 queues the remaining stack-sized crafts before sending any response.
                step = action == ContainerInput.QUICK_MOVE
                        ? plan(results, grid, firstGridSlot, amounts, inventory, items, action, button) : null;
            } while (step != null);
            requests.sendCraftingBatch(batch);
            refreshOutput.run();
        } catch (final RuntimeException error) {
            hud.setItems(beforeHud.getItems());
            player.setItems(beforePlayer.getItems());
            if (beforeOwner != null) {
                owner.setItems(beforeOwner.getItems());
            }
            refreshOutput.run();
            throw error;
        } finally {
            requests.setPredictingClick(wasPredicting);
        }
        return true;
    }

    private static Step plan(final List<BedrockItem> results, final Container grid, final int firstGridSlot,
                             final int[] amounts, final InventoryTracker inventory, final ItemRewriter items,
                             final ContainerInput action, final int button) {
        final boolean toInventory = action == ContainerInput.QUICK_MOVE;
        if (results.isEmpty() || results.size() > 256 || amounts.length == 0) {
            return null;
        }
        for (final var result : results) {
            if (result.isEmpty() || items.maxStackSize(result) <= 0) {
                return null;
            }
        }
        final var primary = results.getFirst();
        final int maximum = Math.min(255, items.maxStackSize(primary));
        if (primary.amount() > maximum) {
            return null;
        }
        int crafts = toInventory ? maximum / primary.amount() : 1;
        boolean ingredient = false;
        for (int index = 0; index < amounts.length; index++) {
            final int required = amounts[index];
            if (required < 0) {
                return null;
            }
            if (required != 0) {
                ingredient = true;
                final var item = grid.getItem(firstGridSlot + index);
                if (item.isEmpty() || item.netId() == null || item.netId() == 0) {
                    return null;
                }
                crafts = Math.min(crafts, item.amount() / required);
            }
        }
        if (!ingredient || crafts == 0) {
            return null;
        }
        final var player = inventory.getInventoryContainer();
        final var primaryStack = primary.copy();
        primaryStack.setAmount(maximum);
        final var target = action == ContainerInput.SWAP ? new Slot(player, button) : new Slot(inventory.getHudContainer(), 0);
        if (toInventory) {
            int capacity = 0;
            for (int index = 0; index < player.size(); index++) {
                final var previous = player.getItem(index);
                final int room = previous.isEmpty() ? maximum
                        : previous.netId() != null && previous.netId() != 0 && items.canMerge(primary, previous) ? maximum - previous.amount() : 0;
                if (room > 0 && player.canPlaceItem(index, primaryStack, room)) {
                    capacity += room;
                }
            }
            crafts = Math.min(crafts, capacity / primary.amount());
            if (crafts == 0) {
                return null;
            }
        } else if (action == ContainerInput.THROW) {
            if (!target.item().isEmpty()) {
                return null;
            }
        } else {
            final var previous = target.item();
            if (primary.amount() > maximum - previous.amount() || !previous.isEmpty()
                    && (previous.netId() == null || previous.netId() == 0 || !items.canMerge(primary, previous))
                    || !target.container.canPlaceItem(target.index, primary, primary.amount())) {
                return null;
            }
        }
        final var changes = new LinkedHashMap<Slot, BedrockItem>();
        final var consumption = new ArrayList<Transfer>();
        for (int index = 0; index < amounts.length; index++) {
            if (amounts[index] == 0) {
                continue;
            }
            final var slot = new Slot(grid, firstGridSlot + index);
            final int count = amounts[index] * crafts;
            if (!grid.canDiscardItem(slot.index, count)) {
                return null;
            }
            consumption.add(new Transfer(slot, count));
            final var next = slot.item().copy();
            next.setAmount(next.amount() - count);
            changes.put(slot, next.isEmpty() ? BedrockItem.empty() : next);
        }
        final var outputs = new ArrayList<Output>();
        for (int resultSlot = 0; resultSlot < results.size(); resultSlot++) {
            final var result = results.get(resultSlot);
            if (resultSlot == 0 && !toInventory) {
                if (action == ContainerInput.THROW) {
                    outputs.add(new Output(0, List.of(), false, result.amount()));
                    continue;
                }
                final var previous = target.item();
                final var next = previous.isEmpty() ? result.copy() : previous.copy();
                next.setAmount(previous.amount() + result.amount());
                changes.put(target, next);
                outputs.add(new Output(0, List.of(new Transfer(target, result.amount())), true, 0));
                continue;
            }
            final int resultMaximum = Math.min(255, items.maxStackSize(result));
            final var stack = result.copy();
            stack.setAmount(resultMaximum);
            int pending = result.amount() * crafts;
            while (pending > 0) {
                int remaining = Math.min(pending, resultMaximum);
                pending -= remaining;
                final var placements = new ArrayList<Transfer>();
                for (final boolean merge : new boolean[] {true, false}) {
                    for (int index = 0; index < player.size() && remaining > 0; index++) {
                        final var slot = new Slot(player, index);
                        final var previous = changes.getOrDefault(slot, slot.item());
                        if (merge ? previous.isEmpty() || (previous.netId() == null || previous.netId() == 0) && !changes.containsKey(slot)
                                || !items.canMerge(result, previous) : !previous.isEmpty()) {
                            continue;
                        }
                        final int count = Math.min(remaining, resultMaximum - previous.amount());
                        if (count <= 0 || !player.canPlaceItem(index, stack, count)) {
                            continue;
                        }
                        final var next = previous.isEmpty() ? result.copy() : previous.copy();
                        next.setAmount(previous.amount() + count);
                        changes.put(slot, next);
                        placements.add(new Transfer(slot, count));
                        remaining -= count;
                    }
                }
                if (resultSlot == 0 && remaining != 0) {
                    return null;
                }
                outputs.add(new Output(resultSlot, List.copyOf(placements), false, remaining));
            }
        }
        return new Step(crafts, List.copyOf(consumption), List.copyOf(outputs), changes);
    }

    private record Slot(Container container, int index) {

        BedrockItem item() {
            return this.container.getItem(this.index);
        }

        ItemStackRequestSlotInfo reference(final int networkId) {
            return this.container.requestSlotInfo(this.index, networkId);
        }
    }

    private record Transfer(Slot slot, int count) { }

    private record Output(int resultSlot, List<Transfer> placements, boolean take, int dropped) { }

    private record Step(int crafts, List<Transfer> consumption, List<Output> outputs,
                        Map<Slot, BedrockItem> changes) {

        List<ItemStackRequestAction> actions(final List<ItemStackRequestAction> craftActions, final int outputCount, final int id) {
            final var actions = new ArrayList<>(craftActions);
            final var mutated = new HashSet<Slot>();
            for (final var transfer : this.consumption) {
                actions.add(new ItemStackRequestAction.ConsumeAction(transfer.count, transfer.slot.reference(transfer.slot.item().netId())));
                mutated.add(transfer.slot);
            }
            final var created = new ItemStackRequestSlotInfo(new FullContainerName(ContainerEnumName.CreatedOutputContainer, null), (byte) 50, id);
            for (final var output : this.outputs) {
                if (outputCount > 1) {
                    actions.add(new ItemStackRequestAction.CreateAction(output.resultSlot));
                }
                for (final var transfer : output.placements) {
                    final var slot = transfer.slot;
                    final int netId = mutated.contains(slot) ? id : slot.item().isEmpty() ? 0 : slot.item().netId();
                    actions.add(output.take
                            ? new ItemStackRequestAction.TakeAction(transfer.count, created, slot.container.takeSlotInfo(slot.index, netId))
                            : new ItemStackRequestAction.PlaceAction(transfer.count, created, slot.reference(netId)));
                    mutated.add(slot);
                }
                if (output.dropped != 0) {
                    actions.add(new ItemStackRequestAction.DropAction(output.dropped, created, false));
                }
            }
            return List.copyOf(actions);
        }

        void apply(final int id) {
            this.changes.forEach((slot, item) -> {
                final var next = item.copy();
                if (!next.isEmpty()) {
                    next.setNetId(id);
                }
                slot.container.setItem(slot.index, next);
            });
        }
    }

}
