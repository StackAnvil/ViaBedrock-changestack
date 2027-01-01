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

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.Particle;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.BedrockMappingData;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.LevelEvent;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ParticleType;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ItemFragmentPacketTest {

    @Test
    void packedPotionFragmentsAndLegacyItemParticlesKeepTheirOwnItemData() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var protocol = mock(BedrockProtocol.class);
        WorldEffectPackets.register(protocol);
        final var event = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.LEVEL_EVENT), eq(ClientboundPackets26_4.LEVEL_EVENT), event.capture());

        final var user = mock(UserConnection.class);
        final var items = mock(ItemRewriter.class);
        when(user.get(ItemRewriter.class)).thenReturn(items);
        final var converted = new StructuredItem(91, 1, new StructuredDataContainer());
        when(items.javaItem(any(BedrockItem.class))).thenReturn(converted);

        try (MappingOverrides mappings = new MappingOverrides()) {
            mappings.set("bedrockToJavaLevelEventParticles", Map.of(ParticleType.IconCrack,
                    new BedrockMappingData.JavaParticle(new Particle(42), 0, 0, 0, 0, 0)));
            // A protocol 2259 splash potion sends five generic spawns with the same packed value.
            final Particle splash = receive(user, event.getValue(), LevelEvent.ParticleGenericSpawn.getValue(), 0x023B000E);
            assertEquals(42, splash.id());
            final Item fragment = assertInstanceOf(Item.class, splash.getArguments().getFirst().getValue());
            assertEquals(91, fragment.identifier());
            receive(user, event.getValue(), LevelEvent.ParticleLegacyEvent.getValue() | 14, 0x012F001A);
        }

        final var input = ArgumentCaptor.forClass(BedrockItem.class);
        verify(items, times(2)).javaItem(input.capture());
        assertEquals(571, input.getAllValues().getFirst().identifier());
        assertEquals(0, input.getAllValues().getFirst().data());
        assertEquals(303, input.getAllValues().getLast().identifier());
        assertEquals(26, input.getAllValues().getLast().data());
    }

    @Test
    void sneezeUsesTheNamedEmitterAndLegacyIdsIgnoreUpperFlags() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var protocol = mock(BedrockProtocol.class);
        WorldEffectPackets.register(protocol);
        final var event = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.LEVEL_EVENT), eq(ClientboundPackets26_4.LEVEL_EVENT), event.capture());
        final var user = mock(UserConnection.class);
        final var chunks = mock(ChunkTracker.class);
        when(chunks.getDimension()).thenReturn(Dimension.OVERWORLD);
        when(user.get(ChunkTracker.class)).thenReturn(chunks);
        when(user.get(ChannelStorage.class)).thenReturn(mock(ChannelStorage.class));
        try (MappingOverrides mappings = new MappingOverrides()) {
            mappings.set("bedrockToJavaParticles", Map.of("minecraft:sneeze",
                    new BedrockMappingData.JavaParticle(new Particle(42), 0, 0, 0, 0, 1)));
            mappings.set("bedrockToJavaLevelEventParticles", Map.of(ParticleType.Sneeze,
                    new BedrockMappingData.JavaParticle(new Particle(7), 0, 0, 0, 0, 1)));
            assertEquals(42, receive(user, event.getValue(), 2009, 62).id());
            assertEquals(42, receive(user, event.getValue(), 0x7000 | 62, 0).id());
        }
    }

    private static Particle receive(final UserConnection user, final PacketHandler handler, final int event, final int value) throws Exception {
        final var input = Unpooled.buffer();
        try {
            BedrockTypes.VAR_INT.writePrimitive(input, event);
            BedrockTypes.POSITION_3F.write(input, new Position3f(2F, 65F, 3F));
            BedrockTypes.VAR_INT.writePrimitive(input, value);
            final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.LEVEL_EVENT, input, user);
            handler.handle(packet);
            assertFalse(packet.isCancelled());
            assertEquals(ClientboundPackets26_4.LEVEL_PARTICLES, packet.getPacketType());
            return packet.get(VersionedTypes.V26_4.particle, 0);
        } finally {
            input.release();
        }
    }

}
