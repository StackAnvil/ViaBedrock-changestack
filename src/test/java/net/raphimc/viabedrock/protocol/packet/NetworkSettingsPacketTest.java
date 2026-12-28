/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.ViaManager;
import com.viaversion.viaversion.api.platform.providers.ViaProviders;
import com.viaversion.viaversion.api.protocol.ProtocolManager;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.connection.UserConnectionImpl;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PacketCompressionAlgorithm;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.SctpRecoveryProfile;
import net.raphimc.viabedrock.protocol.provider.NettyPipelineProvider;
import net.raphimc.viabedrock.protocol.storage.NetworkSettingsStorage;
import org.junit.jupiter.api.Test;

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

    private static final class TestProtocol extends BedrockProtocol {

        private TestProtocol() {
            LoginPackets.register(this);
        }

        private void receive(final PacketWrapperImpl packet) throws Exception {
            this.clientboundMappings.mappedPacket(State.PLAY, packet.getId()).handler().handle(packet);
        }
    }

}
