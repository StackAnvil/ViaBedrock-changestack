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
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class ShowProfilePacketTest {

    @Test
    void forwardsUnsignedXboxIdsOnlyWhileTheProfileChannelIsRegistered() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var protocol = mock(BedrockProtocol.class);
        OtherPlayerPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.SHOW_PROFILE), eq(ClientboundPackets26_4.CUSTOM_PAYLOAD), handler.capture());
        final var user = mock(UserConnection.class);
        final var channels = new ChannelStorage();
        when(user.get(ChannelStorage.class)).thenReturn(channels);

        assertTrue(profile(handler.getValue(), user, "42").isCancelled());
        channels.addChannels(List.of("viabedrock:show_profile"));
        for (final String invalid : List.of("", "0", "-1", "+1", "1/2", " 42", "18446744073709551616")) {
            assertTrue(profile(handler.getValue(), user, invalid).isCancelled());
        }
        final var packet = profile(handler.getValue(), user, "18446744073709551615");
        assertFalse(packet.isCancelled());
        assertEquals("viabedrock:show_profile", packet.get(Types.STRING, 0));
        assertEquals(-1L, packet.get(Types.LONG, 0));
        channels.removeChannels(List.of("viabedrock:show_profile"));
        assertTrue(profile(handler.getValue(), user, "42").isCancelled());
    }

    private static PacketWrapperImpl profile(final PacketHandler handler, final UserConnection user, final String id) throws Exception {
        final var input = Unpooled.buffer();
        try {
            BedrockTypes.STRING.write(input, id);
            final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.SHOW_PROFILE, input, user);
            handler.handle(packet);
            assertFalse(input.isReadable());
            return packet;
        } finally {
            input.release();
        }
    }

}
