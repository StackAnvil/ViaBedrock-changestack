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

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import com.viaversion.viaversion.api.ViaManager;
import com.viaversion.viaversion.api.platform.providers.ViaProviders;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PartyDestinationCookieIntent;
import net.raphimc.viabedrock.protocol.provider.PartyDestinationProvider;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class PartyDestinationCookieTest {

    @ParameterizedTest
    @CsvSource({"notify,0,0,true", "optin,5,12,true", "optout,2048,64,true", "optin,2049,10,false", "optout,1,65,false", "invalid,1,1,false", "'',6,19,false"})
    void returnsPartyDecisionsAndReportsMalformedPackets(final String intent, final int size,
                                                                        final int nameSize, final boolean reply) throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        MatchmakingPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.SEND_PARTY_DESTINATION_COOKIE), isNull(), handler.capture());

        final var user = mock(UserConnection.class);
        final var input = Unpooled.buffer();
        try (var disconnect = mockStatic(BedrockProtocol.class);
             var via = mockStatic(Via.class)) {
            final ViaManager manager = mock(ViaManager.class);
            via.when(Via::getManager).thenReturn(manager);
            final ViaProviders providers = new ViaProviders();
            when(manager.getProviders()).thenReturn(providers);
            final String cookie = "ø".repeat(size / 2) + "x".repeat(size % 2);
            providers.use(PartyDestinationProvider.class, (connection, value, parsed, name, decision) -> {
                assertSame(user, connection);
                assertEquals(cookie, value);
                assertEquals("z".repeat(nameSize), name);
                assertEquals(intent, parsed.name().toLowerCase(Locale.ROOT));
                decision.accept(parsed == PartyDestinationCookieIntent.OptIn);
            });
            BedrockTypes.STRING.write(input, cookie);
            BedrockTypes.STRING.write(input, intent);
            BedrockTypes.STRING.write(input, "z".repeat(nameSize));
            final var packet = spy(new PacketWrapperImpl(ClientboundBedrockPackets.SEND_PARTY_DESTINATION_COOKIE, input, user));
            final var response = spy(new PacketWrapperImpl(ServerboundBedrockPackets.PARTY_DESTINATION_COOKIE_RESPONSE, null, user));
            doReturn(response).when(packet).create(ServerboundBedrockPackets.PARTY_DESTINATION_COOKIE_RESPONSE);
            doNothing().when(response).sendToServer(BedrockProtocol.class);
            final var warning = spy(new PacketWrapperImpl(ServerboundBedrockPackets.PACKET_VIOLATION_WARNING, null, user));
            doReturn(warning).when(packet).create(ServerboundBedrockPackets.PACKET_VIOLATION_WARNING);
            doNothing().when(warning).sendToServer(BedrockProtocol.class);
            handler.getValue().handle(packet);
            assertTrue(packet.isCancelled());
            verify(warning, times(reply ? 0 : 1)).sendToServer(BedrockProtocol.class);
            verify(response, times(reply ? 1 : 0)).sendToServer(BedrockProtocol.class);
            if (reply) {
                disconnect.verifyNoInteractions();
                assertFalse(input.isReadable());
                input.clear();
                response.writeToBuffer(input);
                assertEquals(350, Types.VAR_INT.readPrimitive(input));
                assertEquals(cookie, BedrockTypes.STRING.read(input));
                assertEquals(intent.equals("optin"), input.readBoolean());
                assertFalse(input.isReadable());
            } else {
                disconnect.verify(() -> BedrockProtocol.kickForIllegalState(eq(user), anyString()));
                assertEquals(0, warning.get(BedrockTypes.VAR_INT, 0));
                assertEquals(2, warning.get(BedrockTypes.VAR_INT, 1));
                assertEquals(349, warning.get(BedrockTypes.VAR_INT, 2));
            }
        } finally {
            input.release();
        }
    }

}
