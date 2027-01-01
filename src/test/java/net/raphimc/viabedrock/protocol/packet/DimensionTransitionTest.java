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
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PlayerRespawnState;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

final class DimensionTransitionTest {

    @Test
    void invalidDestinationsLeaveTheActiveWorldIntact() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        WorldPackets.register(protocol);
        final var capture = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.CHANGE_DIMENSION),
                eq(ClientboundPackets26_4.RESPAWN), capture.capture());
        for (final int dimension : new int[]{3, -1, 4, Integer.MAX_VALUE}) {
            reject(capture.getValue(), dimension, new Position3f(0, 64, 0));
        }
        reject(capture.getValue(), 1, new Position3f(Float.NaN, 64, 0));
        reject(capture.getValue(), 2, new Position3f(0, Float.POSITIVE_INFINITY, 0));
        reject(capture.getValue(), 0, new Position3f(0, 64, Float.NEGATIVE_INFINITY));
    }

    @Test
    void nonFiniteRespawnDoesNotMoveThePlayerOrResetTheirInventory() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        ClientPlayerPackets.register(protocol);
        final var capture = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.RESPAWN), eq(ClientboundPackets26_4.RESPAWN), capture.capture());
        final var user = mock(UserConnection.class);
        final var bytes = Unpooled.buffer();
        try {
            BedrockTypes.POSITION_3F.write(bytes, new Position3f(4, Float.NaN, 9));
            Types.BYTE.write(bytes, (byte) PlayerRespawnState.ReadyToSpawn.getValue());
            BedrockTypes.UNSIGNED_VAR_LONG.write(bytes, 1L);
            final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.RESPAWN, bytes, user);
            capture.getValue().handle(packet);
            assertTrue(packet.isCancelled());
            verifyNoInteractions(user);
        } finally {
            bytes.release();
        }
    }

    private static void reject(final PacketHandler handler, final int dimension, final Position3f position) throws Exception {
        final var user = mock(UserConnection.class);
        final var bytes = Unpooled.buffer();
        try {
            BedrockTypes.VAR_INT.write(bytes, dimension);
            BedrockTypes.POSITION_3F.write(bytes, position);
            Types.BOOLEAN.write(bytes, false);
            Types.BOOLEAN.write(bytes, true);
            BedrockTypes.UNSIGNED_INT_LE.write(bytes, 4294967295L);
            final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.CHANGE_DIMENSION, bytes, user);
            handler.handle(packet);
            assertTrue(packet.isCancelled());
            verify(user, never()).put(any());
        } finally {
            bytes.release();
        }
    }

}
