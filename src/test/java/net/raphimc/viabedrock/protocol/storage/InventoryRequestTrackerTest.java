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
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.nbt.tag.CompoundTag;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackResponseSlotInfo;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InventoryRequestTrackerTest {

    @Test
    void successfulResponseUpdatesNameAndCountWithoutTreatingDurabilityCorrectionAsDamage() {
        final BedrockItem current = new BedrockItem(276);
        current.setAmount(1);
        current.setNetId(17);
        final CompoundTag originalTag = new CompoundTag();
        originalTag.putInt("Damage", 7);
        current.setTag(originalTag);
        final ItemStackResponseSlotInfo slot = new ItemStackResponseSlotInfo(
                (byte) 4, (byte) 4, (byte) 2, 29, "Repaired", null, 3);

        final BedrockItem reconciled = InventoryRequestTracker.reconcileResponseItem(current, slot);

        assertEquals(2, reconciled.amount());
        assertEquals(29, reconciled.netId());
        final CompoundTag tag = reconciled.tag();
        assertEquals(7, tag.getInt("Damage"));
        assertEquals("Repaired", tag.getCompoundTag("display").getString("Name"));
    }

    @Test
    void inventoryClicksWaitForOpenInOrderAndExpireWhenItNeverArrives() {
        final InventoryRequestTracker.PendingInventoryOpenClicks pending =
                new InventoryRequestTracker.PendingInventoryOpenClicks();
        final InventoryRequestTracker.InventoryOpenClick first =
                new InventoryRequestTracker.InventoryOpenClick(1, (short) 37, (byte) 0,
                        ContainerInput.PICKUP);
        final InventoryRequestTracker.InventoryOpenClick second =
                new InventoryRequestTracker.InventoryOpenClick(2, (short) 45, (byte) 0,
                        ContainerInput.PICKUP);

        assertTrue(pending.add(first, 100));
        assertTrue(pending.add(second, 101));
        assertFalse(pending.expire(104, 5));
        assertEquals(List.of(first, second), pending.drain());
        assertTrue(pending.isEmpty());

        assertTrue(pending.add(first, 200));
        assertTrue(pending.expire(205, 5));
        assertTrue(pending.isEmpty());
    }

    @Test
    void inventoryOpenQueueRejectsUnboundedOptimisticClicks() {
        final InventoryRequestTracker.PendingInventoryOpenClicks pending =
                new InventoryRequestTracker.PendingInventoryOpenClicks();
        final InventoryRequestTracker.InventoryOpenClick click =
                new InventoryRequestTracker.InventoryOpenClick(0, (short) 36, (byte) 0,
                        ContainerInput.PICKUP);

        for (int i = 0; i < 32; i++) {
            assertTrue(pending.add(click, i));
        }
        assertFalse(pending.add(click, 32));
        assertTrue(pending.isEmpty());
    }

    @Test
    void legacyOffhandAcceptsReassignedNetIdForSameStack() {
        final BedrockItem shield = new BedrockItem(358);
        shield.setAmount(1);
        shield.setNetId(12);
        final InventoryRequestTracker.PendingLegacyOffhand pending =
                new InventoryRequestTracker.PendingLegacyOffhand(shield, false, 0);

        final BedrockItem accepted = shield.copy();
        assertTrue(pending.matches(accepted));

        accepted.setNetId(13);
        assertTrue(pending.matches(accepted));
        accepted.setNetId(12);
        accepted.setAmount(2);
        assertFalse(pending.matches(accepted));
        accepted.setAmount(1);
        accepted.setIdentifier(359);
        assertFalse(pending.matches(accepted));
    }

    @Test
    void legacyOffhandTakeWaitsForAuthoritativeEmptySlot() {
        final BedrockItem shield = new BedrockItem(358);
        shield.setAmount(1);
        final InventoryRequestTracker.PendingLegacyOffhand pending =
                new InventoryRequestTracker.PendingLegacyOffhand(shield, true, 0);

        assertFalse(pending.matches(shield));
        assertTrue(pending.matches(BedrockItem.empty()));
    }

    @Test
    void legacyCursorPlacementWaitsForMatchingInventoryStack() {
        final BedrockItem shield = new BedrockItem(358);
        shield.setAmount(1);
        final InventoryRequestTracker.PendingLegacyCursorPlacement pending =
                new InventoryRequestTracker.PendingLegacyCursorPlacement(shield, 9, 0);

        assertEquals(9, pending.inventorySlot());
        assertFalse(pending.matches(BedrockItem.empty()));
        final BedrockItem observed = shield.copy();
        observed.setNetId(5);
        assertTrue(pending.matches(observed));
        observed.setAmount(2);
        assertFalse(pending.matches(observed));
    }

}
