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

import net.raphimc.viabedrock.api.model.NativeItemStackData;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.exception.InformativeException;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

import net.lenni0451.mcstructs_bedrock.forms.elements.*;
import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.model.container.block.*;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.*;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.GameType;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.CreativeCatalog;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestSlotInfo;
import net.raphimc.viabedrock.protocol.rewriter.GameTypeRewriter;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.*;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import net.raphimc.viabedrock.protocol.types.item.BedrockItemType;
import net.raphimc.viabedrock.protocol.types.item.NetworkItemStackContext;

import java.util.ArrayList;
import java.util.List;

public final class CreativeInventoryPackets {

    private CreativeInventoryPackets() {
    }

    static void handleCreativeSlotPacket(final PacketWrapper wrapper) {
        wrapper.cancel();
        final int javaSlot = wrapper.read(Types.SHORT);
        final Item javaItem = wrapper.read(VersionedTypes.V26_4.lengthPrefixedItem);

        final InventoryTracker inventoryTracker = wrapper.user().get(InventoryTracker.class);
        final InventoryRequestTracker requests = wrapper.user().get(InventoryRequestTracker.class);
        if (requests.hasPending() || requests.isWaitingForLegacyOffhand()
                || requests.isWaitingForInventoryOpen()
                || inventoryTracker.getPendingCloseContainer() != null) {
            if (!requests.queueCreativeSlot(inventoryTracker.getInventoryContainer(), javaSlot, javaItem)) {
                PacketFactory.sendJavaContainerSetContent(wrapper.user(), inventoryTracker.getInventoryContainer());
            }
            return;
        }
        if (!handleCreativeSlot(wrapper.user(), javaSlot, javaItem)) {
            PacketFactory.sendJavaContainerSetContent(wrapper.user(), inventoryTracker.getInventoryContainer());
        }
    }

    public static boolean handleCreativeSlot(final UserConnection user, final int javaSlot, final Item javaItem) {
        final InventoryTracker tracker = user.get(InventoryTracker.class);
        final InventoryContainer inventory = tracker.getInventoryContainer();
        final boolean dropping = javaSlot == -1;
        if ((!dropping && (javaSlot < 5 || javaSlot > 45)) || dropping && javaItem.isEmpty()
                || tracker.getPendingCloseContainer() != null) {
            return false;
        }
        final EntityTracker entities = user.get(EntityTracker.class);
        final var player = entities != null ? entities.getClientPlayer() : null;
        final GameType mode = player != null ? player.gameType() : GameType.Undefined;
        if (!GameTypeRewriter.isCreativeMode(mode, mode == GameType.Default
                ? user.get(GameSessionStorage.class).getLevelGameType() : GameType.Undefined)) {
            return false;
        }
        final Container target = dropping ? inventory : javaSlot < 9 ? tracker.getArmorContainer()
                : javaSlot == 45 ? tracker.getOffhandContainer() : inventory;
        final int slot = dropping ? -1 : target.bedrockSlot(javaSlot);
        final CreativeCatalog.Entry entry = javaItem.isEmpty() ? null
                : user.get(ItemRewriter.class).creativeCatalog().creativeEntry(javaItem);
        if (!javaItem.isEmpty() && (entry == null || javaItem.amount() < 1 || javaItem.amount() > Math.min(255,
                user.get(ItemRewriter.class).maxStackSize(entry.bedrockItem())))) {
            return false;
        }
        final BedrockItem creativeItem = javaItem.isEmpty() ? BedrockItem.empty() : entry.bedrockItem().copy();
        if (!creativeItem.isEmpty()) {
            creativeItem.setAmount(javaItem.amount());
        }
        if (dropping ? creativeItem.itemLockMode() != 0
                : !target.canPlaceItem(slot, creativeItem, creativeItem.amount())) {
            return false;
        }
        final Container current = tracker.getCurrentContainer();
        if (current != null && !(current instanceof InventoryContainer)) {
            return false;
        }
        final BedrockItem previous = dropping ? BedrockItem.empty() : target.getItem(slot);
        if (!dropping && (previous.isEmpty() && creativeItem.isEmpty()
                || previous.amount() == creativeItem.amount()
                    && NativeItemStackData.fromItem(previous).equals(NativeItemStackData.fromItem(creativeItem)))) {
            return true;
        }
        if (current == null) {
            final InventoryRequestTracker requests = user.get(InventoryRequestTracker.class);
            if (!requests.queueCreativeSlot(inventory, javaSlot, javaItem)) {
                return false;
            }
            if (requests.beginInventoryOpen()) {
                requests.openPlayerInventoryTemporarily();
                final PacketWrapper interact = PacketWrapper.create(ServerboundBedrockPackets.INTERACT, user);
                ClientPlayerPackets.writeOpenInventoryInteraction(interact,
                        user.get(EntityTracker.class).getClientPlayer().runtimeId());
                interact.sendToServer(BedrockProtocol.class);
            }
            return true;
        }
        if (!previous.isEmpty() && (previous.netId() == null || !target.canDiscardItem(slot, previous.amount()))) {
            return false;
        }
        final InventoryRequestTracker requests = user.get(InventoryRequestTracker.class);
        final int requestId = requests.nextRequestId();
        final ItemStackRequestInfo request = new ItemStackRequestInfo(requestId,
                creativeSlotActions(target, slot, previous,
                        creativeItem, entry == null ? 0 : entry.netId(), requestId),
                List.of(), TextProcessingEventOrigin.unknown);
        requests.addRequest(new InventoryRequestStorage(request, 0,
                tracker.getHudContainer().copy(), List.of(target.copy())));
        if (!dropping) {
            requests.setPredictingClick(true);
            try {
                target.setItem(slot, creativeItem.copy());
            } finally {
                requests.setPredictingClick(false);
            }
        }
        PacketFactory.sendBedrockInventoryRequest(user, new ItemStackRequestInfo[] {request});
        PacketFactory.sendJavaContainerSetContent(user, inventory);
        return true;
    }

    static List<ItemStackRequestAction> creativeSlotActions(final Container container,
            final int slot, final BedrockItem previous, final BedrockItem creativeItem,
            final int creativeId, final int requestId) {
        final List<ItemStackRequestAction> actions = new ArrayList<>();
        if (!creativeItem.isEmpty()) {
            actions.add(new ItemStackRequestAction.CraftCreativeAction(creativeId, 1));
            actions.add(new ItemStackRequestAction.CraftResultsDeprecatedAction(List.of(creativeItem.copy()), 1));
        }
        if (!previous.isEmpty()) {
            actions.add(new ItemStackRequestAction.DestroyAction(previous.amount(),
                    container.requestSlotInfo(slot, previous.netId())));
        }
        if (!creativeItem.isEmpty()) {
            final ItemStackRequestSlotInfo output = new ItemStackRequestSlotInfo(
                    new FullContainerName(ContainerEnumName.CreatedOutputContainer, null), (byte) 50, requestId);
            if (slot == -1) {
                actions.add(new ItemStackRequestAction.DropAction(creativeItem.amount(), output, false));
            } else {
                actions.add(new ItemStackRequestAction.PlaceAction(creativeItem.amount(), output,
                        container.requestSlotInfo(slot, 0)));
            }
        }
        return actions;
    }

    static BedrockItem readCreativeItem(final PacketWrapper wrapper, final ItemRewriter itemRewriter)
            throws InformativeException {
        return readCreativeItem(wrapper, itemRewriter.getItems().getOrDefault("minecraft:shield", 0), itemRewriter);
    }

    static BedrockItem readCreativeItem(final PacketWrapper wrapper, final int blockingId, final NetworkItemStackContext context)
            throws InformativeException {
        final int id = wrapper.read(BedrockTypes.VAR_INT);
        final int amount = wrapper.read(BedrockTypes.UNSIGNED_SHORT_LE);
        final int data = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
        final int blockRuntimeId = wrapper.read(BedrockTypes.VAR_INT);
        final byte[] userData = wrapper.read(BedrockTypes.BYTE_ARRAY);
        if (id == 0) {
            return BedrockItem.empty();
        }
        final BedrockItem item = context.createNetworkItem(id, (short) data, (byte) amount, blockRuntimeId);
        final ByteBuf buffer = Unpooled.wrappedBuffer(userData);
        try {
            if (!item.isEmpty()) {
                BedrockItemType.readUserData(buffer, item, blockingId);
            }
        } finally {
            buffer.release();
        }
        return item;
    }

}
