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
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.generated.bedrock.CustomBlockTags;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class BlockEventPacketTest {

    @Test
    void spawnerEventsDoNotSendJavaDelayResets() throws Exception {
        final var fixture = new Fixture();
        final var blocks = mock(BlockStateRewriter.class);
        when(fixture.user.get(BlockStateRewriter.class)).thenReturn(blocks);
        final var position = new BlockPosition(0, 111, 3);
        when(fixture.chunks.getBlockState(position)).thenReturn(17);
        when(blocks.tag(17)).thenReturn(CustomBlockTags.MOB_SPAWNER);
        for (final int value : new int[]{0, 1}) {
            final var input = Unpooled.buffer();
            try {
                BedrockTypes.BLOCK_POSITION.write(input, position);
                BedrockTypes.VAR_INT.write(input, 1);
                BedrockTypes.VAR_INT.write(input, value);
                final var packet = new PacketWrapperImpl(ClientboundPackets26_4.BLOCK_EVENT, input, fixture.user);
                fixture.handler.handle(packet);
                assertTrue(packet.isCancelled());
            } finally {
                input.release();
            }
        }
    }

    @Test
    void incompleteAndExtendedBlockEventsNeverReachTheWorld() throws Exception {
        final var fixture = new Fixture();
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
                final var packet = new PacketWrapperImpl(ClientboundPackets26_4.BLOCK_EVENT, input.slice(0, size), fixture.user);
                fixture.handler.handle(packet);
                assertTrue(packet.isCancelled());
            }
            verifyNoInteractions(fixture.chunks);
        } finally {
            input.release();
        }
    }

    private static final class Fixture {
        private final PacketHandler handler;
        private final UserConnection user = mock(UserConnection.class);
        private final ChunkTracker chunks = mock(ChunkTracker.class);

        Fixture() throws Exception {
            Class.forName(StructuredDataKey.class.getName());
            final var protocol = mock(BedrockProtocol.class);
            WorldEffectPackets.register(protocol);
            final var capture = ArgumentCaptor.forClass(PacketHandler.class);
            verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.BLOCK_EVENT), eq(ClientboundPackets26_4.BLOCK_EVENT), capture.capture());
            this.handler = capture.getValue();
            when(this.user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class, RETURNS_DEEP_STUBS));
            when(this.user.get(ChunkTracker.class)).thenReturn(this.chunks);
        }
    }

}
