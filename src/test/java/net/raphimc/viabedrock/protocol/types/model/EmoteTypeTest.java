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
package net.raphimc.viabedrock.protocol.types.model;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import java.util.UUID;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.model.EmoteData;
import net.raphimc.viabedrock.protocol.packet.OtherPlayerPackets;
import net.raphimc.viabedrock.protocol.provider.EmoteProvider;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

final class EmoteTypeTest {

    @Test
    void readsThe2259FieldOrderAndPreservesUnsignedDuration() {
        final var buffer = Unpooled.buffer();
        final UUID id = UUID.randomUUID();
        try {
            BedrockTypes.UNSIGNED_VAR_LONG.writePrimitive(buffer, 300);
            BedrockTypes.STRING.write(buffer, id.toString());
            BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(buffer, -1);
            BedrockTypes.STRING.write(buffer, "12345");
            BedrockTypes.STRING.write(buffer, "platform");
            buffer.writeByte(3);
            assertEquals(new EmoteData(300, id, 0xFFFFFFFFL, "12345", "platform", 3), BedrockTypes.EMOTE.read(buffer));
            assertFalse(buffer.isReadable());
        } finally {
            buffer.release();
        }
    }

    @Test
    void writesAnActorIdAndStringIdentityBeforeTheDuration() {
        final var buffer = Unpooled.buffer();
        final UUID id = UUID.randomUUID();
        try {
            BedrockTypes.EMOTE.write(buffer, new EmoteData(129, id, 130, "", "", 0));
            assertEquals(129, BedrockTypes.UNSIGNED_VAR_LONG.readPrimitive(buffer));
            assertEquals(id, UUID.fromString(BedrockTypes.STRING.read(buffer)));
            assertEquals(130, BedrockTypes.UNSIGNED_VAR_INT.readPrimitive(buffer));
            assertTrue(BedrockTypes.STRING.read(buffer).isEmpty());
            assertTrue(BedrockTypes.STRING.read(buffer).isEmpty());
            assertEquals(0, buffer.readUnsignedByte());
            assertFalse(buffer.isReadable());
        } finally {
            buffer.release();
        }
    }

    @Test
    void emptyEmotesAndIncompleteHintsDoNotInterruptThePlayerStream() throws Exception {
        final var protocol = new BedrockProtocol() {
            void translate(final PacketWrapperImpl packet) throws Exception {
                final var mapping = this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
                mapping.applyType(packet);
                mapping.handler().handle(packet);
            }
        };
        OtherPlayerPackets.register(protocol);
        final var user = mock(UserConnection.class, RETURNS_DEEP_STUBS);
        final var input = Unpooled.buffer();
        try {
            input.writeByte(7).writeZero(5); // Empty ID, duration, account fields and flags.
            final var emote = new PacketWrapperImpl(ClientboundBedrockPackets.EMOTE, input, user);
            protocol.translate(emote);
            assertTrue(emote.isCancelled());

            input.clear().writeByte(7).writeByte(2).writeZero(16); // Only the first of two IDs arrived.
            final var list = new PacketWrapperImpl(ClientboundBedrockPackets.EMOTE_LIST, input, user);
            protocol.translate(list);
            assertTrue(list.isCancelled());

            try (var via = mockStatic(Via.class, RETURNS_DEEP_STUBS)) {
                final var provider = mock(EmoteProvider.class);
                final var providers = Via.getManager().getProviders();
                doReturn(provider).when(providers).get(EmoteProvider.class);
                doReturn(mock(EntityTracker.class)).when(user).get(EntityTracker.class);
                final UUID piece = UUID.randomUUID();
                input.clear().writeByte(7).writeByte(1);
                BedrockTypes.UUID.write(input, piece);
                protocol.translate(new PacketWrapperImpl(ClientboundBedrockPackets.EMOTE_LIST, input, user));
                verify(provider).preload(user, 7L, new UUID[]{piece});
            }
        } finally {
            input.release();
        }
    }

}
