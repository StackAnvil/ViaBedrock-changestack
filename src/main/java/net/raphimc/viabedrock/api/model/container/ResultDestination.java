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

import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestSlotInfo;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;

import java.util.List;

/** A workstation creates its entire output in one request. Check the destination before consuming anything. */
public record ResultDestination(Container target, int slot, ContainerInput action) {

    public static ResultDestination find(final InventoryTracker inventory, final BedrockItem result, final int maximum,
                                         final byte button, final ContainerInput action) {
        if (result.isEmpty() || result.amount() > maximum || button < 0 || button > (action == ContainerInput.SWAP ? 8 : 1)) {
            return null;
        }
        final int slot = switch (action) {
            case PICKUP, THROW -> 0;
            case QUICK_MOVE -> findSpace(inventory.getInventoryContainer(), result, maximum);
            case SWAP -> button;
            default -> -1;
        };
        if (slot < 0) {
            return null;
        }
        final Container target = action == ContainerInput.QUICK_MOVE || action == ContainerInput.SWAP
                ? inventory.getInventoryContainer() : inventory.getHudContainer();
        final BedrockItem current = target.getItem(slot);
        if (!current.isEmpty() && (action == ContainerInput.THROW || !canMerge(current, result, maximum))) {
            return null;
        }
        return new ResultDestination(target, slot, action);
    }

    private static int findSpace(final InventoryContainer inventory, final BedrockItem result, final int maximum) {
        int empty = -1;
        for (int slot = 0; slot < inventory.size(); slot++) {
            final BedrockItem current = inventory.getItem(slot);
            if (current.isEmpty()) {
                if (empty == -1) {
                    empty = slot;
                }
            } else if (canMerge(current, result, maximum)) {
                return slot;
            }
        }
        return empty;
    }

    private static boolean canMerge(final BedrockItem current, final BedrockItem result, final int maximum) {
        return current.netId() != null && current.netId() != 0 && !current.isDifferent(result)
                && current.amount() + result.amount() <= maximum;
    }

    public int space(final int maximum) {
        return maximum - this.target.getItem(this.slot).amount();
    }

    public List<Container> snapshots(final Container menu) {
        return this.target instanceof InventoryContainer ? List.of(menu.copy(), this.target.copy()) : List.of(menu.copy());
    }

    public ItemStackRequestAction transfer(final int requestId, final int count) {
        final var source = new ItemStackRequestSlotInfo(new FullContainerName(ContainerEnumName.CreatedOutputContainer, null), (byte) 50, requestId);
        if (this.action == ContainerInput.THROW) {
            return new ItemStackRequestAction.DropAction(count, source, false);
        }
        final BedrockItem current = this.target.getItem(this.slot);
        final int netId = current.isEmpty() ? 0 : current.netId();
        if (this.action == ContainerInput.QUICK_MOVE) {
            return new ItemStackRequestAction.PlaceAction(count, source, this.target.requestSlotInfo(this.slot, netId));
        }
        return new ItemStackRequestAction.TakeAction(count, source, this.target.takeSlotInfo(this.slot, netId));
    }

    public void predict(final BedrockItem result, final InventoryRequestTracker requests) {
        if (this.action == ContainerInput.THROW) {
            return;
        }
        final BedrockItem current = this.target.getItem(this.slot);
        final BedrockItem placed = current.isEmpty() ? result.copy() : current.copy();
        placed.setAmount(current.amount() + result.amount());
        // Selecting a hotbar destination must not announce an equipment change before the server creates the item.
        final boolean wasPredicting = requests.isPredictingClick();
        requests.setPredictingClick(true);
        try {
            this.target.setItem(this.slot, placed);
        } finally {
            requests.setPredictingClick(wasPredicting);
        }
    }

}
