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
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.container.block.BlastFurnaceContainer;
import net.raphimc.viabedrock.api.model.container.block.BrewingStandContainer;
import net.raphimc.viabedrock.api.model.container.block.EnchantmentContainer;
import net.raphimc.viabedrock.api.model.container.block.FurnaceContainer;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.model.recipe.EnchantData;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ContainerDataPacketTest {

    @Test
    void enchantingPreservesGroupOrderAndRejectsInvalidOffersBeforeReplacingChoices() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        InventoryPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.PLAYER_ENCHANT_OPTIONS), isNull(), handler.capture());
        final var user = mock(UserConnection.class);
        final var inventory = mock(InventoryTracker.class);
        final var table = mock(EnchantmentContainer.class);
        when(user.get(InventoryTracker.class)).thenReturn(inventory);
        when(user.get(ChannelStorage.class)).thenReturn(mock(ChannelStorage.class));
        when(inventory.getCurrentContainer()).thenReturn(table);

        final ByteBuf bytes = Unpooled.buffer();
        try {
            // Combine two BDS 1.26.71.1 offers to exercise all three groups and distinct item masks.
            bytes.writeByte(2);
            bytes.writeByte(30).writeIntLE(1024).writeByte(0).writeByte(1).writeByte(17).writeByte(3)
                    .writeByte(1).writeByte(15).writeByte(4);
            BedrockTypes.STRING.write(bytes, "pickaxe");
            BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(bytes, 4825);
            bytes.writeByte(30).writeIntLE(-1).writeByte(1).writeByte(4).writeByte(4)
                    .writeByte(1).writeByte(41).writeByte(3).writeByte(0);
            BedrockTypes.STRING.write(bytes, "book");
            BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(bytes, 4828);
            handler.getValue().handle(new PacketWrapperImpl(ClientboundBedrockPackets.PLAYER_ENCHANT_OPTIONS, bytes, user));
            assertFalse(bytes.isReadable());
            verify(table).setEnchantData(List.of(
                    new EnchantData(30, List.of(new EnchantData.Enchantment(17, 3), new EnchantData.Enchantment(15, 4)), 4825),
                    new EnchantData(30, List.of(new EnchantData.Enchantment(4, 4), new EnchantData.Enchantment(41, 3)), 4828)));

            for (int count : new int[]{-1, 0}) {
                bytes.clear().writeByte(1).writeByte(5).writeIntLE(16);
                BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(bytes, count);
                bytes.writeByte(0).writeByte(0);
                BedrockTypes.STRING.write(bytes, count == 0 ? "x".repeat(257) : "invalid");
                bytes.writeByte(1);
                final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.PLAYER_ENCHANT_OPTIONS, bytes, user);
                assertThrows(IllegalArgumentException.class, () -> handler.getValue().handle(packet));
            }
            verifyNoMoreInteractions(table);
            bytes.clear().writeByte(0);
            handler.getValue().handle(new PacketWrapperImpl(ClientboundBedrockPackets.PLAYER_ENCHANT_OPTIONS, bytes, user));
            verify(table).setEnchantData(List.of());
        } finally {
            bytes.release();
        }
    }

    @Test
    void brewingProgressHasJavaTotalsAndTracksTheServerFuelCapacity() throws Exception {
        final var fixture = new Fixture();
        final var stand = new BrewingStandContainer(fixture.user, (byte) 7, null, null);
        fixture.inventory.setCurrentContainerClosed(false);
        fixture.inventory.setCurrentContainer(stand);
        when(fixture.user.get(ChannelStorage.class)).thenReturn(new ChannelStorage());

        try (var packets = mockStatic(PacketFactory.class)) {
            InventoryPackets.sendOpeningProgress(fixture.user, stand);
            final var countdown = fixture.receive(stand.containerId(), 0, 317);
            assertEquals((short) 0, countdown.get(Types.SHORT, 0));
            assertEquals((short) 317, countdown.get(Types.SHORT, 1));
            packets.verify(() -> PacketFactory.sendJavaContainerProperties(fixture.user, stand, (short) 2, (short) 400));
            packets.verify(() -> PacketFactory.sendJavaContainerProperties(fixture.user, stand, (short) 3, (short) 20));

            final var capacity = fixture.receive(stand.containerId(), 2, 24);
            assertFalse(capacity.isCancelled());
            assertEquals((short) 3, capacity.get(Types.SHORT, 0));
            assertEquals((short) 24, capacity.get(Types.SHORT, 1));
            fixture.receive(stand.containerId(), 0, 316);
            assertEquals(Map.of(0, 316, 2, 24), stand.getData());
            packets.verifyNoMoreInteractions();
        }
    }

    @Test
    void registeredHandlerRetainsFullSignedValuesBeforeJavaProjection() throws Exception {
        final BedrockProtocol protocol = mock(BedrockProtocol.class);
        InventoryPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.CONTAINER_SET_DATA),
                eq(ClientboundPackets26_4.CONTAINER_SET_DATA), handler.capture());
        final var fixture = new Fixture();
        final int[] values = {Integer.MIN_VALUE, Integer.MAX_VALUE, Short.MAX_VALUE + 1};
        final short[] javaProperties = {2, 0, 1};
        for (int property = 0; property < values.length; property++) {
            final var packet = fixture.receive(fixture.furnace.containerId(), property, values[property], handler.getValue());
            assertFalse(packet.isCancelled());
            assertEquals(5, packet.get(Types.VAR_INT, 0));
            assertEquals(javaProperties[property], packet.get(Types.SHORT, 0));
            assertEquals((short) values[property], packet.get(Types.SHORT, 1));
            assertEquals(Integer.valueOf(values[property]), fixture.furnace.getData(property));
        }
        assertEquals(3, fixture.furnace.serverDataRevision());
        assertEquals(0, fixture.furnace.serverRevision());
        fixture.receive(fixture.furnace.containerId(), 2, values[2], handler.getValue());
        assertEquals(3, fixture.furnace.serverDataRevision());
    }

    @Test
    void aReopenedBlastFurnaceReceivesTheProgressSentJustBeforeOpen() throws Exception {
        final var fixture = new Fixture();
        fixture.inventory.setCurrentContainerClosed(false);
        final var furnace = new BlastFurnaceContainer(fixture.user, (byte) 6, null, null);
        final int[] progress = {5, 496, 800, 0};
        for (int id = 0; id < progress.length; id++) {
            assertTrue(fixture.receive(furnace.containerId(), id, progress[id]).isCancelled());
        }
        fixture.inventory.setCurrentContainer(furnace);
        assertEquals(Map.of(0, 5, 1, 496, 2, 800, 3, 0), furnace.getData());
        assertEquals(0, furnace.serverRevision());
        try (var packets = mockStatic(PacketFactory.class)) {
            InventoryPackets.sendOpeningProgress(fixture.user, furnace);
            packets.verify(() -> PacketFactory.sendJavaContainerProperties(fixture.user, furnace, (short) 2, (short) 5));
            packets.verify(() -> PacketFactory.sendJavaContainerProperties(fixture.user, furnace, (short) 0, (short) 496));
            packets.verify(() -> PacketFactory.sendJavaContainerProperties(fixture.user, furnace, (short) 1, (short) 800));
            packets.verify(() -> PacketFactory.sendJavaContainerProperties(fixture.user, furnace, (short) 3, (short) 100));
            packets.verifyNoMoreInteractions();
        }
    }

    @Test
    void storedExperienceCannotOverwriteTheJavaCookDuration() throws Exception {
        final var fixture = new Fixture();
        try (var packets = mockStatic(PacketFactory.class)) {
            InventoryPackets.sendOpeningProgress(fixture.user, fixture.furnace);
            packets.verify(() -> PacketFactory.sendJavaContainerProperties(fixture.user, fixture.furnace, (short) 3, (short) 200));
        }
        assertTrue(fixture.receive(fixture.furnace.containerId(), 3, 12).isCancelled());
        assertEquals(12, fixture.furnace.getData(3));
    }

    @Test
    void unknownPropertiesStayNativeAndDistinguishMissingFromZero() throws Exception {
        final var fixture = new Fixture();
        assertNull(fixture.furnace.getData(Integer.MIN_VALUE));
        assertTrue(fixture.receive((byte) 5, Integer.MIN_VALUE, 0).isCancelled());
        final Map<Integer, Integer> snapshot = fixture.furnace.getData();
        assertEquals(Map.of(Integer.MIN_VALUE, 0), snapshot);
        assertThrows(UnsupportedOperationException.class, () -> snapshot.put(9, 1));
        assertTrue(fixture.receive((byte) 5, Integer.MIN_VALUE, Integer.MAX_VALUE).isCancelled());
        assertEquals(Map.of(Integer.MIN_VALUE, 0), snapshot);
        assertEquals(Integer.valueOf(Integer.MAX_VALUE), fixture.furnace.getData(Integer.MIN_VALUE));
        assertEquals(2, fixture.furnace.serverDataRevision());
    }

    @Test
    void unknownClosedAndReusedContainerIdsCannotShareRetainedProperties() throws Exception {
        final var fixture = new Fixture();
        assertTrue(fixture.receive((byte) 6, 0, 9).isCancelled());
        assertTrue(fixture.furnace.getData().isEmpty());
        fixture.receive((byte) 5, 0, 7);
        fixture.inventory.markPendingClose(fixture.furnace);
        assertTrue(fixture.receive((byte) 5, 0, 8).isCancelled());
        fixture.inventory.setCurrentContainerClosed(false);
        assertTrue(fixture.receive((byte) 5, 0, 9).isCancelled());
        final var reopened = new FurnaceContainer(fixture.user, (byte) 5, null, null);
        fixture.inventory.setCurrentContainer(reopened);
        assertTrue(reopened.getData().isEmpty());
        assertEquals(0, reopened.serverDataRevision());
        fixture.receive((byte) 5, 0, 10);
        assertEquals(Integer.valueOf(7), fixture.furnace.getData(0));
        assertEquals(Integer.valueOf(10), reopened.getData(0));
    }

    private static final class Fixture {
        private final UserConnection user = mock(UserConnection.class);
        private final InventoryTracker inventory = new InventoryTracker(this.user);
        private final FurnaceContainer furnace = new FurnaceContainer(this.user, (byte) 5, null, null);

        private Fixture() {
            when(this.user.get(InventoryTracker.class)).thenReturn(this.inventory);
            this.inventory.setCurrentContainer(this.furnace);
        }

        private PacketWrapper receive(final byte containerId, final int property, final int value) throws Exception {
            return this.receive(containerId, property, value, InventoryPackets::handleContainerData);
        }

        private PacketWrapper receive(final byte containerId, final int property, final int value,
                                      final PacketHandler handler) throws Exception {
            final ByteBuf bytes = Unpooled.buffer();
            try {
                bytes.writeByte(containerId);
                BedrockTypes.VAR_INT.writePrimitive(bytes, property);
                BedrockTypes.VAR_INT.writePrimitive(bytes, value);
                final var packet = new PacketWrapperImpl(ClientboundPackets26_4.CONTAINER_SET_DATA, bytes, this.user);
                handler.handle(packet);
                assertFalse(bytes.isReadable());
                return packet;
            } finally {
                bytes.release();
            }
        }
    }

}
