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
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;

import java.util.ArrayList;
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
            case INVENTORY -> menu instanceof InventoryContainer;
            case CONTAINER -> menu instanceof ChestContainer chest && !chest.logical();
            case HOPPER, DISPENSER, DROPPER, MINECART_HOPPER, MINECART_CHEST, CHEST_BOAT -> true;
            default -> false;
        };
    }

    void snapshot(final Container container) {
        // A player screen can share the permanent inventory under a temporary window ID.
        final Container physical = container instanceof InventoryContainer ? this.inventory.getInventoryContainer() : container;
        this.before.computeIfAbsent(physical, Container::copy);
    }

    boolean send(final UserConnection user, final boolean drop) {
        final List<InventoryActionData> actions = new ArrayList<>();
        for (final var entry : this.before.entrySet()) {
            final Container container = entry.getKey();
            final BedrockItem[] previous = entry.getValue().getItems();
            final BedrockItem[] current = container.getItems();
            for (int slot = 0; slot < previous.length; slot++) {
                if (previous[slot].equals(current[slot])) {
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
        // Keep the source before the destinations, including a cursor pickup from a chest.
        actions.sort((a, b) -> Boolean.compare(a.fromItem().amount() < a.toItem().amount(),
                b.fromItem().amount() < b.toItem().amount()));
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
