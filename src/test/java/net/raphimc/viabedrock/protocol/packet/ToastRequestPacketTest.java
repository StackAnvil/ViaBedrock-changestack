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

import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.NativeToastQueue;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.mockito.Mockito.*;

final class ToastRequestPacketTest {

    @Test
    void malformedRequestsLeaveTheQueueAvailableForTheNextToast() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        HudPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.TOAST_REQUEST), isNull(), handler.capture());

        final var user = mock(UserConnection.class);
        when(user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class, RETURNS_DEEP_STUBS));
        when(user.get(ResourcePackStorage.class)).thenReturn(mock(ResourcePackStorage.class));
        final var queue = mock(NativeToastQueue.class);
        when(user.get(NativeToastQueue.class)).thenReturn(queue);
        final var data = Unpooled.buffer();
        try {
            BedrockTypes.STRING.write(data, "Notice");
            BedrockTypes.STRING.write(data, "Body");
            final int length = data.readableBytes();
            data.writeByte(0);
            for (final int size : new int[]{length + 1, length - 1, 1}) {
                handler.getValue().handle(new PacketWrapperImpl(186, data.slice(0, size), user));
            }
            verifyNoInteractions(queue);
            handler.getValue().handle(new PacketWrapperImpl(186, data.slice(0, length), user));
            verify(queue).add(new NativeToastQueue.Toast("Notice", "Body"));
            data.clear().writeShort(0);
            handler.getValue().handle(new PacketWrapperImpl(186, data, user));
            verify(queue).add(new NativeToastQueue.Toast("", ""));
        } finally {
            data.release();
        }
    }

}
