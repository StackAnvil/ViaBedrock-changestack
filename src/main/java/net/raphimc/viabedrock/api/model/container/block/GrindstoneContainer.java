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
package net.raphimc.viabedrock.api.model.container.block;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.libs.mcstructs.text.TextComponent;

import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.model.container.InputContainer;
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
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;

import java.util.ArrayList;
import java.util.List;

public class GrindstoneContainer extends InputContainer {

    // The native client returns these inputs to the player inventory before it closes the screen.
    private static final int[] INPUTS = {16, 17};

    public GrindstoneContainer(
            final UserConnection user, final byte containerId, final TextComponent title, final BlockPosition position) {
        super(
                user,
                containerId,
                ContainerType.GRINDSTONE,
                title,
                position,
                3,
                CustomBlockTags.GRINDSTONE);
    }

    @Override
    protected int[] inputSlots() {
        return INPUTS;
    }

    @Override
    public FullContainerName getFullContainerName(final int slot) {
        return switch (slot) {
            case 16 -> new FullContainerName(ContainerEnumName.GrindstoneInputContainer, null);
            case 17 -> new FullContainerName(ContainerEnumName.GrindstoneAdditionalContainer, null);
            case 50 -> new FullContainerName(ContainerEnumName.GrindstoneResultPreviewContainer, null);
            default -> throw new IllegalArgumentException("Invalid slot index: " + slot);
        };
    }

    @Override
    public int javaSlot(final int slot) {
        return switch (slot) {
            case 16 -> 0;
            case 17 -> 1;
            case 50 -> 2;
            default -> super.javaSlot(slot);
        };
    }

    @Override
    public int bedrockSlot(final int slot) {
        return switch (slot) {
            case 0 -> 16;
            case 1 -> 17;
            case 2 -> 50;
            default -> super.bedrockSlot(slot);
        };
    }

    @Override
    protected int itemIndex(final int slot) {
        return slot == 50 ? 2 : slot - 16;
    }

    @Override
    public boolean canPlaceItem(final int slot, final BedrockItem item, final int amount) {
        return slot != 50 && super.canPlaceItem(slot, item, amount)
                && (item.isEmpty() || amount == 1 && GrindstoneRules.accepts(item, this.user.get(ItemRewriter.class)));
    }

    @Override
    public boolean canTakeItem(final int slot, final int amount) {
        // Only a craft can take the preview, including during drag and collect-all operations.
        return slot != 50 && super.canTakeItem(slot, amount);
    }

    @Override
    protected void onSlotChanged(final int index, final BedrockItem previous, final BedrockItem item) {
        if (index < 2) {
            final BedrockItem result = GrindstoneRules.preview(this.items[0], this.items[1], this.user.get(ItemRewriter.class));
            if (!result.equals(this.items[2])) {
                this.items[2] = result;
                PacketFactory.sendJavaContainerSetContent(this.user, this);
            }
        }
    }

    @Override
    public boolean handleClick(final int revision, final short javaSlot, final byte button, final ContainerInput action) {
        if (javaSlot != 2) {
            return super.handleClick(revision, javaSlot, button, action);
        }

        final boolean supported = switch (action) {
            case PICKUP, QUICK_MOVE, THROW -> button == 0 || button == 1;
            case SWAP -> button >= 0 && button < 9;
            default -> false;
        };
        if (!supported || this.items[2].isEmpty() || !this.canConsume(16) || !this.canConsume(17)) {
            return false;
        }

        final var inventory = this.user.get(InventoryTracker.class);
        final var items = this.user.get(ItemRewriter.class);
        final BedrockItem first = this.items[0];
        final BedrockItem second = this.items[1];
        final BedrockItem result = GrindstoneRules.preview(first, second, items);
        if (result.isEmpty() || result.isDifferent(this.items[2])) {
            return false;
        }
        final boolean toInventory = action == ContainerInput.QUICK_MOVE || action == ContainerInput.SWAP;
        final boolean drop = action == ContainerInput.THROW;
        final Container target = toInventory ? inventory.getInventoryContainer() : inventory.getHudContainer();
        final int maximum = items.maxStackSize(result);
        final int destination = switch (action) {
            case QUICK_MOVE -> destination(target, result, maximum);
            case SWAP -> button;
            default -> 0;
        };
        if (destination < 0) {
            return false;
        }
        final BedrockItem current = target.getItem(destination);
        if (!current.isEmpty() && (drop || current.netId() == null || current.netId() == 0
                || current.isDifferent(result) || current.amount() >= maximum)) {
            return false;
        }

        final var requests = this.user.get(InventoryRequestTracker.class);
        final int id = requests.nextRequestId();
        final var actions = new ArrayList<ItemStackRequestAction>();
        final int inputId = first.isEmpty() ? second.netId() : first.netId();
        final int cost = result.tag() == null ? 0 : result.tag().getInt("RepairCost");
        actions.add(new ItemStackRequestAction.CraftRepairAndDisenchantAction(inputId, 1, cost));
        actions.add(new ItemStackRequestAction.CraftResultsDeprecatedAction(List.of(result.copy()), 1));
        if (!first.isEmpty()) {
            actions.add(new ItemStackRequestAction.ConsumeAction(1, this.requestSlotInfo(16, first.netId())));
        }
        if (!second.isEmpty()) {
            actions.add(new ItemStackRequestAction.ConsumeAction(1, this.requestSlotInfo(17, second.netId())));
        }
        final var source = new ItemStackRequestSlotInfo(new FullContainerName(ContainerEnumName.CreatedOutputContainer, null), (byte) 50, id);
        if (drop) {
            actions.add(new ItemStackRequestAction.DropAction(1, source, false));
        } else {
            final var to = target.requestSlotInfo(destination, current.isEmpty() ? 0 : current.netId());
            actions.add(toInventory ? new ItemStackRequestAction.PlaceAction(1, source, to) : new ItemStackRequestAction.TakeAction(1, source, to));
        }
        final var request = new ItemStackRequestInfo(id, actions, List.of(), TextProcessingEventOrigin.unknown);
        requests.addRequest(new InventoryRequestStorage(request, revision, inventory.getHudContainer().copy(),
                toInventory ? List.of(this.copy(), target.copy()) : List.of(this.copy())));
        final boolean wasPredicting = requests.isPredictingClick();
        requests.setPredictingClick(true);
        try {
            this.setItems(new BedrockItem[]{BedrockItem.empty(), BedrockItem.empty(), BedrockItem.empty()});
            if (!drop) {
                final BedrockItem placed = current.isEmpty() ? result.copy() : current.copy();
                placed.setAmount(current.amount() + 1);
                target.setItem(destination, placed);
            }
        } finally {
            requests.setPredictingClick(wasPredicting);
        }
        PacketFactory.sendBedrockInventoryRequest(this.user, new ItemStackRequestInfo[]{request});
        return true;
    }

    private boolean canConsume(final int slot) {
        final BedrockItem item = this.getItem(slot);
        return item.isEmpty() || item.amount() == 1 && item.netId() != null && item.netId() != 0 && this.canDiscardItem(slot, 1);
    }

    private static int destination(final Container inventory, final BedrockItem result, final int maximum) {
        int empty = -1;
        for (int slot = 0; slot < inventory.size(); slot++) {
            final BedrockItem item = inventory.getItem(slot);
            if (item.isEmpty()) {
                if (empty == -1) {
                    empty = slot;
                }
            } else if (item.netId() != null && item.netId() != 0 && !item.isDifferent(result) && item.amount() < maximum) {
                return slot;
            }
        }
        return empty;
    }

}
