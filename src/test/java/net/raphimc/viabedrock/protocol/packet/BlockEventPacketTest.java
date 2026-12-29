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

import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class BlockEventPacketTest {

    @Test
    void incompleteAndExtendedBlockEventsNeverReachTheWorld() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var protocol = mock(BedrockProtocol.class);
        WorldEffectPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.BLOCK_EVENT), eq(ClientboundPackets26_4.BLOCK_EVENT), handler.capture());
        final var user = mock(UserConnection.class);
        when(user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class, RETURNS_DEEP_STUBS));
        final var chunks = mock(ChunkTracker.class);
        when(user.get(ChunkTracker.class)).thenReturn(chunks);

        final var input = Unpooled.buffer();
        try {
            BedrockTypes.BLOCK_POSITION.write(input, new BlockPosition(-95, 111, 4));
            BedrockTypes.VAR_INT.write(input, 1);
            BedrockTypes.VAR_INT.write(input, 1);
            final int length = input.readableBytes();
            input.writeByte(0);
            for (int size = 0; size <= length + 1; size++) {
                if (size == length) {
                    continue;
                }
                final var packet = new PacketWrapperImpl(ClientboundPackets26_4.BLOCK_EVENT, input.slice(0, size), user);
                handler.getValue().handle(packet);
                assertTrue(packet.isCancelled());
            }
            verifyNoInteractions(chunks);
        } finally {
            input.release();
        }
    }

}
