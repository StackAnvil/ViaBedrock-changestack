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
package net.raphimc.viabedrock.api.model.container.player;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;

import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.model.container.CraftingPlacement;
import net.raphimc.viabedrock.api.model.container.NativeCraftingOutput;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerID;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.TextProcessingEventOrigin;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestSlotInfo;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.packet.ClientPlayerPackets;
import net.raphimc.viabedrock.protocol.storage.CraftingDataStorage;
import net.raphimc.viabedrock.protocol.storage.CraftingDataTracker;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.util.List;

public class InventoryContainer extends Container {

    private byte selectedHotbarSlot = 0;
    private PendingSelection pendingSelection;
    private BedrockItem craftingPreview = BedrockItem.empty();

    public InventoryContainer(final UserConnection user) {
        super(
                user,
                (byte) ContainerID.CONTAINER_ID_INVENTORY.getValue(),
                ContainerType.INVENTORY,
                null,
                null,
                36);
    }

    public InventoryContainer(
            final UserConnection user,
            final byte containerId,
            final BlockPosition position,
            final InventoryContainer inventoryContainer) {
        super(user, containerId, position, inventoryContainer);
        this.selectedHotbarSlot = inventoryContainer.selectedHotbarSlot;
        this.craftingPreview = inventoryContainer.craftingPreview.copy();
    }

    @Override
    public FullContainerName getFullContainerName(final int slot) {
        return new FullContainerName(ContainerEnumName.CombinedHotbarAndInventoryContainer, null);
    }

    // Direct clicks name the visible section. Automatic transfers can target the combined inventory.
    @Override
    protected ItemStackRequestSlotInfo cursorSlotInfo(final int slot, final int stackNetworkId) {
        final var section = slot < 9 ? ContainerEnumName.HotbarContainer : ContainerEnumName.InventoryContainer;
        return new ItemStackRequestSlotInfo(new FullContainerName(section, null), (byte) this.requestSlot(slot), stackNetworkId);
    }

    @Override
    public ItemStackRequestSlotInfo takeSlotInfo(final int slot, final int stackNetworkId) {
        if (slot >= 0 && slot < 9) {
            return new ItemStackRequestSlotInfo(new FullContainerName(ContainerEnumName.HotbarContainer, null),
                    (byte) this.requestSlot(slot), stackNetworkId);
        }
        return super.takeSlotInfo(slot, stackNetworkId);
    }

    @Override
    public boolean ownsBedrockSlot(final FullContainerName name, final int slot) {
        if (slot < 0 || slot >= this.size() || name == null || name.dynamicId() != null) {
            return false;
        }
        return switch (name.name()) {
            case InventoryContainer, HotbarContainer, CombinedHotbarAndInventoryContainer -> true;
            default -> false;
        };
    }

    @Override
    public int bedrockSlot(final int javaSlot) {
        return javaSlot >= 36 && javaSlot < 45 ? javaSlot - 36 : javaSlot;
    }

    @Override
    public boolean handleClick(final int revision, final short javaSlot, final byte button,
            final ContainerInput action) {
        if (javaSlot == 0) {
            return this.handleCraftingOutput(revision, button, action);
        }
        final HudContainer hud = this.user.get(InventoryTracker.class).getHudContainer();
        final BedrockItem[] previous = new BedrockItem[4];
        for (int index = 0; index < previous.length; index++) {
            previous[index] = hud.getItem(28 + index).copy();
        }
        final boolean handled = super.handleClick(revision, javaSlot, button, action);
        if (handled) {
            for (int index = 0; index < previous.length; index++) {
                if (!previous[index].equals(hud.getItem(28 + index))) {
                    this.refreshCraftingOutput();
                    break;
                }
            }
        }
        return handled;
    }

    @Override
    public Item[] getJavaItems() {
        final InventoryTracker inventoryTracker = this.user.get(InventoryTracker.class);
        final Item[] inventoryItems = super.getJavaItems();
        final Item[] armorItems = inventoryTracker.getArmorContainer().getActualJavaItems();
        final Item[] offhandItems = inventoryTracker.getOffhandContainer().getActualJavaItems();
        final Container hudContainer = inventoryTracker.getHudContainer();

        final Item[] combinedItems = StructuredItem.emptyArray(46);
        combinedItems[0] = this.user.get(ItemRewriter.class)
                .javaItem(inventoryTracker.getInventoryContainer().craftingPreview);
        System.arraycopy(armorItems, 0, combinedItems, 5, armorItems.length);
        System.arraycopy(inventoryItems, 9, combinedItems, 9, 27);
        System.arraycopy(inventoryItems, 0, combinedItems, 36, 9);
        System.arraycopy(offhandItems, 0, combinedItems, 45, offhandItems.length);
        for (int i = 0; i < 4; i++) {
            combinedItems[1 + i] = hudContainer.getJavaItem(28 + i);
        }
        return combinedItems;
    }

    @Override
    public boolean setItems(BedrockItem[] items) {
        if (items.length != this.size()) {
            final BedrockItem[] newItems = this.getItems();
            System.arraycopy(items, 0, newItems, 0, Math.min(items.length, newItems.length));
            items = newItems;
        }
        return super.setItems(items);
    }

    @Override
    public int javaSlot(final int slot) {
        if (slot < 9) {
            return 36 + slot;
        } else {
            return super.javaSlot(slot);
        }
    }

    @Override
    public byte javaContainerId() {
        return (byte) ContainerID.CONTAINER_ID_INVENTORY.getValue();
    }

    public void refreshCraftingOutput() {
        this.updateCraftingOutput();
        PacketFactory.sendJavaContainerSetContent(this.user, this);
    }

    public void updateCraftingOutput() {
        final CraftingDataTracker recipes = this.user.get(CraftingDataTracker.class);
        if (recipes == null) {
            return;
        }
        final CraftingDataTracker.RecipeMatch match = recipes.getRecipeMatch(this);
        final BedrockItem result = match == null ? BedrockItem.empty() : match.preview();
        this.craftingPreview = result.copy();
        final InventoryContainer inventory = this.user.get(InventoryTracker.class).getInventoryContainer();
        if (inventory != this) {
            inventory.craftingPreview = result.copy();
        }
    }

    public boolean handleRecipePlacement(final CraftingDataStorage recipe,
            final boolean maxItems) {
        final InventoryRequestTracker requests = this.user.get(InventoryRequestTracker.class);
        if (!requests.canStartRecipePlacement()) {
            return false;
        }
        final HudContainer hud = this.user.get(InventoryTracker.class).getHudContainer();
        final CraftingPlacement.Placement placement = CraftingPlacement.plan(recipe, 2, 28,
                hud, this, maxItems, this.user.get(ItemRewriter.class)::maxStackSize,
                (descriptor, item) -> descriptor.matchesItem(this.user, item));
        if (placement == null) {
            return false;
        }

        final ItemStackRequestInfo request = new ItemStackRequestInfo(
                requests.nextRequestId(), CraftingPlacement.actions(placement, hud, this),
                List.of(), TextProcessingEventOrigin.unknown);
        requests.addRequest(new InventoryRequestStorage(request, 0, hud.copy(),
                List.of(this.copy())));
        CraftingPlacement.apply(placement, hud, this);
        this.refreshCraftingOutput();
        PacketFactory.sendBedrockInventoryRequest(this.user, new ItemStackRequestInfo[] {request});
        return true;
    }

    private boolean handleCraftingOutput(final int revision, final byte button,
            final ContainerInput action) {
        if (action != ContainerInput.PICKUP && action != ContainerInput.QUICK_MOVE
                && action != ContainerInput.SWAP && action != ContainerInput.THROW) {
            return false;
        }
        final CraftingDataTracker.RecipeMatch match = this.user.get(CraftingDataTracker.class)
                .getRecipeMatch(this);
        if (match == null) {
            return false;
        }
        final var hud = this.user.get(InventoryTracker.class).getHudContainer();
        return NativeCraftingOutput.handle(this.user, this, hud, 28, match,
                revision, action, button, this::updateCraftingOutput, this::refreshCraftingOutput);
    }

    public byte getSelectedHotbarSlot() {
        return this.selectedHotbarSlot;
    }

    public BedrockItem getSelectedHotbarItem() {
        return this.getItem(this.selectedHotbarSlot);
    }

    public void sendSelectedHotbarSlotToClient() {
        final PacketWrapper setHeldSlot =
                PacketWrapper.create(ClientboundPackets26_4.SET_HELD_SLOT, this.user);
        setHeldSlot.write(Types.VAR_INT, (int) this.selectedHotbarSlot);
        setHeldSlot.send(BedrockProtocol.class);
    }

    @Override
    public void clearItems() {
        super.clearItems();
        this.updateMiningAttributes();
    }

    private void updateMiningAttributes() {
        final InventoryTracker inventory = this.user.get(InventoryTracker.class);
        if (inventory != null && inventory.getInventoryContainer() == this && inventory.getArmorContainer() != null) {
            inventory.getArmorContainer().updateAttributes(false);
        }
    }

    public boolean setSelectedHotbarSlot(final int slot) {
        if (slot < 0 || slot >= 9) {
            return false;
        }
        if (slot != this.selectedHotbarSlot) {
            final EntityTracker entities = this.user.get(EntityTracker.class);
            if (entities != null && entities.getClientPlayer() != null) {
                entities.getClientPlayer().foodUseFeed().interrupt();
            }
        }
        // A server burst may select several slots before Java reports one equipment change.
        // Returning to the original slot can leave Java with nothing to report.
        if (this.pendingSelection != null && slot == this.pendingSelection.previousSlot()) {
            this.pendingSelection = null;
        } else if (this.pendingSelection == null && slot != this.selectedHotbarSlot) {
            this.pendingSelection = new PendingSelection(this.selectedHotbarSlot, this.getSelectedHotbarItem());
        }
        this.selectedHotbarSlot = (byte) slot;
        this.updateMiningAttributes();
        return true;
    }

    public void setSelectedHotbarSlot(final int slot, final PacketWrapper mobEquipment) {
        final BedrockItem oldItem = this.pendingSelection == null ? this.getSelectedHotbarItem() : this.pendingSelection.previousItem();
        if (!this.setSelectedHotbarSlot(slot)) {
            mobEquipment.cancel();
            return;
        }
        final BedrockItem newItem = this.getItem(slot);
        this.onSelectedHotbarSlotChanged(oldItem, newItem, mobEquipment);
    }

    @Override
    protected void onSlotChanged(
            final int slot, final BedrockItem oldItem, final BedrockItem newItem) {
        super.onSlotChanged(slot, oldItem, newItem);
        if (slot == this.selectedHotbarSlot) {
            this.updateMiningAttributes();
        }
        if (slot == this.selectedHotbarSlot && !oldItem.equals(newItem)
                && !this.user.get(InventoryRequestTracker.class).isPredictingClick()) {
            final PacketWrapper mobEquipment =
                    PacketWrapper.create(ServerboundBedrockPackets.MOB_EQUIPMENT, this.user);
            this.onSelectedHotbarSlotChanged(oldItem, newItem, mobEquipment);
            mobEquipment.sendToServer(BedrockProtocol.class);
        }
    }

    private void onSelectedHotbarSlotChanged(
            final BedrockItem oldItem,
            final BedrockItem newItem,
            final PacketWrapper mobEquipment) {
        final BedrockItem previous = this.pendingSelection == null ? oldItem : this.pendingSelection.previousItem();
        // A different name, damage tag or enchantment changes the label, not the hovered actor.
        final boolean refresh = this.pendingSelection == null ? previous.isDifferent(newItem)
                : previous.identifier() != newItem.identifier() || previous.data() != newItem.data()
                || previous.hasBlockState() != newItem.hasBlockState() || previous.blockRuntimeId() != newItem.blockRuntimeId();
        this.pendingSelection = null;
        if (refresh) {
            final PacketWrapper interact = PacketWrapper.create(ServerboundBedrockPackets.INTERACT, this.user);
            ClientPlayerPackets.writeInteractUpdate(interact, this.user.get(EntityTracker.class).getClientPlayer());
            interact.sendToServer(BedrockProtocol.class);
        }
        mobEquipment.write(
                BedrockTypes.UNSIGNED_VAR_LONG,
                this.user
                        .get(EntityTracker.class)
                        .getClientPlayer()
                        .runtimeId()); // entity runtime id
        mobEquipment.write(this.user.get(ItemRewriter.class).newItemType(), newItem); // item
        mobEquipment.write(Types.BYTE, this.selectedHotbarSlot); // slot
        mobEquipment.write(Types.BYTE, this.selectedHotbarSlot); // selected slot
        mobEquipment.write(Types.BYTE, this.containerId); // container id
    }

    private record PendingSelection(byte previousSlot, BedrockItem previousItem) {
    }

}
