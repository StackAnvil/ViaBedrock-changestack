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
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

final class TickingAreaLoadStatusTest {

    @Test
    void preloadCanResumeTerrainButCannotReopenAfterSpawn() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        JoinPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.TICKING_AREAS_LOAD_STATUS), isNull(), handler.capture());
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        receive(handler.getValue(), user, true);
        final var player = new ClientPlayerEntity(user, 1, UUID.randomUUID(), new PlayerAbilities(1, (byte) 0, (byte) 0));
        when(entities.getClientPlayer()).thenReturn(player);
        assertFalse(player.isWaitingForTickingAreas());
        receive(handler.getValue(), user, true);
        receive(handler.getValue(), user, true);
        assertTrue(player.isWaitingForTickingAreas());
        receive(handler.getValue(), user, false);
        assertFalse(player.isWaitingForTickingAreas());
        receive(handler.getValue(), user, true);
        player.setDimensionChangeInfo(new ClientPlayerEntity.DimensionChangeInfo(14L));
        assertFalse(player.isWaitingForTickingAreas());
        receive(handler.getValue(), user, true);
        assertFalse(player.isWaitingForTickingAreas());
        player.setDimensionChangeInfo(null);
        receive(handler.getValue(), user, true);
        player.setInitiallySpawned();
        assertFalse(player.isWaitingForTickingAreas());
        receive(handler.getValue(), user, true);
        assertFalse(player.isWaitingForTickingAreas());
    }

    private static void receive(final PacketHandler handler, final UserConnection user, final boolean waiting) throws Exception {
        final var bytes = Unpooled.buffer().writeBoolean(waiting);
        try {
            final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.TICKING_AREAS_LOAD_STATUS, bytes, user);
            handler.handle(packet);
            assertTrue(packet.isCancelled());
            assertFalse(bytes.isReadable());
        } finally {
            bytes.release();
        }
    }

}
