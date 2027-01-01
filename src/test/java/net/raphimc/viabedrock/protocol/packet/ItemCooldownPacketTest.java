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
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.model.ItemCooldown;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ItemCooldownPacketTest {

    @ParameterizedTest
    @ValueSource(ints = {55, 0, -1, 32768})
    void translatesSharedCategoriesAndClearsExpiredCooldowns(final int ticks) throws Exception {
        final String category = "Probe shared: Ω";
        final ByteBuf input = Unpooled.buffer();
        final ByteBuf output = Unpooled.buffer();
        try {
            BedrockTypes.STRING.write(input, category);
            BedrockTypes.VAR_INT.write(input, ticks);
            final PacketWrapper packet = new PacketWrapperImpl(ClientboundBedrockPackets.PLAYER_START_ITEM_COOLDOWN, input, null);
            new TestProtocol().translate(packet);
            packet.writeToBuffer(output);

            assertEquals(ClientboundPackets26_4.COOLDOWN.getId(), Types.VAR_INT.read(output));
            assertEquals(new ItemCooldown(category, 2.75F).javaComponent().cooldownGroup(), Types.STRING.read(output));
            assertEquals(Math.max(0, ticks), Types.VAR_INT.read(output));
            assertEquals(0, input.readableBytes());
            assertEquals(0, output.readableBytes());
        } finally {
            input.release();
            output.release();
        }
    }

    @Test
    void ignoresTruncatedCooldownsAndResetsWithTrailingData() throws Exception {
        final var user = mock(UserConnection.class);
        final var info = mock(ProtocolInfo.class);
        when(user.getProtocolInfo()).thenReturn(info);
        when(info.protocolVersion()).thenReturn(ProtocolVersion.v26_4_1);
        when(info.serverProtocolVersion()).thenReturn(ProtocolVersion.v26_4_1);
        final ByteBuf input = Unpooled.buffer();
        try {
            BedrockTypes.STRING.write(input, "minecraft:ender_pearl");
            this.assertIgnored(user, input.duplicate());
            BedrockTypes.VAR_INT.write(input, 0);
            this.assertIgnored(user, input.writeByte(1).duplicate());
        } finally {
            input.release();
        }
    }

    @Test
    void longCategoriesFitJavaIdentifiersAndStillMatchTheirItem() throws Exception {
        final String category = "probe:" + "Ω".repeat(8192);
        final var group = new ItemCooldown(category, 2F).javaComponent().cooldownGroup();
        assertTrue(group.length() <= Short.MAX_VALUE);
        assertNotEquals(group, ItemCooldown.javaGroup(category + "x"));
        final ByteBuf input = Unpooled.buffer();
        final ByteBuf output = Unpooled.buffer();
        try {
            BedrockTypes.STRING.write(input, category);
            BedrockTypes.VAR_INT.write(input, 40);
            final PacketWrapper packet = new PacketWrapperImpl(ClientboundBedrockPackets.PLAYER_START_ITEM_COOLDOWN, input, null);
            new TestProtocol().translate(packet);
            packet.writeToBuffer(output);
            assertEquals(ClientboundPackets26_4.COOLDOWN.getId(), Types.VAR_INT.read(output));
            assertEquals(group, Types.STRING.read(output));
            assertEquals(40, Types.VAR_INT.read(output));
        } finally {
            input.release();
            output.release();
        }
    }

    private void assertIgnored(final UserConnection user, final ByteBuf input) throws Exception {
        final PacketWrapper packet = new PacketWrapperImpl(ClientboundBedrockPackets.PLAYER_START_ITEM_COOLDOWN, input, user);
        new TestProtocol().translate(packet);
        assertTrue(packet.isCancelled());
    }

    private static final class TestProtocol extends BedrockProtocol {

        private TestProtocol() {
            InventoryPackets.register(this);
        }

        private void translate(final PacketWrapper packet) throws Exception {
            final var mapping = this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
            mapping.applyType(packet);
            mapping.handler().handle(packet);
        }

    }

}
