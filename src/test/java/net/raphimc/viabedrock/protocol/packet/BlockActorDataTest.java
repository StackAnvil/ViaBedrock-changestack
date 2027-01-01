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

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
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

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

final class BlockActorDataTest {

    @Test
    void incompleteOrTrailingDataCannotReplaceTheStoredBlockActor() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        WorldPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.BLOCK_ENTITY_DATA),
                eq(ClientboundPackets26_4.BLOCK_ENTITY_DATA), handler.capture());

        final var user = mock(UserConnection.class);
        final var tracker = mock(ChunkTracker.class);
        when(user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class, RETURNS_DEEP_STUBS));
        when(user.get(ChunkTracker.class)).thenReturn(tracker);
        final var tag = new CompoundTag();
        tag.putString("id", "MobSpawner");
        tag.putInt("EntityId", 2849);
        final var input = Unpooled.buffer();
        try {
            BedrockTypes.BLOCK_POSITION.write(input, new BlockPosition(0, 111, 2));
            BedrockTypes.NETWORK_TAG.write(input, tag);
            final int size = input.writerIndex();
            input.writeByte(0);
            for (int length : new int[]{size + 1, size - 1, 2}) {
                final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.BLOCK_ENTITY_DATA, input.slice(0, length), user);
                handler.getValue().handle(packet);
                assertTrue(packet.isCancelled());
            }
            verifyNoInteractions(tracker);
        } finally {
            input.release();
        }
    }

}
