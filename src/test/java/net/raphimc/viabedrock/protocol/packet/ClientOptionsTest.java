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
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.connection.UserConnectionImpl;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.ChunkRadiusNegotiation;
import net.raphimc.viabedrock.protocol.storage.ClientSettingsStorage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

final class ClientOptionsTest {

    @Test
    void filteringChangesLeaveGraphicsAloneAndRepeatedSettingsSendNoExtraUpdates() throws Exception {
        try (var via = mockStatic(Via.class);
             var packets = mockStatic(PacketWrapper.class)) {
            via.when(Via::getManager).thenReturn(mock(ViaManager.class, RETURNS_DEEP_STUBS));
            final var user = new UserConnectionImpl(null, true);
            user.put(new ChunkRadiusNegotiation(user));
            user.put(new ClientSettingsStorage("en_us", 12, 0, true, (short) 127, 1, false, true, 0));
            final var enabled = spy(new PacketWrapperImpl(ServerboundBedrockPackets.UPDATE_CLIENT_OPTIONS, null, user));
            final var disabled = spy(new PacketWrapperImpl(ServerboundBedrockPackets.UPDATE_CLIENT_OPTIONS, null, user));
            doNothing().when(enabled).sendToServer(BedrockProtocol.class);
            doNothing().when(disabled).sendToServer(BedrockProtocol.class);
            packets.when(() -> PacketWrapper.create(ServerboundBedrockPackets.UPDATE_CLIENT_OPTIONS, user)).thenReturn(enabled, disabled);

            user.getProtocolInfo().setServerState(State.CONFIGURATION);
            settings(user, true, 12);
            settings(user, false, 12);
            packets.verifyNoInteractions();
            user.getProtocolInfo().setServerState(State.PLAY);
            settings(user, true, 12);
            settings(user, true, 8);
            settings(user, false, 8);

            verify(enabled).sendToServer(BedrockProtocol.class);
            verify(disabled).sendToServer(BedrockProtocol.class);
            assertEquals("c302000101", wire(enabled));
            assertEquals("c302000100", wire(disabled));
        }
    }

    private static String wire(final PacketWrapper packet) throws Exception {
        final var data = Unpooled.buffer();
        try {
            packet.writeToBuffer(data);
            return ByteBufUtil.hexDump(data);
        } finally {
            data.release();
        }
    }

    private static void settings(final UserConnectionImpl user, final boolean filtering, final int radius) throws Exception {
        final var data = Unpooled.buffer();
        try {
            Types.STRING.write(data, "en_us");
            data.writeByte(radius).writeByte(0).writeBoolean(true).writeByte(127).writeByte(1);
            data.writeBoolean(filtering).writeBoolean(true).writeByte(0);
            MultiStatePackets.CLIENT_SETTINGS_HANDLER.handle(new PacketWrapperImpl(ServerboundPackets26_3.CLIENT_INFORMATION, data, user));
            assertEquals(filtering, user.get(ClientSettingsStorage.class).textFiltering());
        } finally {
            data.release();
        }
    }

}
