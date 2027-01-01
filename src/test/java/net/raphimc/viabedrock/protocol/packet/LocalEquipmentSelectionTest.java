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

import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.packet.mapping.PacketMapping;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.Map;
import java.util.UUID;
import net.raphimc.viabedrock.ConnectionFixtures;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.api.model.entity.LivingEntity;
import net.raphimc.viabedrock.api.model.entity.PlayerEntity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.EquipmentSlot;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import net.raphimc.viabedrock.protocol.types.item.NetworkItemStackContext;
import net.raphimc.viabedrock.protocol.types.item.NetworkItemStackDescriptorType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyByte;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyShort;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

final class LocalEquipmentSelectionTest {

    @BeforeAll
    static void loadItemCodecs() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
    }

    @Test
    void localEquipmentSelectsTheAuthoritativeHotbarSlotInCoreAndJava() throws Exception {
        final var fixture = new Fixture();
        final var packet = fixture.receive(1, 0, 0, 0);

        assertFalse(packet.isCancelled());
        assertEquals(0, fixture.inventory.getSelectedHotbarSlot());
        assertEquals(ClientboundPackets26_4.SET_HELD_SLOT, packet.getPacketType());
        assertEquals(0, packet.get(Types.VAR_INT, 0));
    }

    @Test
    void incompleteOrTrailingEquipmentCannotSwitchTheActiveSlot() throws Exception {
        final var fixture = new Fixture();
        final ByteBuf frame = Unpooled.buffer();
        try {
            BedrockTypes.UNSIGNED_VAR_LONG.writePrimitive(frame, 1);
            fixture.user.get(ItemRewriter.class).newItemType().write(frame, BedrockItem.empty());
            frame.writeByte(5).writeByte(5).writeByte(0);
            final int size = frame.readableBytes();
            frame.writeByte(0);
            for (final int length : new int[]{size - 1, size + 1}) {
                final var packet = fixture.decode(ClientboundBedrockPackets.MOB_EQUIPMENT, frame.slice(0, length));
                assertTrue(packet.isCancelled());
                assertEquals(1, fixture.inventory.getSelectedHotbarSlot());
            }
            assertFalse(fixture.decode(ClientboundBedrockPackets.MOB_EQUIPMENT, frame.slice(0, size)).isCancelled());
            assertEquals(5, fixture.inventory.getSelectedHotbarSlot());
        } finally {
            frame.release();
        }
    }

    @Test
    void offhandAndInvalidLocalSlotsLeaveSelectionAlone() throws Exception {
        final var fixture = new Fixture();

        assertTrue(fixture.receive(1, 0, 0, 119).isCancelled());
        assertTrue(fixture.receive(1, 9, 9, 0).isCancelled());
        assertTrue(fixture.receive(1, 0, 9, 0).isCancelled());
        assertEquals(1, fixture.inventory.getSelectedHotbarSlot());
    }

    @Test
    void localSelectionUsesTheSelectedSlotWithoutCopyingTheSuppliedStack() throws Exception {
        final var fixture = new Fixture();
        final var packet = fixture.receive(1, 0, 8, 0);
        assertFalse(packet.isCancelled());
        assertEquals(8, packet.get(Types.VAR_INT, 0));
        assertEquals(8, fixture.inventory.getSelectedHotbarSlot());
        assertTrue(fixture.inventory.getSelectedHotbarItem().isEmpty());
    }

    @Test
    void remoteSelectionDisplaysThePreviouslyStoredStackFromAnotherSlot() throws Exception {
        final var fixture = new Fixture();
        final var remote = new PlayerEntity(fixture.user, 2, 20, UUID.randomUUID(), mock(PlayerAbilities.class));
        when(fixture.user.get(EntityTracker.class).getEntityByRid(2)).thenReturn(remote);
        final var items = fixture.user.get(ItemRewriter.class);
        when(items.javaItem(any(BedrockItem.class))).thenAnswer(call -> new StructuredItem(call.<BedrockItem>getArgument(0).identifier(), 1));

        fixture.receive(2, 0, 0, 0, 301);
        fixture.receive(2, 1, 1, 0, 302);
        assertEquals(301, fixture.receive(2, 2, 0, 0, 303).get(VersionedTypes.V26_4.item, 0).identifier());
        fixture.receive(2, 0, 0, 119, 304);
        assertEquals(303, fixture.receive(2, 0, 2, 0, 305).get(VersionedTypes.V26_4.item, 0).identifier());
        assertEquals(302, fixture.receive(2, 2, 1, 0, 306).get(VersionedTypes.V26_4.item, 0).identifier());
        assertEquals(1, fixture.inventory.getSelectedHotbarSlot());
    }

    @Test
    void remoteEquipmentDoesNotSelectTheLocalHotbar() throws Exception {
        final var fixture = new Fixture();
        final var packet = fixture.receive(2, 0, 0, 0);

        assertFalse(packet.isCancelled());
        assertEquals(ClientboundPackets26_4.SET_EQUIPMENT, packet.getPacketType());
        assertEquals(20, packet.get(Types.VAR_INT, 0));
        assertEquals(1, fixture.inventory.getSelectedHotbarSlot());
    }

    @Test
    void nonPlayerEquipmentUsesTheHandIndexInsteadOfTheHotbarSelection() throws Exception {
        final var fixture = new Fixture();
        assertEquals((byte) EquipmentSlot.MAINHAND.ordinal(), fixture.receive(2, 0, 4, 0).get(Types.BYTE, 0));
        assertEquals((byte) EquipmentSlot.OFFHAND.ordinal(), fixture.receive(2, 1, 1, 0).get(Types.BYTE, 0));
        assertTrue(fixture.receive(2, 2, 2, 0).isCancelled());
        assertEquals((byte) EquipmentSlot.MAINHAND.ordinal(), fixture.receive(2, 0, 2, 120).get(Types.BYTE, 0));
        assertEquals((byte) EquipmentSlot.OFFHAND.ordinal(), fixture.receive(2, 0, 0, 119).get(Types.BYTE, 0));
    }

    @Test
    void wolfArmorChangesHurtFeedbackOnlyWhileEquippedAndForAbsorbedCauses() throws Exception {
        final var fixture = new Fixture();
        final var wolf = mock(LivingEntity.class, CALLS_REAL_METHODS);
        when(wolf.type()).thenReturn("minecraft:wolf");
        doNothing().when(wolf).playSound(any(String.class));
        when(fixture.user.get(EntityTracker.class).getEntityByRid(3)).thenReturn(wolf);
        final var items = fixture.user.get(ItemRewriter.class);
        when(items.itemIdentifier(any(BedrockItem.class))).thenAnswer(call ->
                call.<BedrockItem>getArgument(0).identifier() == 723 ? "minecraft:wolf_armor" : null);

        fixture.armor(3, 723);
        fixture.hurt(3, 2);
        fixture.hurt(3, 33);
        verify(wolf, times(2)).playSound("hurt.reduced");
        fixture.hurt(3, 9);
        verify(wolf).playSound("hurt");
        fixture.clearArmor(3);
        fixture.hurt(3, 2);
        verify(wolf, times(2)).playSound("hurt");
    }

    @Test
    void armorRefreshSkipsNonLivingTargetsAndTheLocalPlayer() throws Exception {
        final var fixture = new Fixture();
        when(fixture.user.get(EntityTracker.class).getEntityByRid(3)).thenReturn(mock(Entity.class));
        assertTrue(fixture.clearArmor(3).isCancelled());
        assertTrue(fixture.clearArmor(1).isCancelled());
    }

    @Test
    void sulfurCubeShowsTheHeldBlockInsideItsBodyEvenAfterAnArmorRefresh() throws Exception {
        final var fixture = new Fixture();
        final var cube = fixture.user.get(EntityTracker.class).getEntityByRid(2);
        when(cube.javaType()).thenReturn(EntityTypes26_4.SULFUR_CUBE);
        final var items = fixture.user.get(ItemRewriter.class);
        final var block = new StructuredItem(46, 1);
        when(items.javaItem(any(BedrockItem.class))).thenReturn(block);

        final var equipment = fixture.receive(2, 0, 0, 0);
        assertEquals((byte) (EquipmentSlot.MAINHAND.ordinal() | Byte.MIN_VALUE), equipment.get(Types.BYTE, 0));
        assertEquals((byte) EquipmentSlot.BODY.ordinal(), equipment.get(Types.BYTE, 1));
        assertEquals(block, equipment.get(VersionedTypes.V26_4.item, 1));

        assertEquals((byte) EquipmentSlot.HEAD.ordinal(), fixture.clearArmor(2).get(Types.BYTE, 3));
    }

    private static final class Fixture {
        private final UserConnection user = mock(UserConnection.class);
        private final InventoryContainer inventory = new InventoryContainer(this.user);
        private final TestProtocol protocol = new TestProtocol();

        private Fixture() {
            this.inventory.setSelectedHotbarSlot(1);
            final var inventoryTracker = mock(InventoryTracker.class);
            when(inventoryTracker.getInventoryContainer()).thenReturn(this.inventory);
            final var entities = mock(EntityTracker.class);
            when(entities.getEntityByRid(1)).thenReturn(mock(ClientPlayerEntity.class));
            final var remote = mock(LivingEntity.class);
            when(remote.javaId()).thenReturn(20);
            when(entities.getEntityByRid(2)).thenReturn(remote);
            final var context = mock(NetworkItemStackContext.class);
            when(context.createNetworkItem(anyInt(), anyShort(), anyByte(), anyInt()))
                    .thenAnswer(call -> new BedrockItem((int) call.getArgument(0), (short) call.getArgument(1), (byte) call.getArgument(2)));
            final var items = mock(ItemRewriter.class);
            when(items.newItemType()).thenReturn(new NetworkItemStackDescriptorType(0, false, context));
            final Map<Class<?>, Object> storage = Map.of(
                    EntityTracker.class, entities, InventoryTracker.class, inventoryTracker, ItemRewriter.class, items);
            ConnectionFixtures.bindStorage(this.user, storage);
            final var info = mock(ProtocolInfo.class, RETURNS_DEEP_STUBS);
            when(info.getClientState()).thenReturn(State.PLAY);
            when(this.user.getProtocolInfo()).thenReturn(info);
        }

        private PacketWrapper receive(final long actor, final int slot, final int selected, final int container) throws Exception {
            return this.receive(actor, slot, selected, container, 312);
        }

        private PacketWrapper receive(final long actor, final int slot, final int selected, final int container, final int itemId) throws Exception {
            final ByteBuf input = Unpooled.buffer();
            try {
                BedrockTypes.UNSIGNED_VAR_LONG.writePrimitive(input, actor);
                writeItem(input, itemId);
                input.writeByte(slot).writeByte(selected).writeByte(container);
                return this.decode(ClientboundBedrockPackets.MOB_EQUIPMENT, input);
            } finally {
                input.release();
            }
        }

        private static void writeItem(final ByteBuf input, final int itemId) {
            input.writeShortLE(itemId).writeShortLE(1);
            BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(input, 0);
            input.writeBoolean(false);
            BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(input, 0);
            BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(input, 10);
            input.writeZero(10);
        }

        private void hurt(final long target, final int cause) throws Exception {
            final ByteBuf event = Unpooled.buffer();
            try {
                BedrockTypes.UNSIGNED_VAR_LONG.writePrimitive(event, target);
                event.writeByte(81);
                BedrockTypes.VAR_INT.writePrimitive(event, cause);
                event.writeBoolean(false);
                assertTrue(this.decode(ClientboundBedrockPackets.ENTITY_EVENT, event).isCancelled());
            } finally {
                event.release();
            }
        }

        private PacketWrapper clearArmor(final long target) throws Exception {
            return this.armor(target, 0);
        }

        private PacketWrapper armor(final long target, final int body) throws Exception {
            final ByteBuf armor = Unpooled.buffer();
            try {
                BedrockTypes.UNSIGNED_VAR_LONG.writePrimitive(armor, target);
                final var items = this.user.get(ItemRewriter.class);
                for (int slot = 0; slot < 5; slot++) {
                    if (slot == 4 && body != 0) {
                        writeItem(armor, body);
                    } else {
                        items.newItemType().write(armor, BedrockItem.empty());
                    }
                }
                return this.decode(ClientboundBedrockPackets.MOB_ARMOR_EQUIPMENT, armor);
            } finally {
                armor.release();
            }
        }

        private PacketWrapper decode(final ClientboundBedrockPackets type, final ByteBuf input) throws Exception {
            final var packet = new PacketWrapperImpl(type, input, this.user);
            final var mapping = this.protocol.mapping(packet);
            mapping.applyType(packet);
            mapping.handler().handle(packet);
            assertFalse(input.isReadable());
            return packet;
        }

    }

    private static final class TestProtocol extends BedrockProtocol {
        private TestProtocol() {
            EntityPackets.register(this);
        }

        private PacketMapping mapping(final PacketWrapper packet) {
            return this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
        }

    }

}
