/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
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
 */
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.exception.InformativeException;
import com.viaversion.nbt.tag.CompoundTag;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

import net.raphimc.viabedrock.api.model.container.ChestContainer;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerID;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.InventorySourceType;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.inventory.BedrockInventoryTransaction;
import net.raphimc.viabedrock.protocol.model.inventory.InventoryActionData;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InventoryPacketsTest {

    @Test
    void creativeDescriptorsConsumeEmptyIconBeforeTaggedFirework() throws InformativeException {
        final CompoundTag fireworks = new CompoundTag();
        fireworks.putByte("Flight", (byte) 1);
        final CompoundTag tag = new CompoundTag();
        tag.put("Fireworks", fireworks);

        final ByteBuf userData = Unpooled.buffer();
        userData.writeShortLE(-1);
        userData.writeByte(1);
        BedrockTypes.TAG_LE.write(userData, tag);
        BedrockTypes.UTF8_STRING_ARRAY.write(userData, new String[0]);
        BedrockTypes.UTF8_STRING_ARRAY.write(userData, new String[0]);

        final ByteBuf descriptors = Unpooled.buffer();
        writeCreativeDescriptor(descriptors, 0, new byte[0]);
        final byte[] fireworkData = new byte[userData.readableBytes()];
        userData.readBytes(fireworkData);
        writeCreativeDescriptor(descriptors, 529, fireworkData);
        final PacketWrapper wrapper = new PacketWrapperImpl(0, descriptors, null);

        assertTrue(InventoryPackets.readCreativeItem(wrapper, 0).isEmpty());
        final BedrockItem firework = InventoryPackets.readCreativeItem(wrapper, 0);
        assertEquals(529, firework.identifier());
        assertEquals(1, firework.tag().getCompoundTag("Fireworks").getByte("Flight"));
        assertEquals(0, descriptors.readableBytes());
    }

    private static void writeCreativeDescriptor(
            final ByteBuf buffer, final int id, final byte[] userData) {
        BedrockTypes.VAR_INT.write(buffer, id);
        buffer.writeShortLE(1);
        BedrockTypes.UNSIGNED_VAR_INT.write(buffer, 0);
        BedrockTypes.VAR_INT.write(buffer, 0);
        BedrockTypes.BYTE_ARRAY.write(buffer, userData);
    }

    @Test
    void legacyOffhandTransferMovesTheAuthoritativePlayerUiCursor() {
        final BedrockItem shield = new BedrockItem(358);
        shield.setAmount(1);
        shield.setNetId(17);

        final BedrockInventoryTransaction transaction =
                InventoryPackets.legacyOffhandTransaction(shield);
        assertEquals(2, transaction.actions().size());
        final InventoryActionData take = transaction.actions().get(0);
        final InventoryActionData place = transaction.actions().get(1);
        assertEquals(InventorySourceType.Container_Inventory, take.source().type());
        assertEquals(ContainerID.CONTAINER_ID_PLAYER_ONLY_UI.getValue(), take.source().containerId());
        assertEquals(0, take.slot());
        assertSame(shield, take.fromItem());
        assertTrue(take.toItem().isEmpty());
        assertEquals(InventorySourceType.Container_Inventory, place.source().type());
        assertEquals(ContainerID.CONTAINER_ID_OFFHAND.getValue(), place.source().containerId());
        assertEquals(0, place.slot());
        assertTrue(place.fromItem().isEmpty());
        assertSame(shield, place.toItem());
    }

    @Test
    void legacyOffhandTakeMovesTheAuthoritativeOffhandStackToPlayerUiCursor() {
        final BedrockItem shield = new BedrockItem(358);
        shield.setAmount(1);
        shield.setNetId(17);

        final BedrockInventoryTransaction transaction =
                InventoryPackets.legacyOffhandTakeTransaction(shield);
        assertEquals(2, transaction.actions().size());
        final InventoryActionData take = transaction.actions().get(0);
        final InventoryActionData place = transaction.actions().get(1);
        assertEquals(InventorySourceType.Container_Inventory, take.source().type());
        assertEquals(ContainerID.CONTAINER_ID_OFFHAND.getValue(), take.source().containerId());
        assertEquals(0, take.slot());
        assertSame(shield, take.fromItem());
        assertTrue(take.toItem().isEmpty());
        assertEquals(InventorySourceType.Container_Inventory, place.source().type());
        assertEquals(ContainerID.CONTAINER_ID_PLAYER_ONLY_UI.getValue(), place.source().containerId());
        assertEquals(0, place.slot());
        assertTrue(place.fromItem().isEmpty());
        assertSame(shield, place.toItem());
    }

    @Test
    void legacyCursorPlacementMovesTheServerCursorIntoTheClickedInventorySlot() {
        final BedrockItem shield = new BedrockItem(358);
        shield.setAmount(1);

        final BedrockInventoryTransaction transaction =
                InventoryPackets.legacyCursorInventoryTransaction(shield, 9);
        assertEquals(2, transaction.actions().size());
        final InventoryActionData take = transaction.actions().get(0);
        final InventoryActionData place = transaction.actions().get(1);
        assertEquals(ContainerID.CONTAINER_ID_PLAYER_ONLY_UI.getValue(), take.source().containerId());
        assertEquals(0, take.slot());
        assertSame(shield, take.fromItem());
        assertTrue(take.toItem().isEmpty());
        assertEquals(ContainerID.CONTAINER_ID_INVENTORY.getValue(), place.source().containerId());
        assertEquals(9, place.slot());
        assertTrue(place.fromItem().isEmpty());
        assertSame(shield, place.toItem());
    }

    @Test
    void entityBackedGenericContainerKeepsTheWireTypeAndUsesEntitySlots() {
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(
                UserConnection.class.getClassLoader(), new Class<?>[]{UserConnection.class},
                (proxy, method, args) -> null);
        final Entity chestBoat = new Entity(
                user, 1, 2, "minecraft:chest_boat", 3, new UUID(0, 1), null);
        final Entity chestMinecart = new Entity(
                user, 4, 5, "minecraft:chest_minecart", 6, new UUID(0, 2), null);
        final Entity hopperMinecart = new Entity(
                user, 7, 8, "minecraft:hopper_minecart", 9, new UUID(0, 3), null);

        assertEquals(ContainerType.CHEST_BOAT,
                InventoryPackets.vehicleScreenType(ContainerType.CONTAINER, chestBoat));
        assertEquals(ContainerType.MINECART_CHEST,
                InventoryPackets.vehicleScreenType(ContainerType.CONTAINER, chestMinecart));
        assertEquals(ContainerType.MINECART_HOPPER,
                InventoryPackets.vehicleScreenType(ContainerType.CONTAINER, hopperMinecart));
        assertEquals(ContainerType.CONTAINER,
                InventoryPackets.vehicleScreenType(ContainerType.CONTAINER, null));

        final ChestContainer container = new ChestContainer(
                user, (byte) 10, ContainerType.CONTAINER, null, null, 27);
        assertEquals(ContainerType.CONTAINER, container.type());
        assertNull(container.position());
        assertEquals(ContainerEnumName.LevelEntityContainer,
                container.getFullContainerName(0).name());
    }

    @Test
    void replacingOccupiedCreativeSlotDeletesTheOldItemBeforePickingTheNewItem() {
        final BedrockItem oldItem = new BedrockItem(1);
        final BedrockItem newItem = new BedrockItem(2);
        final BedrockInventoryTransaction transaction =
                InventoryPackets.creativeSlotTransaction(ContainerID.CONTAINER_ID_INVENTORY.getValue(), 4, oldItem, newItem);

        assertEquals(3, transaction.actions().size());
        final InventoryActionData delete = transaction.actions().get(0);
        assertEquals(InventorySourceType.Creative_Inventory, delete.source().type());
        assertEquals(0, delete.slot());
        assertTrue(delete.fromItem().isEmpty());
        assertSame(oldItem, delete.toItem());

        final InventoryActionData pick = transaction.actions().get(1);
        assertEquals(InventorySourceType.Creative_Inventory, pick.source().type());
        assertEquals(1, pick.slot());
        assertSame(newItem, pick.fromItem());
        assertTrue(pick.toItem().isEmpty());

        final InventoryActionData replace = transaction.actions().get(2);
        assertEquals(InventorySourceType.Container_Inventory, replace.source().type());
        assertEquals(ContainerID.CONTAINER_ID_INVENTORY.getValue(), replace.source().containerId());
        assertEquals(4, replace.slot());
        assertSame(oldItem, replace.fromItem());
        assertSame(newItem, replace.toItem());
    }

    @Test
    void clearingOccupiedCreativeSlotOnlyDeletesTheOldItem() {
        final BedrockItem oldItem = new BedrockItem(1);
        final BedrockInventoryTransaction transaction =
                InventoryPackets.creativeSlotTransaction(ContainerID.CONTAINER_ID_INVENTORY.getValue(), 12, oldItem, BedrockItem.empty());

        assertEquals(2, transaction.actions().size());
        final InventoryActionData delete = transaction.actions().get(0);
        assertEquals(InventorySourceType.Creative_Inventory, delete.source().type());
        assertEquals(0, delete.slot());
        assertSame(oldItem, delete.toItem());

        final InventoryActionData clear = transaction.actions().get(1);
        assertEquals(InventorySourceType.Container_Inventory, clear.source().type());
        assertEquals(ContainerID.CONTAINER_ID_INVENTORY.getValue(), clear.source().containerId());
        assertEquals(12, clear.slot());
        assertSame(oldItem, clear.fromItem());
        assertTrue(clear.toItem().isEmpty());
    }

    @Test
    void creativeTransactionsAddressArmorAndOffhandContainers() {
        for (int containerId : new int[]{ContainerID.CONTAINER_ID_ARMOR.getValue(), ContainerID.CONTAINER_ID_OFFHAND.getValue()}) {
            final BedrockInventoryTransaction transaction = InventoryPackets.creativeSlotTransaction(
                    containerId, 0, BedrockItem.empty(), new BedrockItem(1));
            final InventoryActionData target = transaction.actions().get(transaction.actions().size() - 1);
            assertEquals(InventorySourceType.Container_Inventory, target.source().type());
            assertEquals(containerId, target.source().containerId());
            assertEquals(0, target.slot());
        }
    }

}
