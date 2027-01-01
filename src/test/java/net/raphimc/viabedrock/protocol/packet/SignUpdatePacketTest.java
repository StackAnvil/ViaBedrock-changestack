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
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import io.netty.buffer.Unpooled;
import net.pistonmaster.cubeconverter.resource.LanguageTable;
import net.raphimc.viabedrock.api.chunk.BedrockBlockEntity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.generated.bedrock.CustomBlockTags;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class SignUpdatePacketTest {

    @Test
    void closingAfterReplacementDoesNotSendSignDataToTheNewBlock() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        WorldPackets.register(protocol);
        final var capture = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerServerbound(eq(ServerboundPackets26_3.SIGN_UPDATE),
                eq(ServerboundBedrockPackets.BLOCK_ENTITY_DATA), capture.capture());
        final var user = mock(UserConnection.class);
        final var packs = mock(ResourcePackStorage.class);
        when(packs.getTexts()).thenReturn(new LanguageTable(Map.of()));
        when(user.get(ResourcePackStorage.class)).thenReturn(packs);
        final var chunks = mock(ChunkTracker.class);
        final var states = mock(BlockStateRewriter.class);
        when(user.get(ChunkTracker.class)).thenReturn(chunks);
        when(user.get(BlockStateRewriter.class)).thenReturn(states);
        final var position = new BlockPosition(-3, 70, 5);
        when(chunks.getBlockState(position)).thenReturn(12);
        when(states.tag(12)).thenReturn(CustomBlockTags.HANGING_SIGN);
        when(chunks.getBlockEntity(position)).thenReturn(new BedrockBlockEntity(position, new CompoundTag()));
        final var handler = capture.getValue();
        final var saved = edit(handler, user, position, 0);
        assertFalse(saved.isCancelled());
        final var tag = (CompoundTag) saved.get(BedrockTypes.NETWORK_TAG, 0);
        assertEquals("HangingSign", tag.getString("id"));
        assertTrue(tag.getCompoundTag("BackText").getString("Text").startsWith("Market"));
        assertTrue(edit(handler, user, position, 2).isCancelled());
        when(states.tag(12)).thenReturn(null);
        assertTrue(edit(handler, user, position, 1).isCancelled());
    }

    private static PacketWrapperImpl edit(final PacketHandler handler, final UserConnection user, final BlockPosition position, final int slot) throws Exception {
        final var bytes = Unpooled.buffer();
        try {
            Types.BLOCK_POSITION1_14.write(bytes, position);
            for (final String line : new String[]{"Market", "Fruit", "", ""}) {
                Types.STRING.write(bytes, line);
            }
            Types.VAR_INT.write(bytes, slot);
            final var packet = new PacketWrapperImpl(ServerboundPackets26_3.SIGN_UPDATE, bytes, user);
            handler.handle(packet);
            return packet;
        } finally {
            bytes.release();
        }
    }

}
