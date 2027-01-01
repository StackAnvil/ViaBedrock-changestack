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
package net.raphimc.viabedrock.api.model.container;

import com.viaversion.viaversion.api.connection.UserConnection;
import net.raphimc.viabedrock.api.model.container.block.FurnaceContainer;
import net.raphimc.viabedrock.api.model.container.block.GrindstoneContainer;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ComplexInventoryTransaction_Type;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerID;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.InventorySourceFlags;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.InventorySourceType;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.inventory.BedrockInventoryTransaction;
import net.raphimc.viabedrock.protocol.model.inventory.InventoryActionData;
import net.raphimc.viabedrock.protocol.model.inventory.InventorySource;
import net.raphimc.viabedrock.protocol.model.inventory.InventoryTransactionData;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;

import net.pistonmaster.stackanvil.inventory.InventoryPlacement;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Client-authoritative storage clicks send the old and new stack of each changed physical slot. */
final class LegacyStorageClick {

    private final InventoryTracker inventory;
    private final Map<Container, Container> before = new LinkedHashMap<>();
    private boolean sent;

    LegacyStorageClick(final InventoryTracker inventory, final Container cursor) {
        this.inventory = inventory;
        this.before.put(inventory.getHudContainer(), cursor);
    }

    static boolean applies(final UserConnection user, final Container menu) {
        final GameSessionStorage game = user.get(GameSessionStorage.class);
        if (game == null || game.isInventoryServerAuthoritative()) {
            return false;
        }
        // Logical windows, crafting results and dynamic bundle contents have no physical container address.
        return switch (menu.type()) {
            case FURNACE, BLAST_FURNACE, SMOKER -> menu instanceof FurnaceContainer;
            case GRINDSTONE -> menu instanceof GrindstoneContainer;
            case INVENTORY -> menu instanceof InventoryContainer;
            case CONTAINER -> menu instanceof ChestContainer chest && !chest.logical();
            case HOPPER, DISPENSER, DROPPER, MINECART_HOPPER, MINECART_CHEST, CHEST_BOAT -> true;
            default -> false;
        };
    }

    static void returnInputs(final UserConnection user, final Container menu, final int[] inputs) {
        final var player = user.get(InventoryTracker.class).getInventoryContainer();
        final var target = new InventorySource(InventorySourceType.Container_Inventory,
                player.containerId(), InventorySourceFlags.No_Flag);
        final var ui = new InventorySource(InventorySourceType.Container_Inventory,
                ContainerID.CONTAINER_ID_PLAYER_ONLY_UI.getValue(), InventorySourceFlags.No_Flag);
        final BedrockItem[] before = player.getItems();
        BedrockItem[] contents = before;
        try {
            // Native closes the lower input first. Each return names the destination before the UI slot.
            for (int i = inputs.length - 1; i >= 0; i--) {
                final int slot = inputs[i];
                final BedrockItem item = menu.getItem(slot);
                if (item.isEmpty()) {
                    continue;
                }
                final var returned = InventoryPlacement.returnLegacyInput(item, contents, user.get(ItemRewriter.class)::maxStackSize);
                final var actions = new ArrayList<InventoryActionData>();
                for (final var transfer : returned.transfers()) {
                    final int destination = transfer.destination();
                    actions.add(new InventoryActionData(target, destination, contents[destination], returned.inventory()[destination]));
                }
                if (returned.dropped() > 0) {
                    final BedrockItem dropped = item.copy();
                    dropped.setAmount(returned.dropped());
                    actions.add(new InventoryActionData(new InventorySource(InventorySourceType.World_Interaction,
                            ContainerID.CONTAINER_ID_NONE.getValue(), InventorySourceFlags.No_Flag), 0, BedrockItem.empty(), dropped));
                }
                actions.add(new InventoryActionData(ui, slot, item, BedrockItem.empty()));
                PacketFactory.sendBedrockInventoryTransaction(user, new BedrockInventoryTransaction(0, List.of(), actions,
                        ComplexInventoryTransaction_Type.NormalTransaction, new InventoryTransactionData.NormalTransactionData()));
                contents = returned.inventory();
                menu.setItem(slot, BedrockItem.empty());
            }
        } finally {
            // Publish the selected hotbar item only after all successful returns.
            if (contents != before) {
                player.setItems(contents);
            }
        }
    }

    void snapshot(final Container container) {
        // A player screen can share the permanent inventory under a temporary window ID.
        final Container physical = container instanceof InventoryContainer ? this.inventory.getInventoryContainer() : container;
        this.before.computeIfAbsent(physical, Container::copy);
    }

    boolean send(final UserConnection user, final boolean drop) {
        final List<InventoryActionData> actions = new ArrayList<>();
        FurnaceContainer furnace = null;
        for (final var entry : this.before.entrySet()) {
            final Container container = entry.getKey();
            if (container instanceof FurnaceContainer cooking) {
                if (this.inventory.getCurrentContainer() != cooking) {
                    return false;
                }
                furnace = cooking;
            }
            final BedrockItem[] previous = entry.getValue().getItems();
            final BedrockItem[] current = container.getItems();
            for (int slot = 0; slot < previous.length; slot++) {
                if (previous[slot].equals(current[slot])) {
                    continue;
                }
                if (container instanceof GrindstoneContainer) {
                    // The preview has no physical stack until the player takes it.
                    if (slot != 2) {
                        final var source = new InventorySource(InventorySourceType.Container_Inventory,
                                ContainerID.CONTAINER_ID_PLAYER_ONLY_UI.getValue(), InventorySourceFlags.No_Flag);
                        actions.add(new InventoryActionData(source, container.bedrockSlot(slot), previous[slot], current[slot]));
                    }
                    continue;
                }
                if (container == this.inventory.getHudContainer() && slot != 0) {
                    return false;
                }
                final var source = new InventorySource(InventorySourceType.Container_Inventory,
                        container.containerId(), InventorySourceFlags.No_Flag);
                actions.add(new InventoryActionData(source, slot, previous[slot], current[slot]));
            }
        }
        if (drop && actions.size() == 1) {
            final InventoryActionData source = actions.getFirst();
            final BedrockItem dropped = source.fromItem().copy();
            dropped.setAmount(dropped.amount() - source.toItem().amount());
            actions.add(new InventoryActionData(new InventorySource(InventorySourceType.World_Interaction,
                    ContainerID.CONTAINER_ID_NONE.getValue(), InventorySourceFlags.No_Flag), 0, BedrockItem.empty(), dropped));
        }
        if (actions.size() < 2) {
            return false;
        }
        if (furnace != null) {
            // The player inventory precedes the furnace, and the cursor follows both.
            actions.sort(Comparator.comparingInt(action -> action.source().containerId()));
            final BedrockItem output = this.before.get(furnace).getItem(2);
            final int taken = output.amount() - furnace.getItem(2).amount();
            if (taken > 0 && furnace.isBlockBound()) {
                final var actor = user.get(ChunkTracker.class).getBlockEntity(furnace.position());
                final int earned = LegacyFurnaceExperience.forTake(user.get(ItemRewriter.class), output, taken);
                final int stored = actor == null ? 0 : LegacyFurnaceExperience.collectStored(actor.tag());
                // Even a zero roll precedes the physical transaction.
                PacketFactory.sendBedrockExperienceOrb(user, earned + stored);
            }
        } else {
            // Keep the source before the destinations, including a cursor pickup from a chest.
            actions.sort((a, b) -> Boolean.compare(a.fromItem().amount() < a.toItem().amount(),
                    b.fromItem().amount() < b.toItem().amount()));
        }
        PacketFactory.sendBedrockInventoryTransaction(user, new BedrockInventoryTransaction(0, List.of(), actions,
                ComplexInventoryTransaction_Type.NormalTransaction, new InventoryTransactionData.NormalTransactionData()));
        this.sent = true;
        return true;
    }

    void rollbackUnlessSent() {
        if (!this.sent) {
            this.before.forEach(Container::restoreItems);
        }
    }

}
