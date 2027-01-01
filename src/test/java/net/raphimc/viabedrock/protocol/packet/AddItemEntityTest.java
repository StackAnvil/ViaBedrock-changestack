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
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

final class AddItemEntityTest {

    @Test
    void malformedSpawnsCannotReplaceAnExistingDrop() throws Exception {
        final var user = mock(UserConnection.class, RETURNS_DEEP_STUBS);
        final var tracker = mock(EntityTracker.class);
        final var items = mock(ItemRewriter.class);
        doReturn(tracker).when(user).get(EntityTracker.class);
        doReturn(items).when(user).get(ItemRewriter.class);
        // Supply a decoded stack so this test isolates the spawn frame from item codec changes.
        when(items.newItemType()).thenReturn(new Type<>(BedrockItem.class) {
            @Override
            public BedrockItem read(final ByteBuf buffer) {
                return new BedrockItem(buffer.readShortLE(), (short) 0, (byte) 1);
            }

            @Override
            public void write(final ByteBuf buffer, final BedrockItem value) {
                buffer.writeShortLE(value.identifier());
            }
        });
        final var protocol = new BedrockProtocol() {
            void spawn(final float height, final float velocity, final byte... tail) throws Exception {
                final var input = Unpooled.buffer();
                try {
                    input.writeByte(20).writeByte(11);
                    input.writeShortLE(264);
                    input.writeZero(4).writeFloatLE(height).writeZero(8).writeFloatLE(velocity).writeZero(4);
                    input.writeByte(0).writeBytes(tail);
                    final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.ADD_ITEM_ENTITY, input, user);
                    final var mapping = this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
                    mapping.applyType(packet);
                    mapping.handler().handle(packet);
                    assertTrue(packet.isCancelled());
                } finally {
                    input.release();
                }
            }
        };
        EntityPackets.register(protocol);
        protocol.spawn(0, 0, (byte) 1, (byte) 0);
        protocol.spawn(0, 0);
        protocol.spawn(Float.NaN, 0, (byte) 0);
        protocol.spawn(0, Float.POSITIVE_INFINITY, (byte) 0);
        verify(tracker, never()).getNextJavaEntityId();
        verify(items, never()).javaItem(any(BedrockItem.class));
    }

}
