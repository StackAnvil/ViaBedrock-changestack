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
package com.viaversion.viafabricplus.bedrock.screen;

import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import java.util.HexFormat;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.AbilitiesIndex;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.SerializedAbilitiesData_SerializedAbilitiesLayer;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class BedrockWorldSettingsTest {

    @Test
    void unlockAndCommandRequestsWaitForTheServerToChangeWorldSettings() throws Exception {
        final var session = mock(GameSessionStorage.class, CALLS_REAL_METHODS);
        final var host = player(3);
        session.setWorldTemplateOptionLocked(true);
        assertRequest(session, host, "400300");
        assertTrue(session.isWorldTemplateOptionLocked());
        session.setWorldTemplateOptionLocked(false);
        assertRequest(session, host, "400100");
        assertFalse(session.areCommandsEnabled());
        session.setCommandsEnabled(true);
        assertRequest(session, host, "400200");
        assertTrue(session.areCommandsEnabled());
    }

    @Test
    void rejectsNonHostsAndConfirmationsFromAnEarlierPlayerOrWorld() {
        final var session = mock(GameSessionStorage.class, CALLS_REAL_METHODS);
        final var packet = new PacketWrapperImpl(ServerboundBedrockPackets.SIMPLE_EVENT, null, null);
        final var operator = player(1);
        assertFalse(BedrockWorldSettings.read(session, operator).writeRequest(packet, session, operator));
        final var host = player(4);
        final var choice = BedrockWorldSettings.read(session, host);
        assertFalse(choice.writeRequest(packet, session, player(4)));
        assertFalse(choice.writeRequest(packet, mock(GameSessionStorage.class, CALLS_REAL_METHODS), host));
        session.setWorldTemplateOptionLocked(true);
        assertFalse(choice.writeRequest(packet, session, host));
        session.setWorldTemplateOptionLocked(false);
        host.getOrCreateLayer(SerializedAbilitiesData_SerializedAbilitiesLayer.Base).setAbility(AbilitiesIndex.OperatorCommands, false);
        assertFalse(choice.writeRequest(packet, session, host));
    }

    private static PlayerAbilities player(final int permission) {
        final var player = new PlayerAbilities(41, (byte) 2, (byte) permission);
        player.getOrCreateLayer(SerializedAbilitiesData_SerializedAbilitiesLayer.Base).setAbility(AbilitiesIndex.OperatorCommands, true);
        return player;
    }

    private static void assertRequest(final GameSessionStorage session, final PlayerAbilities player, final String expected) throws Exception {
        final var packet = new PacketWrapperImpl(ServerboundBedrockPackets.SIMPLE_EVENT, null, null);
        assertTrue(BedrockWorldSettings.read(session, player).writeRequest(packet, session, player));
        final var buffer = Unpooled.buffer();
        try {
            packet.writeToBuffer(buffer);
            final byte[] bytes = new byte[buffer.readableBytes()];
            buffer.readBytes(bytes);
            assertEquals(expected, HexFormat.of().formatHex(bytes));
        } finally {
            buffer.release();
        }
    }

}
