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
import com.viaversion.viaversion.api.ViaManager;
import com.viaversion.viaversion.api.protocol.ProtocolManager;
import com.viaversion.viaversion.debug.DebugHandlerImpl;
import com.viaversion.viaversion.api.platform.providers.ViaProviders;
import com.viaversion.viaversion.api.protocol.packet.Direction;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.connection.UserConnectionImpl;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.base.ServerboundLoginPackets;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.platform.ViaBedrockConfig;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import net.raphimc.viabedrock.protocol.provider.SkinProvider;
import net.raphimc.viabedrock.protocol.storage.AuthData;
import net.raphimc.viabedrock.protocol.storage.HandshakeStorage;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class LoginIdentityTest {

    @Test
    void registeredLoginPreservesOfflineIdentityAcrossLateAndEarlySignaling() throws Exception {
        final String username = UUID.randomUUID().toString().substring(0, 16);
        final AuthData early = AuthData.createSelfSigned(username);
        final AuthData legacy = new AuthData(early.getMultiplayerToken(), early.getSessionKeyPair());
        final ViaBedrockConfig config = mock(ViaBedrockConfig.class);
        final ViaManager manager = mock(ViaManager.class);
        when(manager.getProtocolManager()).thenReturn(mock(ProtocolManager.class));
        when(manager.debugHandler()).thenReturn(new DebugHandlerImpl());
        final ViaProviders providers = new ViaProviders();
        final SkinProvider skins = mock(SkinProvider.class);
        when(skins.getClientPlayerSkin(any())).thenReturn(Map.of());
        providers.register(SkinProvider.class, skins);
        when(manager.getProviders()).thenReturn(providers);
        try (var platform = mockStatic(ViaBedrock.class);
             var via = mockStatic(Via.class)) {
            platform.when(ViaBedrock::getConfig).thenReturn(config);
            via.when(Via::getManager).thenReturn(manager);
            final BedrockProtocol protocol = new BedrockProtocol();
            LoginPackets.register(protocol);
            final UUID expected = UUID.nameUUIDFromBytes(("pocket-auth-1-xuid:" + early.getXuid()).getBytes(StandardCharsets.UTF_8));
            Long clientRandomId = null;
            for (final AuthData supplied : new AuthData[]{legacy, early, null}) {
                final var user = new UserConnectionImpl(null, true);
                user.put(new HandshakeStorage(ProtocolConstants.BEDROCK_PROTOCOL_VERSION, "127.0.0.1", 19132));
                if (supplied != null) {
                    user.put(supplied);
                }
                final var input = Unpooled.buffer();
                try {
                    Types.STRING.write(input, username);
                    Types.UUID.write(input, UUID.randomUUID());
                    final var hello = new PacketWrapperImpl(ServerboundLoginPackets.HELLO, input, user);
                    protocol.transform(Direction.SERVERBOUND, State.LOGIN, hello);
                    assertSame(ServerboundBedrockPackets.REQUEST_NETWORK_SETTINGS, hello.getPacketType());
                    final var request = Unpooled.buffer();
                    try {
                        hello.writeToBuffer(request);
                        assertEquals(193, Types.VAR_INT.readPrimitive(request));
                        assertEquals(ProtocolConstants.BEDROCK_PROTOCOL_VERSION, request.readInt());
                        assertFalse(request.isReadable());
                    } finally {
                        request.release();
                    }
                    final AuthData actual = user.get(AuthData.class);
                    if (supplied != null) {
                        assertSame(supplied, actual);
                    }
                    assertEquals(username, user.getProtocolInfo().getUsername());
                    assertEquals(expected, user.getProtocolInfo().getUuid());
                    assertEquals(expected, actual.getSelfSignedId());
                    if (clientRandomId == null) {
                        clientRandomId = actual.getClientRandomId();
                    }
                    assertEquals(clientRandomId, actual.getClientRandomId());
                    assertEquals(0, input.readableBytes());
                } finally {
                    input.release();
                }
            }
        }
    }

}
