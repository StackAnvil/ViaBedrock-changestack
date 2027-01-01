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
import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.api.protocol.packet.PacketType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.GameRulesStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class PlayPacketsTest {

    @Test
    void worldOptionsSendOnlyValidatedEditsAsSettingsCommandsInOrder() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        PlayPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerServerbound(eq(ServerboundPackets26_3.SET_GAME_RULE), isNull(), handler.capture());
        final var user = mock(UserConnection.class);
        final var rules = mock(GameRulesStorage.class);
        when(user.get(GameRulesStorage.class)).thenReturn(rules);
        when(rules.toBedrockGameRuleCommand(45, "false")).thenReturn("/gamerule showDeathMessages false");
        when(rules.toBedrockGameRuleCommand(40, "3")).thenReturn("/gamerule randomTickSpeed 3");
        final List<PacketWrapper> sent = new ArrayList<>();
        try (var packets = mockStatic(PacketWrapper.class)) {
            packets.when(() -> PacketWrapper.create(any(PacketType.class), any(UserConnection.class))).thenAnswer(call ->
                    new PacketWrapperImpl(call.<PacketType>getArgument(0), null, user) {
                        @Override
                        public void sendToServer(final Class<? extends Protocol> protocol, final boolean skipCurrentPipeline) {
                            sent.add(this);
                        }
                    });
            final var input = Unpooled.buffer();
            try {
                Types.VAR_INT.writePrimitive(input, 3);
                Types.VAR_INT.writePrimitive(input, 45); // show_death_messages
                Types.STRING.write(input, "false");
                Types.VAR_INT.writePrimitive(input, 999);
                Types.STRING.write(input, "true");
                Types.VAR_INT.writePrimitive(input, 40); // random_tick_speed
                Types.STRING.write(input, "3");
                final var edit = new PacketWrapperImpl(ServerboundPackets26_3.SET_GAME_RULE, input, user);
                handler.getValue().handle(edit);
                assertTrue(edit.isCancelled());
                assertEquals(0, input.readableBytes());
            } finally {
                input.release();
            }
        }
        assertEquals(2, sent.size());
        for (int i = 0; i < sent.size(); i++) {
            final var packet = sent.get(i);
            assertEquals(ServerboundBedrockPackets.SETTINGS_COMMAND, packet.getPacketType());
            final var buffer = Unpooled.buffer();
            try {
                packet.writeToBuffer(buffer);
                assertEquals(140, Types.VAR_INT.readPrimitive(buffer));
                assertEquals(i == 0 ? "/gamerule showDeathMessages false" : "/gamerule randomTickSpeed 3", BedrockTypes.STRING.read(buffer));
                assertEquals(0, buffer.readByte());
                assertEquals(0, buffer.readableBytes());
            } finally {
                buffer.release();
            }
        }
    }

    @Test
    void writesTheWorldOptionsResponseExpectedByJava263() throws Exception {
        final PacketWrapper wrapper = new PacketWrapperImpl(ClientboundPackets26_4.GAME_RULE_VALUES, null, null);
        PlayPackets.writeJavaGameRuleValues(wrapper, Map.of("minecraft:advance_time", "false"));

        final ByteBuf buffer = Unpooled.buffer();
        try {
            wrapper.writeToBuffer(buffer);
            assertEquals(ClientboundPackets26_4.GAME_RULE_VALUES.getId(), Types.VAR_INT.read(buffer));
            assertEquals(1, Types.VAR_INT.read(buffer));
            assertEquals("minecraft:advance_time", Types.STRING.read(buffer));
            assertEquals("false", Types.STRING.read(buffer));
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

}
