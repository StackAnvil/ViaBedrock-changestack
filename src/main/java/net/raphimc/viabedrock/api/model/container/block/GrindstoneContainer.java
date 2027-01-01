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
package net.raphimc.viabedrock.api.model.container.block;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.libs.mcstructs.text.TextComponent;

import net.raphimc.viabedrock.api.model.container.InputContainer;
import net.raphimc.viabedrock.api.model.container.ResultDestination;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ComplexInventoryTransaction_Type;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerID;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.InventorySourceFlags;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.InventorySourceType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.TextProcessingEventOrigin;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.data.generated.bedrock.CustomBlockTags;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.model.inventory.BedrockInventoryTransaction;
import net.raphimc.viabedrock.protocol.model.inventory.InventoryActionData;
import net.raphimc.viabedrock.protocol.model.inventory.InventorySource;
import net.raphimc.viabedrock.protocol.model.inventory.InventoryTransactionData;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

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

        final var game = this.user.get(GameSessionStorage.class);
        final boolean legacy = game != null && !game.isInventoryServerAuthoritative();
        if (this.items[2].isEmpty() || !this.canConsume(16, legacy) || !this.canConsume(17, legacy)) {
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
        final var destination = ResultDestination.find(inventory, result, items.maxStackSize(result), button, action);
        if (destination == null) {
            return false;
        }

        final var requests = this.user.get(InventoryRequestTracker.class);
        if (legacy) {
            if (inventory.getCurrentContainer() != this) {
                return false;
            }
            this.takeLegacyResult(destination, result);
            this.setItems(new BedrockItem[]{BedrockItem.empty(), BedrockItem.empty(), BedrockItem.empty()});
            destination.predict(result, requests);
            return true;
        }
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
        actions.add(destination.transfer(id, 1));
        final var request = new ItemStackRequestInfo(id, actions, List.of(), TextProcessingEventOrigin.unknown);
        requests.addRequest(new InventoryRequestStorage(request, revision, inventory.getHudContainer().copy(), destination.snapshots(this)));
        this.setItems(new BedrockItem[]{BedrockItem.empty(), BedrockItem.empty(), BedrockItem.empty()});
        destination.predict(result, requests);
        PacketFactory.sendBedrockInventoryRequest(this.user, new ItemStackRequestInfo[]{request});
        return true;
    }

    private void takeLegacyResult(final ResultDestination destination, final BedrockItem result) {
        final var actions = new ArrayList<InventoryActionData>();
        final var ui = new InventorySource(InventorySourceType.Container_Inventory,
                ContainerID.CONTAINER_ID_PLAYER_ONLY_UI.getValue(), InventorySourceFlags.No_Flag);
        for (int i = 0; i < 2; i++) {
            if (!this.items[i].isEmpty()) {
                actions.add(new InventoryActionData(ui, this.bedrockSlot(i), this.items[i], BedrockItem.empty()));
            }
        }
        if (destination.action() == ContainerInput.THROW) {
            final var world = new InventorySource(InventorySourceType.World_Interaction,
                    ContainerID.CONTAINER_ID_NONE.getValue(), InventorySourceFlags.No_Flag);
            actions.add(new InventoryActionData(world, 0, BedrockItem.empty(), result));
        } else {
            final var target = new InventorySource(InventorySourceType.Container_Inventory,
                    destination.target().containerId(), InventorySourceFlags.No_Flag);
            final BedrockItem current = destination.target().getItem(destination.slot());
            final BedrockItem placed = current.isEmpty() ? result.copy() : current.copy();
            placed.setAmount(current.amount() + result.amount());
            actions.add(new InventoryActionData(target, destination.slot(), current, placed));
        }

        // Native legacy transactions balance the physical changes against virtual slots in reverse order.
        actions.add(new InventoryActionData(virtualSlot(-12), 0, result, BedrockItem.empty()));
        for (int i = 1; i >= 0; i--) {
            if (!this.items[i].isEmpty()) {
                actions.add(new InventoryActionData(virtualSlot(-10 - i), 0, BedrockItem.empty(), this.items[i]));
            }
        }
        final int cost = GrindstoneRules.enchantmentCost(this.items[0]) + GrindstoneRules.enchantmentCost(this.items[1]);
        if (cost > 0) {
            final int half = (cost + 1) / 2;
            PacketFactory.sendBedrockExperienceOrb(this.user, half + ThreadLocalRandom.current().nextInt(half));
        }
        PacketFactory.sendBedrockInventoryTransaction(this.user, new BedrockInventoryTransaction(0, List.of(), actions,
                ComplexInventoryTransaction_Type.NormalTransaction, new InventoryTransactionData.NormalTransactionData()));
    }

    private static InventorySource virtualSlot(final int id) {
        return new InventorySource(InventorySourceType.Non_Implemented_Feature_TODO, id, InventorySourceFlags.No_Flag);
    }

    private boolean canConsume(final int slot, final boolean legacy) {
        final BedrockItem item = this.getItem(slot);
        return item.isEmpty() || item.amount() == 1 && (legacy || item.netId() != null && item.netId() != 0)
                && this.canDiscardItem(slot, 1);
    }

}
