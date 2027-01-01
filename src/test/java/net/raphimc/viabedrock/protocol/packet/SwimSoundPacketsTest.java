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
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.pistonmaster.cubeconverter.resource.SoundEvents;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.BedrockMappingData;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.SoundSource;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.storage.BlockInteractionSoundTracker;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.lang.reflect.Field;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SwimSoundPacketsTest {

    @Test
    void swimPlaysAtTheVolumeCarriedInItsData() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        WorldEffectPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.LEVEL_SOUND_EVENT), eq(ClientboundPackets26_4.SOUND), handler.capture());
        final var user = mock(UserConnection.class);
        when(user.get(BlockInteractionSoundTracker.class)).thenReturn(new BlockInteractionSoundTracker());
        when(user.get(EntityTracker.class)).thenReturn(mock(EntityTracker.class));
        final Field levelSoundEvents = field("bedrockLevelSoundEvents");
        final Field javaSounds = field("bedrockToJavaSounds");
        final Field overrides = field("bedrockLevelSoundEventOverrides");
        final Object previousOverrides = overrides.get(BedrockProtocol.MAPPINGS);
        final Object previousLevelSoundEvents = levelSoundEvents.get(BedrockProtocol.MAPPINGS);
        final Object previousJavaSounds = javaSounds.get(BedrockProtocol.MAPPINGS);
        final ByteBuf buffer = Unpooled.buffer();
        try {
            overrides.set(BedrockProtocol.MAPPINGS, Map.of());
            levelSoundEvents.set(BedrockProtocol.MAPPINGS, Map.of("swim", Map.of("minecraft:player",
                    new SoundEvents.Sound("random.swim", 1F, 1F, 0.6F, 1.4F))));
            javaSounds.set(BedrockProtocol.MAPPINGS, Map.of("random.swim", new BedrockMappingData.JavaSound(7, "minecraft:entity.player.swim", SoundSource.PLAYERS)));
            // A quarter of the 24-bit range, which is also not a valid block runtime id to look a sound up with.
            final int data = 0x3FFFFF;
            final var packet = swimPacket(buffer, user, data);
            handler.getValue().handle(packet);

            assertFalse(packet.isCancelled());
            assertEquals(data / 16777215F, packet.get(Types.FLOAT, 0));
        } finally {
            overrides.set(BedrockProtocol.MAPPINGS, previousOverrides);
            levelSoundEvents.set(BedrockProtocol.MAPPINGS, previousLevelSoundEvents);
            javaSounds.set(BedrockProtocol.MAPPINGS, previousJavaSounds);
            buffer.release();
        }
    }

    private static Field field(final String name) throws NoSuchFieldException {
        final Field field = BedrockMappingData.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static PacketWrapperImpl swimPacket(final ByteBuf buffer, final UserConnection user, final int data) throws Exception {
        BedrockTypes.STRING.write(buffer, "swim");
        BedrockTypes.POSITION_3F.write(buffer, new Position3f(10.5F, 64.5F, 20.5F));
        BedrockTypes.VAR_INT.writePrimitive(buffer, data);
        BedrockTypes.STRING.write(buffer, "minecraft:player");
        buffer.writeBoolean(false).writeBoolean(false).writeLongLE(7);
        BedrockTypes.OPTIONAL_POSITION_3F.write(buffer, null);
        return new PacketWrapperImpl(ClientboundBedrockPackets.LEVEL_SOUND_EVENT, buffer, user);
    }

}
