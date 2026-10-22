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
package net.raphimc.viabedrock.api.model.container.dynamic;

import com.viaversion.nbt.tag.IntTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.util.Pair;

import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerID;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;

import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import org.apache.commons.lang3.math.Fraction;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class BundleContainer extends Container {

    private final FullContainerName containerName;
    private int selectedItem = -1;

    public BundleContainer(final UserConnection user, final FullContainerName containerName) {
        super(
                user,
                (byte) ContainerID.CONTAINER_ID_REGISTRY.getValue(),
                ContainerType.NONE,
                null,
                null,
                64);
        this.containerName = containerName;
    }

    @Override
    public FullContainerName getFullContainerName(final int slot) {
        return this.containerName;
    }

    @Override
    public Item getJavaItem(final int slot) {
        final Pair<Container, Integer> holdingContainer = this.findHoldingContainer();
        if (holdingContainer == null) {
            throw new IllegalStateException("Failed to find bundle in any container");
        }

        return holdingContainer.key().getJavaItem(holdingContainer.value());
    }

    @Override
    public Item[] getJavaItems() {
        final Pair<Container, Integer> holdingContainer = this.findHoldingContainer();
        if (holdingContainer == null) {
            throw new IllegalStateException("Failed to find bundle in any container");
        }

        return holdingContainer.key().getJavaItems();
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
        final Pair<Container, Integer> holdingContainer = this.findHoldingContainer();
        return holdingContainer == null ? -1 : holdingContainer.key().javaSlot(holdingContainer.value());
    }

    @Override
    public byte javaContainerId() {
        final Pair<Container, Integer> holdingContainer = this.findHoldingContainer();
        if (holdingContainer == null) {
            throw new IllegalStateException("Failed to find bundle in any container");
        }

        return holdingContainer.key().javaContainerId();
    }

    public Container javaHoldingContainer() {
        final Pair<Container, Integer> holdingContainer = this.findHoldingContainer();
        return holdingContainer == null ? null : holdingContainer.key();
    }

    public Item[] getJavaBundleItems() {
        return super.getJavaItems();
    }

    @Override
    public boolean ownsBedrockSlot(final FullContainerName name, final int slot) {
        return this.containerName.equals(name) && slot >= 0 && slot < this.size();
    }

    public static BundleContainer fromItem(final UserConnection user, final BedrockItem item) {
        if (item.isEmpty()) {
            return null;
        }
        // The mapped bundle tag contains the target's vanilla bundle variants.
        if (!user.get(ItemRewriter.class).isBundle(item)) {
            return null;
        }
        final FullContainerName name = storageContainerName(item);
        return name == null ? null : user.get(InventoryTracker.class).getDynamicContainer(name);
    }

    public void toggleSelectedItem(final int index) {
        this.selectedItem = index == this.selectedItem || index < 0 || index >= this.contentsSize() ? -1 : index;
    }

    public BedrockItem selectedItem(final boolean useSelection) {
        final int size = this.contentsSize();
        if (size == 0) {
            return BedrockItem.empty();
        }
        final int index = useSelection && this.selectedItem >= 0 && this.selectedItem < size ? this.selectedItem : 0;
        return this.getItem(size - index - 1);
    }

    public List<ItemStackRequestAction> insert(final Container source, final int sourceSlot) {
        final BedrockItem item = source.getItem(sourceSlot);
        if (item.isEmpty() || item.netId() == null) {
            return List.of();
        }
        final ItemRewriter rewriter = this.user.get(ItemRewriter.class);
        final String identifier = rewriter.getItems().inverse().get(item.identifier());
        if (identifier == null || identifier.equals("minecraft:shulker_box") || identifier.endsWith("_shulker_box")) {
            return List.of();
        }
        final Set<FullContainerName> visited = new HashSet<>();
        visited.add(this.containerName);
        final Fraction itemWeight = this.itemWeight(item, visited);
        final Fraction weight = this.weight(new HashSet<>());
        if (itemWeight == null || weight == null || itemWeight.compareTo(Fraction.ZERO) <= 0) {
            return List.of();
        }
        final int amount = Math.min(item.amount(), Math.max(0,
                Fraction.ONE.subtract(weight).divideBy(itemWeight).intValue()));
        if (amount == 0) {
            return List.of();
        }
        final int size = this.contentsSize();
        int destinationSlot = size;
        for (int slot = size - 1; slot >= 0; slot--) {
            if (!this.getItem(slot).isDifferent(item)) {
                destinationSlot = slot;
                break;
            }
        }
        if (destinationSlot == this.size()) {
            return List.of();
        }
        final List<ItemStackRequestAction> actions = new ArrayList<>();
        // Java moves a merged stack to the front of its reversed bundle contents.
        if (destinationSlot < size) {
            for (int slot = destinationSlot; slot < size - 1; slot++) {
                final BedrockItem moving = this.getItem(slot);
                final BedrockItem next = this.getItem(slot + 1);
                actions.add(new ItemStackRequestAction.SwapAction(this.requestSlotInfo(slot, moving.netId()),
                        this.requestSlotInfo(slot + 1, next.netId())));
                this.setItem(slot, next.copy());
                this.setItem(slot + 1, moving.copy());
            }
            destinationSlot = size - 1;
        }
        final BedrockItem previous = this.getItem(destinationSlot);
        final BedrockItem inserted = previous.isEmpty() ? item.copy() : previous.copy();
        inserted.setAmount(previous.amount() + amount);
        actions.add(new ItemStackRequestAction.PlaceAction(amount,
                source.requestSlotInfo(sourceSlot, item.netId()),
                this.requestSlotInfo(destinationSlot, previous.netId() == null ? 0 : previous.netId())));
        this.setItem(destinationSlot, inserted);
        final BedrockItem remainder = item.copy();
        remainder.setAmount(item.amount() - amount);
        source.setItem(sourceSlot, remainder.amount() == 0 ? BedrockItem.empty() : remainder);
        this.selectedItem = -1;
        return actions;
    }

    public List<ItemStackRequestAction> extract(final Container destination, final int destinationSlot,
                                                final boolean useSelection) {
        final BedrockItem extracted = this.selectedItem(useSelection);
        if (extracted.isEmpty() || extracted.netId() == null || !destination.getItem(destinationSlot).isEmpty()) {
            return List.of();
        }
        final int size = this.contentsSize();
        final int index = useSelection && this.selectedItem >= 0 && this.selectedItem < size ? this.selectedItem : 0;
        final int slot = size - index - 1;
        final List<ItemStackRequestAction> actions = new ArrayList<>();
        actions.add(new ItemStackRequestAction.TakeAction(extracted.amount(), this.requestSlotInfo(slot, extracted.netId()),
                destination.requestSlotInfo(destinationSlot, 0)));
        destination.setItem(destinationSlot, extracted.copy());
        this.setItem(slot, BedrockItem.empty());
        for (int next = slot + 1; next < size; next++) {
            final BedrockItem moving = this.getItem(next);
            actions.add(new ItemStackRequestAction.PlaceAction(moving.amount(), this.requestSlotInfo(next, moving.netId()),
                    this.requestSlotInfo(next - 1, 0)));
            this.setItem(next - 1, moving.copy());
            this.setItem(next, BedrockItem.empty());
        }
        this.selectedItem = -1;
        return actions;
    }

    private int contentsSize() {
        int size = 0;
        while (size < this.size() && !this.getItem(size).isEmpty()) {
            size++;
        }
        return size;
    }

    private Fraction weight(final Set<FullContainerName> visited) {
        if (!visited.add(this.containerName)) {
            return null;
        }
        Fraction weight = Fraction.ZERO;
        for (final BedrockItem item : this.items) {
            if (!item.isEmpty()) {
                final Fraction itemWeight = this.itemWeight(item, visited);
                if (itemWeight == null) {
                    return null;
                }
                weight = weight.add(itemWeight.multiplyBy(Fraction.getFraction(item.amount(), 1)));
            }
        }
        visited.remove(this.containerName);
        return weight;
    }

    private Fraction itemWeight(final BedrockItem item, final Set<FullContainerName> visited) {
        final FullContainerName name = storageContainerName(item);
        if (this.user.get(ItemRewriter.class).isBundle(item) && name == null) {
            return null;
        }
        if (name != null) {
            final BundleContainer nested = fromItem(this.user, item);
            final Fraction weight = nested == null ? null : nested.weight(visited);
            return weight == null ? null : Fraction.getFraction(1, 16).add(weight);
        }
        final int stackSize = this.user.get(ItemRewriter.class).maxStackSize(item);
        return stackSize > 0 && stackSize <= 64 && 64 % stackSize == 0 ? Fraction.getFraction(1, stackSize) : null;
    }

    public static FullContainerName storageContainerName(final BedrockItem item) {
        if (item.tag() == null) {
            return null;
        }
        return item.tag().get("bundle_id") instanceof IntTag bundleIdTag
                ? new FullContainerName(ContainerEnumName.DynamicContainer, bundleIdTag.asInt())
                : null;
    }

    private Pair<Container, Integer> findHoldingContainer() {
        final InventoryTracker inventoryTracker = this.user.get(InventoryTracker.class);

        int slot = this.findBundleInContainer(inventoryTracker.getInventoryContainer());
        if (slot != -1) {
            return new Pair<>(inventoryTracker.getInventoryContainer(), slot);
        }

        slot = this.findBundleInContainer(inventoryTracker.getCurrentContainer());
        if (slot != -1) {
            return new Pair<>(inventoryTracker.getCurrentContainer(), slot);
        }

        slot = this.findBundleInContainer(inventoryTracker.getOffhandContainer());
        if (slot != -1) {
            return new Pair<>(inventoryTracker.getOffhandContainer(), slot);
        }

        slot = this.findBundleInContainer(inventoryTracker.getArmorContainer());
        if (slot != -1) {
            return new Pair<>(inventoryTracker.getArmorContainer(), slot);
        }

        slot = this.findBundleInContainer(inventoryTracker.getHudContainer());
        if (slot != -1) {
            return new Pair<>(inventoryTracker.getHudContainer(), slot);
        }

        return null;
    }

    private int findBundleInContainer(final Container container) {
        if (container == null) {
            return -1;
        }

        final InventoryTracker tracker = this.user.get(InventoryTracker.class);
        final ItemRewriter rewriter = this.user.get(ItemRewriter.class);
        final BedrockItem[] items = container.getItems();
        for (int slot = 0; slot < items.length; slot++) {
            final ArrayDeque<BedrockItem> pending = new ArrayDeque<>();
            final Set<FullContainerName> visited = new HashSet<>();
            pending.add(items[slot]);
            while (!pending.isEmpty()) {
                final BedrockItem item = pending.removeFirst();
                if (item.isEmpty() || !rewriter.isBundle(item)) {
                    continue;
                }
                final FullContainerName name = storageContainerName(item);
                if (this.containerName.equals(name)) {
                    return slot;
                }
                if (name != null && visited.add(name)) {
                    final BundleContainer nested = tracker.getDynamicContainer(name);
                    if (nested != null) {
                        for (final BedrockItem child : nested.items) {
                            if (!child.isEmpty()) {
                                pending.addLast(child);
                            }
                        }
                    }
                }
            }
        }

        return -1;
    }

}
