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
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import io.netty.buffer.ByteBuf;
import java.util.Map;
import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.BedrockMappingData;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.LevelEvent;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.SoundSource;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.storage.BlockInteractionSoundTracker;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DoorSoundPacketsTest {

    @Test
    void registeredDoorPacketFormsSuppressBothLocalEchoesAndKeepOtherPlayersAudible() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        WorldEffectPackets.register(protocol);
        final var legacy = ArgumentCaptor.forClass(PacketHandler.class);
        final var named = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.LEVEL_EVENT),
                eq(ClientboundPackets26_4.LEVEL_EVENT), legacy.capture());
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.LEVEL_SOUND_EVENT),
                eq(ClientboundPackets26_4.SOUND), named.capture());
        final var mappings = BedrockProtocol.MAPPINGS.getClass().getDeclaredField("bedrockToJavaLevelEvents");
        mappings.setAccessible(true);
        final var previous = mappings.get(BedrockProtocol.MAPPINGS);
        try {
            mappings.set(BedrockProtocol.MAPPINGS, Map.of(LevelEvent.SoundOpenDoor,
                    new BedrockMappingData.JavaSound(42, "minecraft:block.wooden_door.open", SoundSource.BLOCKS)));
            for (final boolean legacyFirst : new boolean[]{false, true}) {
                final var user = mock(UserConnection.class);
                final var sounds = new BlockInteractionSoundTracker();
                when(user.get(BlockInteractionSoundTracker.class)).thenReturn(sounds);
                when(user.get(EntityTracker.class)).thenReturn(mock(EntityTracker.class));
                sounds.recordInteraction(new BlockPosition(10, 64, 20),
                        new BlockState("oak_door", Map.of("open", "false")));
                final var legacyBuffer = Unpooled.buffer();
                final var namedBuffer = Unpooled.buffer();
                final var otherBuffer = Unpooled.buffer();
                try {
                    final var legacyPacket = legacyPacket(legacyBuffer, user);
                    final var namedPacket = namedPacket(namedBuffer, user);
                    if (legacyFirst) {
                        legacy.getValue().handle(legacyPacket);
                        named.getValue().handle(namedPacket);
                    } else {
                        named.getValue().handle(namedPacket);
                        legacy.getValue().handle(legacyPacket);
                    }
                    assertTrue(legacyPacket.isCancelled());
                    assertTrue(namedPacket.isCancelled());
                    final var otherPlayerSound = legacyPacket(otherBuffer, user);
                    legacy.getValue().handle(otherPlayerSound);
                    assertFalse(otherPlayerSound.isCancelled());
                    assertEquals(ClientboundPackets26_4.SOUND, otherPlayerSound.getPacketType());
                    assertEquals(42, otherPlayerSound.get(Types.SOUND_EVENT, 0).id());
                } finally {
                    legacyBuffer.release();
                    namedBuffer.release();
                    otherBuffer.release();
                }
            }
        } finally {
            mappings.set(BedrockProtocol.MAPPINGS, previous);
        }
    }

    private static PacketWrapperImpl legacyPacket(final ByteBuf buffer, final UserConnection user) throws Exception {
        BedrockTypes.VAR_INT.writePrimitive(buffer, LevelEvent.SoundOpenDoor.getValue());
        BedrockTypes.POSITION_3F.write(buffer, new Position3f(10.5F, 64.5F, 20.5F));
        BedrockTypes.VAR_INT.writePrimitive(buffer, 1000);
        return new PacketWrapperImpl(ClientboundBedrockPackets.LEVEL_EVENT, buffer, user);
    }

    private static PacketWrapperImpl namedPacket(final ByteBuf buffer, final UserConnection user) throws Exception {
        BedrockTypes.STRING.write(buffer, "door.open");
        BedrockTypes.POSITION_3F.write(buffer, new Position3f(10.5F, 64.5F, 20.5F));
        BedrockTypes.VAR_INT.writePrimitive(buffer, 0);
        BedrockTypes.STRING.write(buffer, "");
        buffer.writeBoolean(false).writeBoolean(false).writeLongLE(0);
        BedrockTypes.OPTIONAL_POSITION_3F.write(buffer, null);
        return new PacketWrapperImpl(ClientboundBedrockPackets.LEVEL_SOUND_EVENT, buffer, user);
    }

}
