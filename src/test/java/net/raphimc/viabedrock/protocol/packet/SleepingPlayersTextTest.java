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

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SleepingPlayersTextTest {

    @Test
    void preJoinCountsSurviveUntilThePlayerEntersBedWithoutSendingChat() {
        final var user = mock(UserConnection.class);
        final var bytes = Unpooled.buffer();
        try {
            BedrockTypes.VAR_INT.writePrimitive(bytes, 9801);
            final CompoundTag data = new CompoundTag();
            data.putInt("sleepingPlayerCount", 2);
            data.putInt("overworldPlayerCount", 5);
            data.putInt("ableToSleep", 1);
            BedrockTypes.COMPOUND_TAG_VALUE.write(bytes, data);
            final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.LEVEL_EVENT_GENERIC, bytes, user);
            assertTrue(WorldEffectPackets.storeEarlySleepingPlayers(packet));
            assertFalse(bytes.isReadable());
            verify(user).put(new WorldEffectPackets.SleepingPlayers(2, 5, true));
            verifyNoMoreInteractions(user);
        } finally {
            bytes.release();
        }
    }

    @Test
    void aLonePlayerSkipsTheNightEvenWhenSleepingIsNotPossible() {
        assertEquals("multiplayer.playersSkippingNight", WorldEffectPackets.sleepingPlayersKey(0, 1, false));
        assertEquals("multiplayer.playersSkippingNight", WorldEffectPackets.sleepingPlayersKey(1, 1, true));
    }

    @Test
    void sharedWorldsReportBlockedSleepThenProgressThenSkipping() {
        assertEquals("multiplayer.playersSleepingNotPossible", WorldEffectPackets.sleepingPlayersKey(1, 3, false));
        assertEquals("multiplayer.playersSleeping", WorldEffectPackets.sleepingPlayersKey(1, 3, true));
        assertEquals("multiplayer.playersSkippingNight", WorldEffectPackets.sleepingPlayersKey(3, 3, true));
    }

}
