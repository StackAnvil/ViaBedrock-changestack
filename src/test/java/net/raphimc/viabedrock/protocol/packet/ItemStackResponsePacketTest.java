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
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemStackNetResult;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackResponseInfo;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

final class ItemStackResponsePacketTest {

    @Test
    void malformedBatchesLeavePendingRequestsForTheNextCompleteResponse() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        InventoryPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.ITEM_STACK_RESPONSE), isNull(), handler.capture());
        final var user = mock(UserConnection.class);
        final var tracker = mock(InventoryRequestTracker.class);
        when(user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class, RETURNS_DEEP_STUBS));
        when(user.get(InventoryRequestTracker.class)).thenReturn(tracker);
        for (byte[] bytes : new byte[][]{
                {1, 1, 5}, {1, 1, 5, 0, 0}, {2, 1, 5, 0, 0, 7, 1},
                {2, 1, 5, 0, -1, 7, 0}, {1, 0, 5, 0}, {1, 1, 5, 1, 0}
        }) {
            receive(handler.getValue(), user, bytes);
            verifyNoInteractions(tracker);
        }
        receive(handler.getValue(), user, new byte[]{1, 1, 5, 0});
        verify(tracker).handleResponse(new ItemStackResponseInfo(ItemStackNetResult.Error, -3, null));
    }

    private static void receive(final PacketHandler handler, final UserConnection user, final byte[] bytes) throws Exception {
        final var input = Unpooled.wrappedBuffer(bytes);
        try {
            final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.ITEM_STACK_RESPONSE, input, user);
            handler.handle(packet);
            assertTrue(packet.isCancelled());
        } finally {
            input.release();
        }
    }

}
