/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

class StartGameServerConfigurationTest {

    @ParameterizedTest
    @CsvSource({"false,false", "true,false", "true,true"})
    void optionalPresenceLeavesTheFollowingTelemetryFieldsAligned(final boolean presence, final boolean override) {
        final ByteBuf buffer = Unpooled.buffer();
        try {
            buffer.writeBoolean(true); // server configuration
            buffer.writeBoolean(false); // gathering
            buffer.writeBoolean(false); // store entry point
            buffer.writeBoolean(presence);
            if (presence) {
                buffer.writeBoolean(override);
                if (override) {
                    BedrockTypes.STRING.write(buffer, "override");
                }
            }
            buffer.writeBoolean(true); // managed chat settings
            buffer.writeBoolean(true); // enabled
            final String[] telemetry = {"server", "scenario", "world", "owner"};
            for (final String field : telemetry) {
                BedrockTypes.STRING.write(buffer, field);
            }

            final var wrapper = new PacketWrapperImpl(ClientboundBedrockPackets.START_GAME, buffer, null);
            assertTrue(JoinPackets.readServerConfiguration(wrapper));
            for (final String field : telemetry) {
                assertEquals(field, wrapper.read(BedrockTypes.STRING));
            }
            assertFalse(buffer.isReadable());
        } finally {
            buffer.release();
        }
    }

}
