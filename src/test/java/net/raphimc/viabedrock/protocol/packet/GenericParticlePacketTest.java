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

import com.google.common.collect.ImmutableBiMap;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.api.model.NativeParticlePlaybackMessage;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GenericParticlePacketTest {

    @Test
    void plumeAndSonicExplosionUseWorldEmittersWithTheOriginalJavaFallback() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var protocol = mock(BedrockProtocol.class);
        WorldEffectPackets.register(protocol);
        final var event = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.LEVEL_EVENT_GENERIC), eq(ClientboundPackets26_4.LEVEL_PARTICLES), event.capture());
        final var user = mock(UserConnection.class);
        final var chunks = mock(ChunkTracker.class);
        when(chunks.getDimension()).thenReturn(Dimension.NETHER);
        when(user.get(ChunkTracker.class)).thenReturn(chunks);
        final var channels = mock(ChannelStorage.class);
        when(user.get(ChannelStorage.class)).thenReturn(channels);

        try (MappingOverrides mappings = new MappingOverrides()) {
            mappings.set("javaParticles", ImmutableBiMap.of("minecraft:dust_plume", 12, "minecraft:sonic_boom", 21));
            for (int id : new int[]{2039, 2040}) {
                final var input = Unpooled.buffer();
                final var output = Unpooled.buffer();
                try {
                    final var data = new CompoundTag();
                    if (id == 2040) {
                        data.putFloat("x", -2.25F);
                    }
                    data.putFloat("y", 71.5F);
                    data.putFloat("z", 3.75F);
                    BedrockTypes.VAR_INT.writePrimitive(input, id);
                    BedrockTypes.COMPOUND_TAG_VALUE.write(input, data);
                    when(channels.hasChannel(NativeParticlePlaybackMessage.CHANNEL)).thenReturn(false);
                    final var stock = new PacketWrapperImpl(ClientboundPackets26_4.LEVEL_PARTICLES, input.duplicate(), user);
                    event.getValue().handle(stock);
                    assertEquals(ClientboundPackets26_4.LEVEL_PARTICLES, stock.getPacketType());
                    assertEquals(id == 2040 ? 7 : 0, stock.get(Types.VAR_INT, 0));
                    stock.writeToBuffer(output);
                    Types.VAR_INT.readPrimitive(output);
                    final byte[] fallback = new byte[output.readableBytes()];
                    output.readBytes(fallback);

                    when(channels.hasChannel(NativeParticlePlaybackMessage.CHANNEL)).thenReturn(true);
                    final var packet = new PacketWrapperImpl(ClientboundPackets26_4.LEVEL_PARTICLES, input, user);
                    event.getValue().handle(packet);
                    assertEquals(ClientboundPackets26_4.CUSTOM_PAYLOAD, packet.getPacketType());
                    final var message = packet.get(NativeParticlePlaybackMessage.TYPE, 0);
                    assertEquals(id == 2040 ? "minecraft:dust_plume" : "minecraft:sonic_explosion", message.effect().identifier());
                    assertEquals(new Position3f(id == 2040 ? -2.25F : 0F, 71.5F, 3.75F), message.effect().position());
                    assertEquals(Dimension.NETHER.ordinal(), message.effect().dimension());
                    assertNull(message.actor());
                    assertArrayEquals(fallback, message.fallback());
                } finally {
                    input.release();
                    output.release();
                }
            }
        }
    }

}
