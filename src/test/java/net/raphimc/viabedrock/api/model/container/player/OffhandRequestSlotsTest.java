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
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OffhandRequestSlotsTest {

    @Test
    void requestEquipmentSlotDiffersFromInventoryContentIndex() {
        final OffhandContainer offhand = new OffhandContainer(null);
        final FullContainerName name = new FullContainerName(ContainerEnumName.OffhandContainer, null);
        assertEquals(0, offhand.bedrockSlot(45));
        assertEquals(45, offhand.javaSlot(0));
        assertEquals(1, offhand.requestSlotInfo(0, 37).slot());
        assertEquals(37, offhand.requestSlotInfo(0, 37).stackNetworkId());
        assertEquals(0, offhand.slotFromRequest(1));
        assertTrue(offhand.ownsBedrockSlot(name, 1));
        assertFalse(offhand.ownsBedrockSlot(name, 0));
        assertThrows(IllegalArgumentException.class, () -> offhand.slotFromRequest(0));
    }

    @Test
    void offhandAcceptsNewStackIdsWithoutEchoingTheSameEquipment() {
        final UserConnection user = mock(UserConnection.class);
        when(user.get(InventoryRequestTracker.class)).thenReturn(mock(InventoryRequestTracker.class));
        when(user.get(EntityTracker.class)).thenReturn(mock(EntityTracker.class, RETURNS_DEEP_STUBS));
        when(user.get(ItemRewriter.class)).thenReturn(mock(ItemRewriter.class));
        final OffhandContainer offhand = new OffhandContainer(user);
        final BedrockItem arrows = new BedrockItem(47, (short) 0, (byte) 2);
        arrows.setNetId(2);
        try (var packets = mockStatic(PacketWrapper.class)) {
            final PacketWrapper equipment = mock(PacketWrapper.class);
            packets.when(() -> PacketWrapper.create(ServerboundBedrockPackets.MOB_EQUIPMENT, user)).thenReturn(equipment);
            offhand.setItem(0, arrows);
            final BedrockItem confirmation = arrows.copy();
            confirmation.setNetId(4);
            offhand.setItem(0, confirmation);
            assertEquals(4, offhand.getItem(0).netId());
            verify(equipment).sendToServer(BedrockProtocol.class);

            final BedrockItem correction = confirmation.copy();
            correction.setAmount(1);
            offhand.setItem(0, correction);
            verify(equipment, times(2)).sendToServer(BedrockProtocol.class);
        }
    }

}
