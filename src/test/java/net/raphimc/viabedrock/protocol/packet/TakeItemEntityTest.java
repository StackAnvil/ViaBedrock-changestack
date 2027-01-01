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
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.entity.DroppedItemEntity;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class TakeItemEntityTest {

    @Test
    void pickupUsesTheRemainingCountAfterPartialCollection() throws Exception {
        final var stack = new StructuredItem(7, 9, new StructuredDataContainer());
        final var drop = new DroppedItemEntity(null, 10, 11, 42, stack, 64);
        drop.updateStackSize(6);
        final var packet = take(drop);
        assertEquals(ClientboundPackets26_4.TAKE_ITEM_ENTITY, packet.getPacketType());
        assertEquals(42, packet.get(Types.VAR_INT, 0));
        assertEquals(93, packet.get(Types.VAR_INT, 1));
        assertEquals(6, packet.get(Types.VAR_INT, 2));
        drop.updateStackSize(0);
        assertTrue(take(drop).isCancelled());
    }

    @Test
    void arrowsAndTridentsAreSinglePickupsButUnrelatedActorsAreIgnored() throws Exception {
        final Entity actor = mock(Entity.class);
        when(actor.javaId()).thenReturn(32);
        for (final var type : new EntityTypes26_4[]{EntityTypes26_4.ARROW, EntityTypes26_4.TRIDENT}) {
            when(actor.javaType()).thenReturn(type);
            assertEquals(1, take(actor).get(Types.VAR_INT, 2));
        }
        when(actor.javaType()).thenReturn(EntityTypes26_4.PIG);
        assertTrue(take(actor).isCancelled());
        assertTrue(take(null).isCancelled());
    }

    @Test
    void pickupsRequireCompleteIdsAndLivingCollectorsOnJava() throws Exception {
        final var drop = new DroppedItemEntity(null, 10, 11, 42, new StructuredItem(7, 3, new StructuredDataContainer()), 64);
        assertTrue(take(drop, EntityTypes26_4.ITEM, new byte[]{11, 12}).isCancelled());
        assertTrue(take(drop, EntityTypes26_4.PLAYER, new byte[]{11, 12, 0}).isCancelled());
        assertTrue(take(drop, EntityTypes26_4.PLAYER, new byte[]{11, -128}).isCancelled());
        assertEquals(3, take(drop, EntityTypes26_4.ZOMBIE, new byte[]{11, 12}).get(Types.VAR_INT, 2));
    }

    private static PacketWrapperImpl take(final Entity entity) throws Exception {
        return take(entity, EntityTypes26_4.PLAYER, new byte[]{11, 12});
    }

    private static PacketWrapperImpl take(final Entity entity, final EntityTypes26_4 collectorType, final byte[] payload) throws Exception {
        final var user = mock(UserConnection.class, RETURNS_DEEP_STUBS);
        final var tracker = mock(EntityTracker.class);
        final var collector = mock(Entity.class);
        doReturn(tracker).when(user).get(EntityTracker.class);
        when(tracker.getEntityByRid(11)).thenReturn(entity);
        when(tracker.getEntityByRid(12)).thenReturn(collector);
        when(collector.javaId()).thenReturn(93);
        when(collector.javaType()).thenReturn(collectorType);
        final var protocol = new BedrockProtocol() {
            PacketWrapperImpl handle() throws Exception {
                final var input = Unpooled.wrappedBuffer(payload);
                try {
                    final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.TAKE_ITEM_ENTITY, input, user);
                    final var mapping = this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
                    mapping.applyType(packet);
                    mapping.handler().handle(packet);
                    assertEquals(0, input.readableBytes());
                    return packet;
                } finally {
                    input.release();
                }
            }
        };
        EntityPackets.register(protocol);
        return protocol.handle();
    }

}
