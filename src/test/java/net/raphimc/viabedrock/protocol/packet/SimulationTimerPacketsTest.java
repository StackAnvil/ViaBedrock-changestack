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
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.LevelEvent;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.SimulationTimer;
import net.raphimc.viabedrock.protocol.storage.WorldClockTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SimulationTimerPacketsTest {

    private final UserConnection user = mock(UserConnection.class);
    private PacketHandler handler;

    @BeforeEach
    void register() {
        final var protocol = mock(BedrockProtocol.class);
        WorldEffectPackets.register(protocol);
        final var event = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.LEVEL_EVENT), eq(ClientboundPackets26_4.LEVEL_EVENT), event.capture());
        this.handler = event.getValue();
        when(this.user.get(SimulationTimer.class)).thenReturn(new SimulationTimer());
    }

    @Test
    void pauseAndStepShareThePauseFlagAndKeepRelativeSpeedChanges() throws Exception {
        this.expectState(LevelEvent.GlobalPause, 0F, 1, 20F, true);
        this.expectState(LevelEvent.SimTimeScale, 0.5F, 3, 10F, true);
        this.expectState(LevelEvent.SimTimeScale, 0.5F, 0, 5F, true);
        this.expectState(LevelEvent.SimTimeStep, 0F, 0, 5F, false);
        this.expectState(LevelEvent.SimTimeStep, 0F, 42, 5F, true);
        this.expectState(LevelEvent.SimTimeScale, 1F, 0, 20F, true);
        this.expectState(LevelEvent.GlobalPause, 0F, 0, 20F, false);
    }

    @Test
    void stoppedClocksNeedUnitResetAndExtremeRatesStayInRange() throws Exception {
        this.expectState(LevelEvent.SimTimeScale, 25F, 0, 200F, false);
        this.expectState(LevelEvent.SimTimeScale, 0.001F, 0, 1F, false);
        this.expectState(LevelEvent.SimTimeScale, 10F, 0, 2F, false);
        this.expectState(LevelEvent.SimTimeScale, -1F, 0, 20F, true);
        this.expectState(LevelEvent.GlobalPause, 0F, 0, 20F, true);
        this.expectState(LevelEvent.SimTimeScale, 2F, 0, 20F, true);
        this.expectState(LevelEvent.SimTimeScale, 1F, 0, 20F, false);
        this.expectState(LevelEvent.SimTimeScale, 0F, 0, 20F, true);
        this.expectState(LevelEvent.SimTimeScale, 1F, 0, 20F, false);
        this.expectState(LevelEvent.SimTimeScale, Float.NaN, 0, 20F, true);
    }

    @Test
    void daylightAndGameTimeExcludePlayerTicksDuringOverlappingPauses() throws Exception {
        final var entities = mock(EntityTracker.class);
        final var player = mock(ClientPlayerEntity.class);
        final var session = mock(GameSessionStorage.class);
        final var clocks = new WorldClockTracker();
        when(this.user.get(EntityTracker.class)).thenReturn(entities);
        when(this.user.get(GameSessionStorage.class)).thenReturn(session);
        when(this.user.get(WorldClockTracker.class)).thenReturn(clocks);
        when(entities.getClientPlayer()).thenReturn(player);
        when(session.getLevelTime()).thenReturn(500L);
        clocks.setLegacyTime(500L, 13000L, true);

        when(player.age()).thenReturn(20);
        this.expectState(LevelEvent.GlobalPause, 0F, 1, 20F, true);
        when(player.age()).thenReturn(80);
        assertEquals(13020L, WorldPackets.overworldTime(this.user).orElseThrow());
        this.expectState(LevelEvent.SimTimeScale, 0F, 0, 20F, true);
        when(player.age()).thenReturn(120);
        this.expectState(LevelEvent.SimTimeStep, 0F, 0, 20F, true);
        when(player.age()).thenReturn(160);
        assertEquals(520L, WorldPackets.currentJavaGameTime(this.user));
        this.expectState(LevelEvent.SimTimeScale, 1F, 0, 20F, false);
        when(player.age()).thenReturn(170);
        assertEquals(13030L, WorldPackets.overworldTime(this.user).orElseThrow());
        assertEquals(530L, WorldPackets.currentJavaGameTime(this.user));
    }

    private void expectState(final LevelEvent event, final float x, final int data, final float rate, final boolean frozen) throws Exception {
        final var input = Unpooled.buffer();
        try {
            BedrockTypes.VAR_INT.writePrimitive(input, event.getValue());
            BedrockTypes.POSITION_3F.write(input, new Position3f(x, 12F, 5F));
            BedrockTypes.VAR_INT.writePrimitive(input, data);
            final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.LEVEL_EVENT, input, this.user);
            this.handler.handle(packet);
            assertFalse(packet.isCancelled());
            assertEquals(ClientboundPackets26_4.TICKING_STATE, packet.getPacketType());
            assertEquals(rate, packet.get(Types.FLOAT, 0), 0.00001F);
            assertEquals(frozen, packet.get(Types.BOOLEAN, 0));
        } finally {
            input.release();
        }
    }

}
