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
import com.viaversion.viaversion.api.platform.providers.ViaProviders;
import com.viaversion.viaversion.api.protocol.ProtocolManager;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viaversion.connection.UserConnectionImpl;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.JwtException;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import net.raphimc.viabedrock.protocol.storage.AuthData;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.HandshakeStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PacketCompressionAlgorithm;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.SctpRecoveryProfile;
import net.raphimc.viabedrock.protocol.provider.NettyPipelineProvider;
import net.raphimc.viabedrock.protocol.storage.NetworkSettingsStorage;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class NetworkSettingsPacketTest {

    @Test
    void recoveryProfileFollowsTheThrottleFieldsEvenWhenThrottlingIsDisabled() {
        final byte[] settings = {(byte) 255, (byte) 255, 1, 0, 1, (byte) 200, 0, 0, 0, 63, 2};
        assertEquals(new NetworkSettingsStorage(65535, PacketCompressionAlgorithm.Snappy, true, 200, 0.5F, SctpRecoveryProfile.Balanced),
                NetworkSettingsStorage.decode(settings));

        settings[4] = 0;
        settings[10] = 1;
        assertEquals(new NetworkSettingsStorage(65535, PacketCompressionAlgorithm.Snappy, false, 0, 0F, SctpRecoveryProfile.Fast),
                NetworkSettingsStorage.decode(settings));
        settings[10] = 0;
        assertEquals(SctpRecoveryProfile.Default, NetworkSettingsStorage.decode(settings).recoveryProfile());
    }

    @Test
    void missingRecoveryProfileDoesNotChangeTheCompressionPipeline() {
        final var input = Unpooled.wrappedBuffer(new byte[]{1, 0, 0, 0, 1, 12, 0, 0, 0, 63});
        final var pipeline = mock(NettyPipelineProvider.class);
        final var manager = mock(ViaManager.class);
        final var providers = new ViaProviders();
        providers.register(NettyPipelineProvider.class, pipeline);
        when(manager.getProviders()).thenReturn(providers);
        when(manager.getProtocolManager()).thenReturn(mock(ProtocolManager.class));
        try (var via = mockStatic(Via.class)) {
            via.when(Via::getManager).thenReturn(manager);
            final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.NETWORK_SETTINGS, input, new UserConnectionImpl(null, true));
            final var protocol = new TestProtocol();
            assertThrows(IllegalArgumentException.class, () -> protocol.receive(packet));
            verifyNoInteractions(pipeline);
        } finally {
            input.release();
        }
    }

    @Test
    void settingsProduceOneFramedLoginAndOnlyValidHandshakesGetAnEmptyReply() throws Exception {
        final var pipeline = mock(NettyPipelineProvider.class);
        final var manager = mock(ViaManager.class);
        final var providers = new ViaProviders();
        providers.register(NettyPipelineProvider.class, pipeline);
        when(manager.getProviders()).thenReturn(providers);
        when(manager.getProtocolManager()).thenReturn(mock(ProtocolManager.class));
        final var input = Unpooled.buffer();
        final var wire = Unpooled.buffer();
        try (var via = mockStatic(Via.class);
             var packets = mockStatic(PacketWrapper.class)) {
            via.when(Via::getManager).thenReturn(manager);
            final var protocol = new TestProtocol();
            final var user = new UserConnectionImpl(null, true);
            final var auth = AuthData.createSelfSigned("Player");
            auth.setSkinJwt("client.properties.test");
            user.put(auth);
            user.put(mock(GameSessionStorage.class));
            user.put(new HandshakeStorage(ProtocolConstants.BEDROCK_PROTOCOL_VERSION, "localhost", 19132));
            for (final var type : new ServerboundBedrockPackets[]{ServerboundBedrockPackets.LOGIN, ServerboundBedrockPackets.CLIENT_TO_SERVER_HANDSHAKE}) {
                packets.when(() -> PacketWrapper.create(type, user)).thenAnswer(call -> {
                    final var reply = spy(new PacketWrapperImpl(type, null, user));
                    doAnswer(send -> {
                        reply.writeToBuffer(wire);
                        return null;
                    }).when(reply).sendToServer(BedrockProtocol.class);
                    return reply;
                });
            }

            input.writeShortLE(256).writeZero(9);
            protocol.receive(new PacketWrapperImpl(ClientboundBedrockPackets.NETWORK_SETTINGS, input, user));
            assertEquals(1, Types.VAR_INT.readPrimitive(wire));
            assertEquals(2259, wire.readInt());
            assertEquals(BedrockTypes.UNSIGNED_VAR_INT.readPrimitive(wire), wire.readableBytes());
            final var info = JsonParser.parseString(BedrockTypes.ASCII_STRING.read(wire)).getAsJsonObject();
            assertEquals(2, info.get("AuthenticationType").getAsInt());
            assertEquals(auth.getMultiplayerToken(), info.get("Token").getAsString());
            assertEquals(auth.getSkinJwt(), BedrockTypes.ASCII_STRING.read(wire));
            assertFalse(wire.isReadable());

            final var server = Jwts.SIG.ES384.keyPair().build();
            final String publicKey = Base64.getEncoder().encodeToString(server.getPublic().getEncoded());
            BedrockTypes.STRING.write(input, "incomplete");
            assertThrows(JwtException.class, () -> protocol.receive(new PacketWrapperImpl(ClientboundBedrockPackets.SERVER_TO_CLIENT_HANDSHAKE, input, user)));
            verify(pipeline, never()).enableEncryption(any(), any());
            assertFalse(wire.isReadable());

            BedrockTypes.STRING.write(input, Jwts.builder().header().add("x5u", publicKey).and()
                    .claim("salt", Base64.getEncoder().encodeToString(new byte[16])).signWith(server.getPrivate(), Jwts.SIG.ES384).compact());
            protocol.receive(new PacketWrapperImpl(ClientboundBedrockPackets.SERVER_TO_CLIENT_HANDSHAKE, input, user));
            verify(pipeline).enableEncryption(eq(user), notNull());
            assertEquals(4, Types.VAR_INT.readPrimitive(wire));
            assertFalse(wire.isReadable());
            assertFalse(input.isReadable());
        } finally {
            input.release();
            wire.release();
        }
    }

    private static final class TestProtocol extends BedrockProtocol {

        private TestProtocol() {
            LoginPackets.register(this);
        }

        private void receive(final PacketWrapperImpl packet) throws Exception {
            this.clientboundMappings.mappedPacket(State.PLAY, packet.getId()).handler().handle(packet);
        }
    }

}
