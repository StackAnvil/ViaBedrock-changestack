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

import com.google.common.collect.HashBiMap;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import java.util.Map;
import net.raphimc.viabedrock.api.model.MolangVariables;
import net.raphimc.viabedrock.api.model.NativeParticlePlaybackMessage;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import net.raphimc.viabedrock.protocol.data.generated.bedrock.CustomBlockTags;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class NoteBlockEventTest {

    @Test
    void sameBlockChangesParticleColorWithTheEventKeyWithoutTriggeringJavaPlayback() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var protocol = mock(BedrockProtocol.class);
        WorldEffectPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.BLOCK_EVENT), eq(ClientboundPackets26_4.BLOCK_EVENT), handler.capture());

        final var user = mock(UserConnection.class);
        final var chunks = mock(ChunkTracker.class);
        final var states = mock(BlockStateRewriter.class);
        when(user.get(ChunkTracker.class)).thenReturn(chunks);
        when(user.get(BlockStateRewriter.class)).thenReturn(states);
        final var channels = mock(ChannelStorage.class);
        when(user.get(ChannelStorage.class)).thenReturn(channels);
        when(chunks.getDimension()).thenReturn(Dimension.OVERWORLD);
        final var position = new BlockPosition(1, 111, 4);
        when(chunks.getBlockState(position)).thenReturn(7);
        when(states.tag(7)).thenReturn(CustomBlockTags.NOTE_BLOCK);

        final var particles = BedrockProtocol.MAPPINGS.getClass().getDeclaredField("javaParticles");
        particles.setAccessible(true);
        final var previous = particles.get(BedrockProtocol.MAPPINGS);
        try {
            particles.set(BedrockProtocol.MAPPINGS, HashBiMap.create(Map.of("minecraft:note", 9)));
            for (final int key : new int[]{0, 12, 24}) {
                final var input = Unpooled.buffer();
                try {
                    BedrockTypes.BLOCK_POSITION.write(input, position);
                    BedrockTypes.VAR_INT.write(input, 6);
                    BedrockTypes.VAR_INT.write(input, key);
                    final var packet = new PacketWrapperImpl(ClientboundPackets26_4.BLOCK_EVENT, input, user);
                    handler.getValue().handle(packet);
                    assertEquals(ClientboundPackets26_4.LEVEL_PARTICLES, packet.getPacketType());
                    assertEquals(9, packet.get(VersionedTypes.V26_4.particle, 0).id());
                    assertEquals(1.5D, packet.get(Types.DOUBLE, 0));
                    assertEquals(112.2D, packet.get(Types.DOUBLE, 1), 0.00001D);
                    assertEquals(4.5D, packet.get(Types.DOUBLE, 2));
                    assertEquals(0, packet.get(Types.VAR_INT, 0));
                    assertEquals(key / 24F, packet.get(Types.FLOAT, 0) * packet.get(Types.FLOAT, 3));
                } finally {
                    input.release();
                }
            }

            when(channels.hasChannel(NativeParticlePlaybackMessage.CHANNEL)).thenReturn(true);
            final var input = Unpooled.buffer();
            try {
                BedrockTypes.BLOCK_POSITION.write(input, position);
                BedrockTypes.VAR_INT.write(input, 6);
                BedrockTypes.VAR_INT.write(input, 12);
                final var packet = new PacketWrapperImpl(ClientboundPackets26_4.BLOCK_EVENT, input, user);
                handler.getValue().handle(packet);
                final var message = packet.get(NativeParticlePlaybackMessage.TYPE, 0);
                assertEquals("minecraft:note_particle", message.effect().identifier());
                assertTrue(message.fallback().length > 0);
                final var tint = message.variables().entries().getFirst();
                assertEquals("variable.note_color", tint.name());
                final var rgb = assertInstanceOf(MolangVariables.Members.class, tint.value()).entries();
                assertEquals(0.35F, assertInstanceOf(MolangVariables.Scalar.class, rgb.get(0).value()).value(), 0.001F);
                assertEquals(-0.213F, assertInstanceOf(MolangVariables.Scalar.class, rgb.get(1).value()).value(), 0.001F);
                assertEquals(0.913F, assertInstanceOf(MolangVariables.Scalar.class, rgb.get(2).value()).value(), 0.001F);
            } finally {
                input.release();
            }
        } finally {
            particles.set(BedrockProtocol.MAPPINGS, previous);
        }
    }

}
