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
import com.viaversion.viaversion.api.minecraft.GlobalBlockPosition;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import net.raphimc.viabedrock.protocol.storage.SpawnPositionStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class SpawnPositionTest {

    private static final BlockPosition UNSET = new BlockPosition(Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE);

    @Test
    void personalSpawnAndResetLeaveTheCompassPointIntact() throws Exception {
        final var user = mock(UserConnection.class);
        final var spawns = new SpawnPositionStorage(new BlockPosition(398, 59, 398));
        when(user.get(SpawnPositionStorage.class)).thenReturn(spawns);
        final var protocol = mock(BedrockProtocol.class);
        WorldPackets.register(protocol);
        final var capture = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.SET_SPAWN_POSITION),
                eq(ClientboundPackets26_4.SET_DEFAULT_SPAWN_POSITION), capture.capture());
        final var handler = capture.getValue();

        final var personal = new BlockPosition(-9, 76, 25);
        final var bed = new BlockPosition(-10, 76, 25);
        assertTrue(receive(user, handler, 0, personal, 0, bed).isCancelled());
        assertEquals(new SpawnPositionStorage.PlayerSpawn(Dimension.OVERWORLD, personal, bed), spawns.playerSpawn());
        assertCompass(user, spawns, new GlobalBlockPosition("minecraft:overworld", 398, 59, 398));

        final var target = new BlockPosition(16, 82, -17);
        final var world = receive(user, handler, 1, target, 0, UNSET);
        assertFalse(world.isCancelled());
        final var expected = new GlobalBlockPosition("minecraft:overworld", 16, 82, -17);
        assertEquals(expected, world.get(Types.GLOBAL_POSITION, 0));
        assertEquals(personal, spawns.playerSpawn().position());
        assertTrue(receive(user, handler, 0, UNSET, 3, UNSET).isCancelled());
        assertNull(spawns.playerSpawn());
        assertTrue(receive(user, handler, 1, new BlockPosition(0, 32767, 0), 0, UNSET).isCancelled());
        assertCompass(user, spawns, expected);
    }

    private static void assertCompass(final UserConnection user, final SpawnPositionStorage spawns, final GlobalBlockPosition expected) {
        try (var packets = mockStatic(PacketWrapper.class)) {
            final var packet = mock(PacketWrapper.class);
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.SET_DEFAULT_SPAWN_POSITION, user)).thenReturn(packet);
            spawns.sendWorldSpawn(user);
            verify(packet).write(Types.GLOBAL_POSITION, expected);
            verify(packet).send(BedrockProtocol.class);
        }
    }

    private static PacketWrapper receive(final UserConnection user, final PacketHandler handler, final int type,
                                         final BlockPosition position, final int dimension, final BlockPosition block) throws Exception {
        final var bytes = Unpooled.buffer();
        try {
            BedrockTypes.VAR_INT.write(bytes, type);
            BedrockTypes.BLOCK_POSITION.write(bytes, position);
            BedrockTypes.VAR_INT.write(bytes, dimension);
            BedrockTypes.BLOCK_POSITION.write(bytes, block);
            final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.SET_SPAWN_POSITION, bytes, user);
            handler.handle(packet);
            assertFalse(bytes.isReadable());
            return packet;
        } finally {
            bytes.release();
        }
    }

}
