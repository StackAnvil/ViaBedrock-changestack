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

import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.TrimDataStorage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TrimDataPacketsTest {

    @Test
    void readsPatternsBeforeMaterialsAndResolvesTheFirstMaterialEntry() {
        final var buffer = Unpooled.buffer();
        buffer.writeByte(1);
        string(buffer, "minecraft:coast_armor_trim_smithing_template");
        string(buffer, "coast");
        buffer.writeByte(2);
        string(buffer, "iron");
        string(buffer, "§i");
        string(buffer, "minecraft:iron_ingot");
        string(buffer, "iron");
        string(buffer, "§f");
        string(buffer, "minecraft:iron_block");

        final TrimDataStorage data = TrimDataPackets.read(buffer);
        assertEquals(List.of(new TrimDataStorage.Pattern("minecraft:coast_armor_trim_smithing_template", "coast")), data.patterns());
        assertEquals(2, data.materials().size());
        assertEquals("§i", data.material("iron").orElseThrow().color());
        assertEquals("minecraft:iron_ingot", data.material("iron").orElseThrow().itemName());
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    void malformedUpdatesPreserveTheRegistryButAnEmptyUpdateClearsIt() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        TrimDataPackets.register(protocol);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.TRIM_DATA), isNull(), handler.capture());
        final var user = mock(UserConnection.class);
        when(user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class));
        final var bytes = Unpooled.buffer();
        try {
            // The unsigned pattern count does not fit in an int. Narrowing it would read two empty lists.
            bytes.writeInt(0x80808080).writeByte(16).writeByte(0);
            handler.getValue().handle(new PacketWrapperImpl(ClientboundBedrockPackets.TRIM_DATA, bytes, user));
            // The first pattern string length must not wrap to zero either.
            bytes.writeByte(1).writeInt(0x80808080).writeByte(16).writeShort(0);
            handler.getValue().handle(new PacketWrapperImpl(ClientboundBedrockPackets.TRIM_DATA, bytes, user));
            bytes.writeByte(0).writeByte(1);
            string(bytes, "gold");
            string(bytes, "§p");
            handler.getValue().handle(new PacketWrapperImpl(ClientboundBedrockPackets.TRIM_DATA, bytes, user));
            verify(user, never()).put(any(TrimDataStorage.class));

            bytes.writeShort(0);
            handler.getValue().handle(new PacketWrapperImpl(ClientboundBedrockPackets.TRIM_DATA, bytes, user));
            final var registry = ArgumentCaptor.forClass(TrimDataStorage.class);
            verify(user).put(registry.capture());
            assertTrue(registry.getValue().patterns().isEmpty());
            assertTrue(registry.getValue().materials().isEmpty());
        } finally {
            bytes.release();
        }
    }

    private static void string(final ByteBuf buffer, final String value) {
        final byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        buffer.writeByte(bytes.length);
        buffer.writeBytes(bytes);
    }

}
