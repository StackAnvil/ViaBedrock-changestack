/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model.container;

import com.viaversion.nbt.tag.ByteTag;

import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.api.model.container.block.Generic3x3Container;
import net.raphimc.viabedrock.api.model.container.block.HopperContainer;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;

/** Server-owned plan for the ordinary container_items count-one native action. */
public final class NativeContainerAutoPlacement {

    private NativeContainerAutoPlacement() { }

    public static Plan plan(
            final Binding binding,
            final Container current,
            final long generation,
            final long presentationSequence,
            final int sourceSlot,
            final InventoryContainer inventory,
            final int maximumStackSize) {
        if (!binding.current(current, generation, presentationSequence)) {
            throw new IllegalArgumentException("Native container action belongs to a stale menu");
        }
        if (!supported(current)
                || inventory.size() != 36
                || maximumStackSize < 1
                || maximumStackSize > 255
                || sourceSlot < 0
                || sourceSlot >= current.size()) {
            throw new IllegalArgumentException("Unsupported native container action provider");
        }
        final BedrockItem source = current.getItem(sourceSlot);
        if (source.isEmpty() || !hasServerIdentity(source)) {
            return null;
        }
        requireUnlocked(source);
        // Original combined provider is Bedrock hotbar 0..8, then inventory 9..35.
        // Try compatible occupied slots before empty slots, in ascending provider ordinal.
        for (final boolean merge : new boolean[] {true, false}) {
            for (int destinationSlot = 0; destinationSlot < 36; destinationSlot++) {
                final BedrockItem destination = inventory.getItem(destinationSlot);
                if (!inventory.canPlaceItem(destinationSlot, source)) {
                    continue;
                }
                if (merge) {
                    if (destination.isEmpty()
                            || !hasServerIdentity(destination)
                            || destination.isDifferent(source)
                            || destination.amount() >= maximumStackSize) {
                        continue;
                    }
                } else if (!destination.isEmpty()) {
                    continue;
                }
                requireUnlocked(destination);
                final var action =
                        new ItemStackRequestAction.PlaceAction(
                                NativeTransferQuantity.ONE.count(source.amount()),
                                current.requestSlotInfo(sourceSlot, source.netId()),
                                inventory.requestSlotInfo(
                                        destinationSlot,
                                        destination.isEmpty() ? 0 : destination.netId()));
                return new Plan(
                        sourceSlot, destinationSlot, source.copy(), destination.copy(), action);
            }
        }
        return null;
    }

    static boolean supported(final Container container) {
        if (container == null) {
            return false;
        }
        final boolean provider = switch (container.type()) {
            case CONTAINER, MINECART_CHEST, CHEST_BOAT -> container.getClass() == ChestContainer.class
                    && (container.size() == 27 || container.size() == 54);
            case HOPPER, MINECART_HOPPER -> container.getClass() == HopperContainer.class && container.size() == 5;
            case DISPENSER, DROPPER -> container.getClass() == Generic3x3Container.class && container.size() == 9;
            default -> false;
        };
        if (!provider) {
            return false;
        }
        final ContainerEnumName requestName = container.getFullContainerName(0).name();
        return requestName == ContainerEnumName.LevelEntityContainer
                || container.type() == ContainerType.CONTAINER
                && (requestName == ContainerEnumName.BarrelContainer || requestName == ContainerEnumName.ShulkerBoxContainer);
    }

    private static void requireUnlocked(final BedrockItem item) {
        if (item.tag() != null
                && item.tag().get("minecraft:item_lock") instanceof final ByteTag value
                && value.asByte() != 0) {
            throw new IllegalArgumentException(
                    "Native locked-item transfer permission is not supported");
        }
    }

    private static boolean hasServerIdentity(final BedrockItem item) {
        return item.netId() != null && item.netId() > 0;
    }

    public record Binding(Container menu, long generation, long presentationSequence) {

        public Binding {
            if (menu == null || generation <= 0 || presentationSequence <= 0) {
                throw new IllegalArgumentException("Invalid native container lifetime");
            }
        }

        public boolean current(
                final Container current, final long currentGeneration, final long currentSequence) {
            return this.menu == current
                    && this.generation == currentGeneration
                    && this.presentationSequence == currentSequence;
        }
    }

    public record Plan(
            int sourceSlot,
            int destinationSlot,
            BedrockItem sourceBefore,
            BedrockItem destinationBefore,
            ItemStackRequestAction.PlaceAction action) {

        public BedrockItem sourceAfter() {
            if (this.sourceBefore.amount() == this.action.count()) {
                return BedrockItem.empty();
            }
            final BedrockItem result = this.sourceBefore.copy();
            result.setAmount(result.amount() - this.action.count());
            return result;
        }

        public BedrockItem destinationAfter() {
            final BedrockItem result =
                    this.destinationBefore.isEmpty()
                            ? this.sourceBefore.copy()
                            : this.destinationBefore.copy();
            result.setAmount(this.destinationBefore.amount() + this.action.count());
            return result;
        }
    }

}
