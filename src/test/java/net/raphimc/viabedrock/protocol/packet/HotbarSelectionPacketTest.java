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
import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.model.entity.FoodUseFeed;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HotbarSelectionPacketTest {

    @Test
    void serverSelectionEndsFoodUseBeforeTheJavaEquipmentReply() throws Exception {
        final Fixture fixture = new Fixture();
        final FoodUseFeed feed = fixture.startEating();
        fixture.serverSelection(2, false, false);
        fixture.serverSelection(0, true, true);
        assertTrue(feed.active());
        fixture.serverSelection(2, true, true);
        assertFalse(feed.active());
        fixture.serverSelection(0, true, true);
        assertFalse(feed.release());

        feed.start(5 << 16);
        fixture.serverSelection(2, true, true);
        feed.start(6 << 16);
        assertTrue(feed.release());
    }

    @Test
    void onlyTheFinalItemReportedByJavaRefreshesTheHoveredActor() throws Exception {
        final Fixture fixture = new Fixture();
        final BedrockItem[] items = fixture.inventory.getItems();
        for (int slot = 0; slot < 9; slot++) {
            final BedrockItem item = new BedrockItem(slot + 1);
            item.setAmount(slot + 2);
            items[slot] = item;
        }
        items[5] = items[4].copy();
        final CompoundTag tag = new CompoundTag();
        tag.putInt("Damage", 470);
        final CompoundTag display = new CompoundTag();
        display.putString("Name", "North");
        tag.put("display", display);
        items[5].setTag(tag);
        fixture.inventory.setItems(items);

        final EntityTracker entities = mock(EntityTracker.class);
        final ClientPlayerEntity player = mock(ClientPlayerEntity.class);
        when(entities.getClientPlayer()).thenReturn(player);
        when(player.foodUseFeed()).thenReturn(new FoodUseFeed());
        when(player.hoveredActorRuntimeId()).thenReturn(174L);
        fixture.stores.put(EntityTracker.class, entities);
        fixture.stores.put(ItemRewriter.class, mock(ItemRewriter.class));
        final PacketWrapper equipment = mock(PacketWrapper.class);
        final PacketWrapper update = mock(PacketWrapper.class);
        try (var packets = mockStatic(PacketWrapper.class)) {
            packets.when(() -> PacketWrapper.create(ServerboundBedrockPackets.INTERACT, fixture.user)).thenReturn(update);
            for (int slot : new int[]{8, 3, 0}) {
                fixture.serverSelection(slot, true, true);
                assertEquals(slot, fixture.inventory.getSelectedHotbarSlot());
                assertSame(items[slot], fixture.inventory.getSelectedHotbarItem());
                assertArrayEquals(items, fixture.inventory.getItems());
            }
            fixture.serverSelection(1, false, false);
            fixture.serverSelection(8, true, true);
            fixture.inventory.setSelectedHotbarSlot(0, equipment);
            verifyNoInteractions(update);

            fixture.serverSelection(3, true, true);
            fixture.serverSelection(3, true, true);
            fixture.serverSelection(7, true, true);
            verifyNoInteractions(update);
            fixture.inventory.setSelectedHotbarSlot(7, equipment);
            verify(update).sendToServer(BedrockProtocol.class);

            // Local MobEquipment selects the slot without a PlayerHotbar packet.
            assertTrue(fixture.inventory.setSelectedHotbarSlot(4));
            fixture.inventory.setSelectedHotbarSlot(4, equipment);
            fixture.serverSelection(5, true, true);
            fixture.inventory.setSelectedHotbarSlot(5, equipment);
            verify(update, times(2)).write(BedrockTypes.UNSIGNED_VAR_LONG, 174L);
            verify(update, times(2)).sendToServer(BedrockProtocol.class);
            packets.verify(() -> PacketWrapper.create(ServerboundBedrockPackets.MOB_EQUIPMENT, fixture.user), never());
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {Integer.MIN_VALUE, -1, 9, 255, 256, 264, Integer.MAX_VALUE})
    void invalidServerSelectionsLeaveHeldStateUntouched(final int slot) throws Exception {
        final Fixture fixture = new Fixture();
        assertTrue(fixture.inventory.setSelectedHotbarSlot(4));
        fixture.serverSelection(slot, true, false);
        assertEquals(4, fixture.inventory.getSelectedHotbarSlot());
    }

    @Test
    void malformedSelectionsLeaveTheHeldItemUntouchedUntilValidUpdate() throws Exception {
        final Fixture fixture = new Fixture();
        assertTrue(fixture.inventory.setSelectedHotbarSlot(4));
        for (byte[] bytes : new byte[][]{{8, 0, 1, 0}, {8, 0}, {(byte) 0x80}, {8, 1, 1}}) {
            final var input = Unpooled.wrappedBuffer(bytes);
            try {
                final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.PLAYER_HOTBAR, input, fixture.user);
                fixture.protocol.clientbound(packet);
                assertTrue(packet.isCancelled());
                assertEquals(4, fixture.inventory.getSelectedHotbarSlot());
            } finally {
                input.release();
            }
        }
        fixture.serverSelection(8, true, true);
        assertEquals(8, fixture.inventory.getSelectedHotbarSlot());
    }

    @Test
    void serverNotificationWithoutSelectionDoesNotChangeHeldState() throws Exception {
        final Fixture fixture = new Fixture();
        assertTrue(fixture.inventory.setSelectedHotbarSlot(4));
        fixture.serverSelection(8, false, false);
        assertEquals(4, fixture.inventory.getSelectedHotbarSlot());
    }

    @ParameterizedTest
    @ValueSource(ints = {Short.MIN_VALUE, -257, -256, -1, 9, 255, 256, 264, Short.MAX_VALUE})
    void javaSlotsAreRejectedBeforeByteNarrowing(final int slot) throws Exception {
        final Fixture fixture = new Fixture();
        assertTrue(fixture.inventory.setSelectedHotbarSlot(4));
        final FoodUseFeed feed = fixture.startEating();
        final var input = Unpooled.buffer();
        try {
            input.writeShort(slot);
            final PacketWrapper packet = new PacketWrapperImpl(ServerboundPackets26_3.SET_CARRIED_ITEM, input, fixture.user);
            fixture.protocol.serverbound(packet);
            assertTrue(packet.isCancelled());
            assertFalse(input.isReadable());
            assertTrue(feed.active());
            assertEquals(4, fixture.inventory.getSelectedHotbarSlot());
        } finally {
            input.release();
        }
    }

    private static final class Fixture {
        private final Map<Class<?>, Object> stores = new HashMap<>();
        private final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) -> {
                    if (method.getName().equals("get")) {
                        return this.stores.get(args[0]);
                    }
                    if (method.getName().equals("getProtocolInfo")) {
                        return mock(ProtocolInfo.class, RETURNS_DEEP_STUBS);
                    }
                    throw new AssertionError(method);
                });
        private final TestProtocol protocol = new TestProtocol();
        private final InventoryContainer inventory;

        private Fixture() {
            this.stores.put(InventoryRequestTracker.class, new InventoryRequestTracker(this.user) {
                @Override
                public boolean isPredictingClick() {
                    return true;
                }
            });
            final InventoryTracker tracker = new InventoryTracker(this.user);
            this.stores.put(InventoryTracker.class, tracker);
            this.inventory = tracker.getInventoryContainer();
        }

        private FoodUseFeed startEating() {
            final EntityTracker entities = mock(EntityTracker.class);
            final ClientPlayerEntity player = mock(ClientPlayerEntity.class);
            final FoodUseFeed feed = new FoodUseFeed();
            when(entities.getClientPlayer()).thenReturn(player);
            when(player.foodUseFeed()).thenReturn(feed);
            this.stores.put(EntityTracker.class, entities);
            feed.start(5 << 16);
            return feed;
        }

        private void serverSelection(final int slot, final boolean select, final boolean accepted) throws Exception {
            final var input = Unpooled.buffer();
            final var output = Unpooled.buffer();
            try {
                BedrockTypes.UNSIGNED_VAR_INT.write(input, slot);
                input.writeByte(this.inventory.containerId());
                input.writeBoolean(select);
                final PacketWrapper packet = new PacketWrapperImpl(ClientboundBedrockPackets.PLAYER_HOTBAR, input, this.user);
                this.protocol.clientbound(packet);
                assertEquals(!accepted, packet.isCancelled());
                assertFalse(input.isReadable());
                if (accepted) {
                    packet.writeToBuffer(output);
                    assertEquals(ClientboundPackets26_4.SET_HELD_SLOT.getId(), Types.VAR_INT.readPrimitive(output));
                    assertEquals(slot, Types.VAR_INT.readPrimitive(output));
                    assertFalse(output.isReadable());
                }
            } finally {
                input.release();
                output.release();
            }
        }
    }

    private static final class TestProtocol extends BedrockProtocol {
        private TestProtocol() {
            InventoryPackets.register(this);
        }

        private void clientbound(final PacketWrapper packet) throws Exception {
            final var mapping = this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
            mapping.applyType(packet);
            mapping.handler().handle(packet);
        }

        private void serverbound(final PacketWrapper packet) throws Exception {
            final var mapping = this.serverboundMappings.mappedPacket(State.PLAY, packet.getId());
            mapping.applyType(packet);
            mapping.handler().handle(packet);
        }
    }

}
