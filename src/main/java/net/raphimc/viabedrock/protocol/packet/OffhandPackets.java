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
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;

import net.lenni0451.mcstructs_bedrock.forms.elements.*;
import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.model.container.block.*;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ComplexInventoryTransaction_Type;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.*;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.inventory.BedrockInventoryTransaction;
import net.raphimc.viabedrock.protocol.model.inventory.InventoryActionData;
import net.raphimc.viabedrock.protocol.model.inventory.InventorySource;
import net.raphimc.viabedrock.protocol.model.inventory.InventoryTransactionData;
import net.raphimc.viabedrock.protocol.rewriter.InventoryTransactionRewriter;
import net.raphimc.viabedrock.protocol.storage.*;

import java.util.List;

public final class OffhandPackets {

    private OffhandPackets() {
    }

    public static boolean handleLegacyOffhandClick(final UserConnection user, final Container container,
                                                   final short slot, final byte button, final ContainerInput action) {
        final InventoryTracker inventoryTracker = user.get(InventoryTracker.class);
        final InventoryRequestTracker requestTracker = user.get(InventoryRequestTracker.class);
        final BedrockItem cursor = inventoryTracker.getHudContainer().getItem(0);
        final boolean offhandSlotClick = container instanceof InventoryContainer
                && slot == 45 && button == 0 && action == ContainerInput.PICKUP;
        if (!offhandSlotClick && !requestTracker.hasLegacyOffhandCursor()) {
            return false;
        }
        if (user.get(GameSessionStorage.class).isInventoryServerAuthoritative()) {
            return false;
        }
        if (requestTracker.hasLegacyOffhandCursor() && !offhandSlotClick) {
            if (container instanceof InventoryContainer inventory
                    && slot >= 9 && slot < 45 && button == 0 && action == ContainerInput.PICKUP) {
                final int inventorySlot = inventory.bedrockSlot(slot);
                if (!cursor.isEmpty() && inventory.getItem(inventorySlot).isEmpty()) {
                    final BedrockInventoryTransaction transaction =
                            legacyCursorInventoryTransaction(cursor, inventorySlot);
                    requestTracker.awaitLegacyCursorPlacement(cursor, inventorySlot);
                    sendLegacyInventoryTransaction(user, transaction);
                    return true;
                }
            }
            PacketFactory.sendJavaContainerSetContent(user, container);
            return true;
        }
        if (!offhandSlotClick) {
            return false;
        }
        final Container offhandContainer = inventoryTracker.getOffhandContainer();
        final BedrockItem offhand = offhandContainer.getItem(0);
        final BedrockInventoryTransaction transaction;
        if (!cursor.isEmpty() && offhand.isEmpty()) {
            if (!offhandContainer.canPlaceItem(0, cursor, cursor.amount())) {
                PacketFactory.sendJavaContainerSetContent(user, container);
                return true;
            }
            transaction = legacyOffhandTransaction(cursor);
            requestTracker.awaitLegacyOffhand(cursor);
        } else if (cursor.isEmpty() && !offhand.isEmpty()) {
            if (!offhandContainer.canTakeItem(0, offhand.amount())) {
                PacketFactory.sendJavaContainerSetContent(user, container);
                return true;
            }
            transaction = legacyOffhandTakeTransaction(offhand);
            requestTracker.awaitLegacyOffhandTake(offhand);
        } else {
            return false;
        }
        sendLegacyInventoryTransaction(user, transaction);
        return true;
    }

    private static void sendLegacyInventoryTransaction(
            final UserConnection user, final BedrockInventoryTransaction transaction) {
        final PacketWrapper packet = PacketWrapper.create(ServerboundBedrockPackets.INVENTORY_TRANSACTION, user);
        packet.write(user.get(InventoryTransactionRewriter.class).getInventoryTransactionType(), transaction);
        packet.sendToServer(BedrockProtocol.class);
    }

    static BedrockInventoryTransaction legacyCursorInventoryTransaction(
            final BedrockItem cursor, final int inventorySlot) {
        final InventorySource playerUi = new InventorySource(
                InventorySourceType.Container_Inventory,
                ContainerID.CONTAINER_ID_PLAYER_ONLY_UI.getValue(),
                InventorySourceFlags.No_Flag);
        final InventorySource inventory = new InventorySource(
                InventorySourceType.Container_Inventory,
                ContainerID.CONTAINER_ID_INVENTORY.getValue(),
                InventorySourceFlags.No_Flag);
        return new BedrockInventoryTransaction(
                0, null, List.of(
                        new InventoryActionData(playerUi, 0, cursor, BedrockItem.empty()),
                        new InventoryActionData(inventory, inventorySlot, BedrockItem.empty(), cursor)),
                ComplexInventoryTransaction_Type.NormalTransaction,
                new InventoryTransactionData.NormalTransactionData());
    }

    static BedrockInventoryTransaction legacyOffhandTransaction(final BedrockItem cursor) {
        final InventorySource playerUi = new InventorySource(
                InventorySourceType.Container_Inventory,
                ContainerID.CONTAINER_ID_PLAYER_ONLY_UI.getValue(),
                InventorySourceFlags.No_Flag);
        final InventorySource offhand = new InventorySource(
                InventorySourceType.Container_Inventory,
                ContainerID.CONTAINER_ID_OFFHAND.getValue(),
                InventorySourceFlags.No_Flag);
        return new BedrockInventoryTransaction(
                0, null, List.of(
                        new InventoryActionData(playerUi, 0, cursor, BedrockItem.empty()),
                        new InventoryActionData(offhand, 0, BedrockItem.empty(), cursor)),
                ComplexInventoryTransaction_Type.NormalTransaction,
                new InventoryTransactionData.NormalTransactionData());
    }

    static BedrockInventoryTransaction legacyOffhandTakeTransaction(final BedrockItem item) {
        final InventorySource offhand = new InventorySource(
                InventorySourceType.Container_Inventory,
                ContainerID.CONTAINER_ID_OFFHAND.getValue(),
                InventorySourceFlags.No_Flag);
        final InventorySource playerUi = new InventorySource(
                InventorySourceType.Container_Inventory,
                ContainerID.CONTAINER_ID_PLAYER_ONLY_UI.getValue(),
                InventorySourceFlags.No_Flag);
        return new BedrockInventoryTransaction(
                0, null, List.of(
                        new InventoryActionData(offhand, 0, item, BedrockItem.empty()),
                        new InventoryActionData(playerUi, 0, BedrockItem.empty(), item)),
                ComplexInventoryTransaction_Type.NormalTransaction,
                new InventoryTransactionData.NormalTransactionData());
    }

    public static void swapOffhand(final UserConnection user) {
        final InventoryTracker inventory = user.get(InventoryTracker.class);
        final InventoryContainer hotbar = inventory.getInventoryContainer();
        final int slot = Byte.toUnsignedInt(hotbar.getSelectedHotbarSlot());
        if (hotbar.getItem(slot).isEmpty() && inventory.getOffhandContainer().getItem(0).isEmpty()) {
            return;
        }
        final InventoryRequestTracker requests = user.get(InventoryRequestTracker.class);
        final short javaSlot = (short) (36 + slot);
        final Container container = inventory.getContainerServerbound((byte) 0);
        if (inventory.getPendingCloseContainer() != null) {
            PacketFactory.sendJavaContainerSetContent(user, hotbar);
            return;
        }
        if (container == null) {
            final boolean open = !requests.isWaitingForInventoryOpen();
            if (!requests.queueInventoryOpenClick(0, javaSlot, (byte) 40, ContainerInput.SWAP)) {
                PacketFactory.sendJavaContainerSetContent(user, hotbar);
                return;
            }
            requests.openPlayerInventoryTemporarily();
            if (open) {
                final PacketWrapper interact = PacketWrapper.create(ServerboundBedrockPackets.INTERACT, user);
                ClientPlayerPackets.writeOpenInventoryInteraction(interact,
                        user.get(EntityTracker.class).getClientPlayer().runtimeId());
                interact.sendToServer(BedrockProtocol.class);
            }
        } else if (requests.hasPending()) {
            if (!requests.queueClick(container, 0, javaSlot, (byte) 40, ContainerInput.SWAP)) {
                PacketFactory.sendJavaContainerSetContent(user, hotbar);
            }
        } else if (!container.handleClick(0, javaSlot, (byte) 40, ContainerInput.SWAP)) {
            PacketFactory.sendJavaContainerSetContent(user, hotbar);
        }
    }

}
