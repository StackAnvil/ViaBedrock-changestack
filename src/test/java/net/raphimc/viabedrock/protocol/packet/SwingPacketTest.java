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

import net.raphimc.viabedrock.protocol.data.enums.Direction;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.data.EnumTypes;
import com.viaversion.viaversion.api.minecraft.item.data.SwingAnimation;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.NativeActorAttack;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.protocol.ActorSwingPacketFactory;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ActorSwingSource;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.HandSlot;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PlayerAuthInputData;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.model.EntityEffect;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.api.model.entity.LivingEntity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class SwingPacketTest {

    @Test
    void offhandSwingsRequireParityAndNeverFallBackToTheMainHand() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var protocol = mock(BedrockProtocol.class);
        EntityPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.ANIMATE), eq(ClientboundPackets26_4.ANIMATE), handler.capture());
        final var user = mock(UserConnection.class);
        final var session = mock(GameSessionStorage.class);
        final var tracker = mock(EntityTracker.class);
        final var actor = mock(LivingEntity.class);
        when(user.get(GameSessionStorage.class)).thenReturn(session);
        when(user.get(EntityTracker.class)).thenReturn(tracker);
        when(tracker.getEntityByRid(7)).thenReturn(actor);
        when(actor.javaId()).thenReturn(41);

        assertTrue(swing(handler.getValue(), user, 1, "interact").isCancelled());
        final var main = swing(handler.getValue(), user, 0, null);
        assertFalse(main.isCancelled());
        assertEquals(0, main.get(Types.VAR_INT, 1));

        when(session.isOffhandParity()).thenReturn(true);
        final var offhand = swing(handler.getValue(), user, 1, "interact");
        assertFalse(offhand.isCancelled());
        assertEquals(ClientboundPackets26_4.SWING_ANIMATION, offhand.getPacketType());
        assertEquals(41, offhand.get(Types.VAR_INT, 0));
        assertEquals(1, offhand.get(Types.VAR_INT, 1));
        assertTrue(swing(handler.getValue(), user, 2, null).isCancelled());
        when(tracker.getEntityByRid(7)).thenReturn(mock(Entity.class));
        assertTrue(swing(handler.getValue(), user, 0, null).isCancelled());
    }

    @Test
    void unknownSwingSourceReportsMalformedAnimateAndDisconnectsBeforeStartingTheSwing() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var protocol = mock(BedrockProtocol.class);
        EntityPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.ANIMATE), eq(ClientboundPackets26_4.ANIMATE), handler.capture());
        final var user = mock(UserConnection.class);
        final var tracker = mock(EntityTracker.class);
        final var player = mock(ClientPlayerEntity.class);
        when(user.get(EntityTracker.class)).thenReturn(tracker);
        when(tracker.getEntityByRid(7)).thenReturn(player);
        final var input = Unpooled.buffer();
        try (var disconnect = mockStatic(BedrockProtocol.class)) {
            input.writeByte(1).writeByte(7).writeFloatLE(7F);
            BedrockTypes.OPTIONAL_STRING.write(input, "fixture");
            input.writeByte(0);
            final var packet = spy(new PacketWrapperImpl(ClientboundBedrockPackets.ANIMATE, input, user));
            final var warning = spy(new PacketWrapperImpl(ServerboundBedrockPackets.PACKET_VIOLATION_WARNING, null, user));
            doReturn(warning).when(packet).create(ServerboundBedrockPackets.PACKET_VIOLATION_WARNING);
            doNothing().when(warning).sendToServer(BedrockProtocol.class);
            handler.getValue().handle(packet);
            assertTrue(packet.isCancelled());
            verify(player, never()).startSwing(any());
            verify(warning).sendToServer(BedrockProtocol.class);
            assertEquals(0, warning.get(BedrockTypes.VAR_INT, 0));
            assertEquals(2, warning.get(BedrockTypes.VAR_INT, 1));
            assertEquals(44, warning.get(BedrockTypes.VAR_INT, 2));
            assertEquals("This value is bound to 'ActorSwingSource' and expects one of the following strings: "
                    + "'none', 'build', 'mine', ... (6 others). Found: '<invalid>'\nreadNoHeader failed! packetId: 44", warning.get(BedrockTypes.STRING, 0));
            disconnect.verify(() -> BedrockProtocol.kickForIllegalState(eq(user), anyString()));
        } finally {
            input.release();
        }
    }

    @Test
    void actorHitSendsOneTransactionWithSwingsOnlyWhenTheHandCanRestart() {
        final var user = mock(UserConnection.class);
        final var tracker = mock(EntityTracker.class);
        when(user.get(EntityTracker.class)).thenReturn(tracker);
        when(user.get(InventoryTracker.class)).thenReturn(mock(InventoryTracker.class, RETURNS_DEEP_STUBS));
        when(user.get(ItemRewriter.class)).thenReturn(mock(ItemRewriter.class));
        final var attack = new NativeActorAttack(8, UUID.randomUUID(), UUID.randomUUID(), Position3f.ZERO);
        final var target = mock(Entity.class);
        when(target.runtimeId()).thenReturn(17L);
        when(tracker.nativeAttackTarget(attack)).thenReturn(target);
        final var player = mock(ClientPlayerEntity.class);
        when(tracker.getClientPlayer()).thenReturn(player);
        when(player.startSwing(HandSlot.Mainhand)).thenReturn(true, false);
        final var sent = new ArrayList<ServerboundBedrockPackets>();
        try (var packets = mockStatic(PacketWrapper.class)) {
            packets.when(() -> PacketWrapper.create(any(ServerboundBedrockPackets.class), eq(user))).thenAnswer(call -> {
                final ServerboundBedrockPackets type = call.getArgument(0);
                final var packet = spy(new PacketWrapperImpl(type, null, user));
                doAnswer(send -> {
                    sent.add(type);
                    if (type == ServerboundBedrockPackets.INVENTORY_TRANSACTION) {
                        assertEquals(17L, packet.get(BedrockTypes.UNSIGNED_VAR_LONG, 0));
                    } else {
                        assertEquals("attack", packet.get(BedrockTypes.OPTIONAL_STRING, 0));
                    }
                    return null;
                }).when(packet).sendToServer(BedrockProtocol.class);
                return packet;
            });
            ClientPlayerPackets.handleNativeActorAttack(user, attack);
            assertEquals(List.of(ServerboundBedrockPackets.ANIMATE, ServerboundBedrockPackets.INVENTORY_TRANSACTION,
                    ServerboundBedrockPackets.ANIMATE), sent);
            sent.clear();
            ClientPlayerPackets.handleNativeActorAttack(user, attack);
            assertEquals(List.of(ServerboundBedrockPackets.INVENTORY_TRANSACTION), sent);
        }
    }

    @Test
    void heldMiningUsesThePreviousHandsRestartTimeAndNeverReportsAnAirMiss() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var protocol = mock(BedrockProtocol.class);
        ClientPlayerPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerServerbound(eq(ServerboundPackets26_3.PUNCH), eq(ServerboundBedrockPackets.ANIMATE), handler.capture());
        final var user = mock(UserConnection.class);
        final var tracker = mock(EntityTracker.class);
        final var inventory = mock(InventoryTracker.class, RETURNS_DEEP_STUBS);
        final var items = mock(ItemRewriter.class);
        when(user.get(EntityTracker.class)).thenReturn(tracker);
        final var session = mock(GameSessionStorage.class);
        when(session.isBlockBreakingServerAuthoritative()).thenReturn(true);
        when(user.get(GameSessionStorage.class)).thenReturn(session);
        when(user.get(InventoryTracker.class)).thenReturn(inventory);
        when(user.get(ItemRewriter.class)).thenReturn(items);
        when(items.swingDuration(inventory.getOffhandContainer().getItem(0))).thenReturn(6);
        final var player = new ClientPlayerEntity(user, 7, UUID.randomUUID(), new PlayerAbilities(1, (byte) 0, (byte) 0));
        when(tracker.getClientPlayer()).thenReturn(player);
        player.startSwing(HandSlot.Offhand);
        for (int tick = 0; tick < 3; tick++) {
            player.tick();
        }
        player.setBlockBreakingInfo(new ClientPlayerEntity.BlockBreakingInfo(new BlockPosition(2, 65, 3), Direction.NORTH));
        try (var replies = mockStatic(ActorSwingPacketFactory.class)) {
            final var early = new PacketWrapperImpl(ServerboundPackets26_3.PUNCH, null, user);
            handler.getValue().handle(early);
            assertTrue(early.isCancelled());
            replies.verifyNoInteractions();
            player.tick();
            final var restart = new PacketWrapperImpl(ServerboundPackets26_3.PUNCH, null, user);
            handler.getValue().handle(restart);
            assertTrue(restart.isCancelled());
            replies.verify(() -> ActorSwingPacketFactory.sendSwing(user, 7, ActorSwingSource.Mine, HandSlot.Mainhand));
            assertFalse(player.authInputData().contains(PlayerAuthInputData.MissedSwing));
        }
    }

    @Test
    void earlyAirClickStillReportsMissWithoutRestartingThePreviousHand() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var protocol = mock(BedrockProtocol.class);
        ClientPlayerPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerServerbound(eq(ServerboundPackets26_3.PUNCH), eq(ServerboundBedrockPackets.ANIMATE), handler.capture());
        final var user = mock(UserConnection.class);
        final var tracker = mock(EntityTracker.class);
        final var inventory = mock(InventoryTracker.class, RETURNS_DEEP_STUBS);
        final var items = mock(ItemRewriter.class);
        when(user.get(EntityTracker.class)).thenReturn(tracker);
        when(user.get(GameSessionStorage.class)).thenReturn(mock(GameSessionStorage.class));
        when(user.get(InventoryTracker.class)).thenReturn(inventory);
        when(user.get(ItemRewriter.class)).thenReturn(items);
        when(items.swingDuration(inventory.getOffhandContainer().getItem(0))).thenReturn(6);
        final var player = new ClientPlayerEntity(user, 7, UUID.randomUUID(), new PlayerAbilities(1, (byte) 0, (byte) 0));
        when(tracker.getClientPlayer()).thenReturn(player);
        player.startSwing(HandSlot.Offhand);
        for (int tick = 0; tick < 3; tick++) {
            player.tick();
        }
        final var early = new PacketWrapperImpl(ServerboundPackets26_3.PUNCH, null, user);
        handler.getValue().handle(early);
        assertTrue(player.authInputData().contains(PlayerAuthInputData.MissedSwing));
        assertTrue(early.isCancelled());

        player.authInputData().clear();
        player.tick();
        final var ready = new PacketWrapperImpl(ServerboundPackets26_3.PUNCH, null, user);
        handler.getValue().handle(ready);
        assertFalse(ready.isCancelled());
        assertEquals("attack", ready.get(BedrockTypes.OPTIONAL_STRING, 0));
        assertTrue(player.authInputData().contains(PlayerAuthInputData.MissedSwing));
    }

    @Test
    void localRepliesKeepTheSourceAndOnlyRestartAfterHalfThePreviousHandsDuration() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var protocol = mock(BedrockProtocol.class);
        EntityPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.ANIMATE), eq(ClientboundPackets26_4.ANIMATE), handler.capture());
        final var user = mock(UserConnection.class);
        final var tracker = mock(EntityTracker.class);
        final var session = mock(GameSessionStorage.class);
        final var inventory = mock(InventoryTracker.class, RETURNS_DEEP_STUBS);
        final var items = mock(ItemRewriter.class);
        when(user.get(EntityTracker.class)).thenReturn(tracker);
        when(user.get(GameSessionStorage.class)).thenReturn(session);
        when(user.get(InventoryTracker.class)).thenReturn(inventory);
        when(user.get(ItemRewriter.class)).thenReturn(items);
        when(items.swingDuration(inventory.getOffhandContainer().getItem(0))).thenReturn(10);
        final var player = new ClientPlayerEntity(user, 7, UUID.randomUUID(), new PlayerAbilities(1, (byte) 0, (byte) 0));
        when(tracker.getEntityByRid(7)).thenReturn(player);
        final var haste = new EntityEffect("minecraft:haste", 1, 200, false, false);
        player.effects().put(haste.identifier(), haste);
        try (var replies = mockStatic(ActorSwingPacketFactory.class)) {
            assertTrue(swing(handler.getValue(), user, 1, "interact").isCancelled());
            when(session.isOffhandParity()).thenReturn(true);
            final var offhand = swing(handler.getValue(), user, 1, "interact");
            assertFalse(offhand.isCancelled());
            // Java applies haste to the packet's base duration itself.
            assertEquals(new SwingAnimation(EnumTypes.SWING_ANIMATION1_21_11.idFromName("whack"), 10),
                    offhand.get(SwingAnimation.TYPE, 0));
            replies.verify(() -> ActorSwingPacketFactory.sendSwing(user, 7, ActorSwingSource.Interact, HandSlot.Offhand));
            for (int tick = 0; tick < 4; tick++) {
                player.tick();
                assertTrue(swing(handler.getValue(), user, 0, "attack").isCancelled());
            }
            player.tick();
            assertFalse(swing(handler.getValue(), user, 0, null).isCancelled());
            replies.verify(() -> ActorSwingPacketFactory.sendSwing(user, 7, ActorSwingSource.None, HandSlot.Mainhand));
            when(tracker.getEntityByRid(7)).thenReturn(mock(LivingEntity.class));
            assertFalse(swing(handler.getValue(), user, 0, "attack").isCancelled());
            replies.verifyNoMoreInteractions();
        }
    }

    private static PacketWrapperImpl swing(final PacketHandler handler, final UserConnection user, final int hand,
                                           final String source) throws Exception {
        final var input = Unpooled.buffer();
        try {
            input.writeByte(1).writeByte(7).writeFloatLE(0F);
            BedrockTypes.OPTIONAL_STRING.write(input, source);
            input.writeByte(hand);
            final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.ANIMATE, input, user);
            handler.handle(packet);
            assertFalse(input.isReadable());
            return packet;
        } finally {
            input.release();
        }
    }

}
