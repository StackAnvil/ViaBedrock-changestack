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

import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerID;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.InventorySourceType;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.inventory.BedrockInventoryTransaction;
import net.raphimc.viabedrock.protocol.model.inventory.InventoryActionData;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InventoryPacketsTest {

    @Test
    void replacingOccupiedCreativeSlotDeletesTheOldItemBeforePickingTheNewItem() {
        final BedrockItem oldItem = new BedrockItem(1);
        final BedrockItem newItem = new BedrockItem(2);
        final BedrockInventoryTransaction transaction =
                InventoryPackets.creativeSlotTransaction(4, oldItem, newItem);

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
                InventoryPackets.creativeSlotTransaction(12, oldItem, BedrockItem.empty());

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

}
