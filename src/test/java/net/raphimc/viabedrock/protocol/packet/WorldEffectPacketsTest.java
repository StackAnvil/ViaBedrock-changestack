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
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WorldEffectPacketsTest {

    @Test
    void resolvesJukeboxSongsInTheSentRegistryOrder() {
        final CompoundTag registry = new CompoundTag();
        registry.put("minecraft:cat", new CompoundTag());
        registry.put("minecraft:far", new CompoundTag());

        assertEquals(0, WorldEffectPackets.jukeboxSongId(registry, "cat"));
        assertEquals(1, WorldEffectPackets.jukeboxSongId(registry, "far"));
        assertEquals(-1, WorldEffectPackets.jukeboxSongId(registry, "missing"));
    }

    @Test
    void writesPositionedJukeboxEventForJavaPlayback() throws Exception {
        final var wrapper = new PacketWrapperImpl(ClientboundPackets26_4.LEVEL_EVENT, null, null);
        final BlockPosition position = new BlockPosition(10, 64, -5);
        WorldEffectPackets.writeJukeboxEvent(wrapper, position, 1010, 7);

        final ByteBuf buffer = Unpooled.buffer();
        try {
            wrapper.writeToBuffer(buffer);
            assertEquals(ClientboundPackets26_4.LEVEL_EVENT.getId(), Types.VAR_INT.read(buffer));
            assertEquals(1010, Types.INT.read(buffer));
            assertEquals(position, Types.BLOCK_POSITION1_14.read(buffer));
            assertEquals(7, Types.INT.read(buffer));
            assertEquals(false, Types.BOOLEAN.read(buffer));
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

}
