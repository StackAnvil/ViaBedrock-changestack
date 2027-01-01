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

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.container.block.CrafterContainer;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class CrafterToggleTest {

    @Test
    void onlyAnEmptySlotInTheOpenCrafterCanBeDisabled() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        InventoryPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerServerbound(eq(ServerboundPackets26_3.CONTAINER_SLOT_STATE_CHANGED),
                eq(ServerboundBedrockPackets.TOGGLE_CRAFTER_SLOT_REQUEST), handler.capture());

        final var user = mock(UserConnection.class);
        final var inventory = mock(InventoryTracker.class);
        final var crafter = mock(CrafterContainer.class);
        when(user.get(InventoryTracker.class)).thenReturn(inventory);
        when(inventory.getContainerServerbound((byte) 7)).thenReturn(crafter);
        when(crafter.position()).thenReturn(new BlockPosition(-10, 78, 123));
        when(crafter.getItem(8)).thenReturn(BedrockItem.empty());
        when(crafter.getItem(0)).thenReturn(mock(BedrockItem.class));

        final var toggle = toggle(handler.getValue(), user, 7, 8, false);
        assertFalse(toggle.isCancelled());
        assertEquals(-10, toggle.get(BedrockTypes.INT_LE, 0));
        assertEquals(78, toggle.get(BedrockTypes.INT_LE, 1));
        assertEquals(123, toggle.get(BedrockTypes.INT_LE, 2));
        assertEquals((short) 8, toggle.get(Types.UNSIGNED_BYTE, 0));
        assertTrue(toggle.get(Types.BOOLEAN, 0));
        assertFalse(toggle(handler.getValue(), user, 7, 8, true).get(Types.BOOLEAN, 0));
        assertTrue(toggle(handler.getValue(), user, 263, 8, false).isCancelled());
        assertTrue(toggle(handler.getValue(), user, 7, 0, false).isCancelled());
        assertTrue(toggle(handler.getValue(), user, 7, 9, false).isCancelled());
    }

    @Test
    void serverMaskUpdatesBothEdgesAndClearsPreviouslyDisabledSlots() {
        final var user = mock(UserConnection.class);
        when(user.get(ChunkTracker.class)).thenReturn(mock(ChunkTracker.class));
        final var crafter = new CrafterContainer(user, (byte) 7, null, new BlockPosition(-10, 78, 123));
        final var updates = new ArrayList<PacketWrapper>();
        try (var packets = mockStatic(PacketWrapper.class)) {
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.CONTAINER_SET_DATA, user)).thenAnswer(call -> {
                final var update = new PacketWrapperImpl(ClientboundPackets26_4.CONTAINER_SET_DATA, null, user);
                final var packet = spy(update);
                doNothing().when(packet).scheduleSend(BedrockProtocol.class);
                updates.add(packet);
                return packet;
            });
            final var tag = new CompoundTag();
            tag.putString("disabled_slots", "invalid");
            crafter.updateFromBlockEntity(tag);
            assertTrue(updates.isEmpty());
            tag.putShort("disabled_slots", (short) 257);
            crafter.updateFromBlockEntity(tag);
            tag.putShort("disabled_slots", (short) 256);
            crafter.updateFromBlockEntity(tag);
            assertEquals(18, updates.size());
            assertEquals((short) 1, updates.get(0).get(Types.SHORT, 1));
            assertEquals((short) 1, updates.get(8).get(Types.SHORT, 1));
            assertEquals((short) 0, updates.get(9).get(Types.SHORT, 1));
            assertEquals((short) 1, updates.get(17).get(Types.SHORT, 1));
        }
    }

    private static PacketWrapperImpl toggle(final PacketHandler handler, final UserConnection user, final int window,
                                            final int slot, final boolean enabled) throws Exception {
        final var bytes = Unpooled.buffer();
        try {
            Types.VAR_INT.write(bytes, slot);
            Types.VAR_INT.write(bytes, window);
            bytes.writeBoolean(enabled);
            final var packet = new PacketWrapperImpl(ServerboundPackets26_3.CONTAINER_SLOT_STATE_CHANGED, bytes, user);
            handler.handle(packet);
            return packet;
        } finally {
            bytes.release();
        }
    }

}
