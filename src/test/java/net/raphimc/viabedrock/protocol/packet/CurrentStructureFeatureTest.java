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
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class CurrentStructureFeatureTest {

    @Test
    void updatesReplaceTheOccupiedStructureAndDoNotSurviveLeavingOrChangingDimension() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        ClientPlayerPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.CURRENT_STRUCTURE_FEATURE), isNull(), handler.capture());
        final var user = mock(UserConnection.class);
        final var tracker = mock(EntityTracker.class);
        when(user.get(EntityTracker.class)).thenReturn(tracker);
        receive(handler.getValue(), user, "minecraft:fortress");
        final var player = new ClientPlayerEntity(user, 1, UUID.randomUUID(), new PlayerAbilities(1, (byte) 0, (byte) 0));
        when(tracker.getClientPlayer()).thenReturn(player);
        assertEquals("", player.currentStructureFeature());
        receive(handler.getValue(), user, "minecraft:monument");
        assertEquals("minecraft:monument", player.currentStructureFeature());
        receive(handler.getValue(), user, "example:ruins");
        assertEquals("example:ruins", player.currentStructureFeature());
        receive(handler.getValue(), user, "");
        assertEquals("", player.currentStructureFeature());
        receive(handler.getValue(), user, "minecraft:fortress");
        player.setDimensionChangeInfo(new ClientPlayerEntity.DimensionChangeInfo(1L));
        assertEquals("", player.currentStructureFeature());
    }

    private static void receive(final PacketHandler handler, final UserConnection user, final String name) throws Exception {
        final var buffer = Unpooled.buffer();
        try {
            BedrockTypes.STRING.write(buffer, name);
            final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.CURRENT_STRUCTURE_FEATURE, buffer, user);
            handler.handle(packet);
            assertTrue(packet.isCancelled());
            assertFalse(buffer.isReadable());
        } finally {
            buffer.release();
        }
    }

}
