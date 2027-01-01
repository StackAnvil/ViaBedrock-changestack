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
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PlayerActionType;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.storage.BlockUseStorage;
import net.raphimc.viabedrock.protocol.storage.CameraEffectsStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SleepingPlayersTextTest {

    @Test
    void disabledNoticeFollowsTheLatestMultiplayerCount() {
        final UserConnection user = mock(UserConnection.class);
        when(user.get(WorldEffectPackets.SleepingPlayers.class)).thenReturn(
                new WorldEffectPackets.SleepingPlayers(0, 1, false),
                new WorldEffectPackets.SleepingPlayers(1, 2, false),
                new WorldEffectPackets.SleepingPlayers(1, 2, true));
        assertFalse(WorldEffectPackets.sleepDisabled(user));
        assertTrue(WorldEffectPackets.sleepDisabled(user));
        assertFalse(WorldEffectPackets.sleepDisabled(user));
    }

    @Test
    void leaveBedReleasesUseBeforeDelayedConfirmationAndIgnoresRepeatedRequests() {
        final ClientPlayerEntity player = mock(ClientPlayerEntity.class);
        final UserConnection user = mock(UserConnection.class);
        final CameraEffectsStorage camera = mock(CameraEffectsStorage.class);
        when(user.get(CameraEffectsStorage.class)).thenReturn(camera);
        final BlockUseStorage use = new BlockUseStorage();
        final BlockPosition result = new BlockPosition(0, 119, 3);
        use.hold();
        use.begin(1, result, new Position3f(0.5F, 0.5F, 0.5F));
        when(player.user()).thenReturn(user);
        when(user.get(BlockUseStorage.class)).thenReturn(use);
        doCallRealMethod().when(player).reportSleeping(anyBoolean());
        doCallRealMethod().when(player).inBed();
        doCallRealMethod().when(player).flushSleepStart();

        doCallRealMethod().when(player).requestWake();
        player.reportSleeping(true);
        player.flushSleepStart();
        assertTrue(player.requestWake());
        assertFalse(player.inBed());
        assertFalse(player.requestWake());
        verify(player, never()).sendPlayerActionPacketToServer(PlayerActionType.StopItemUseOn, result, 0);
        player.flushSleepStart();
        player.flushSleepStart();
        verify(player).sendPlayerActionPacketToServer(PlayerActionType.StopSleeping);
        verify(camera).refreshAimAssist();
        verify(player).sendPlayerActionPacketToServer(PlayerActionType.StopItemUseOn, result, 0);

        player.reportSleeping(false);
        player.reportSleeping(false);
        verify(player, times(2)).sendPlayerActionPacketToServer(PlayerActionType.StopSleeping);
        verify(camera, times(2)).refreshAimAssist();
        verify(player).sendPlayerActionPacketToServer(PlayerActionType.StopItemUseOn, result, 0);
        player.reportSleeping(true);
        assertTrue(player.inBed());
    }

    @Test
    void wakeAnimationAndMetadataAcknowledgeOneExitAndAllowReentry() {
        final ClientPlayerEntity player = mock(ClientPlayerEntity.class);
        final UserConnection user = mock(UserConnection.class);
        final BlockUseStorage use = new BlockUseStorage();
        final BlockPosition result = new BlockPosition(0, 119, 3);
        use.hold();
        use.begin(1, result, new Position3f(0.5F, 0.5F, 0.5F));
        when(player.user()).thenReturn(user);
        when(user.get(BlockUseStorage.class)).thenReturn(use);
        doCallRealMethod().when(player).reportSleeping(anyBoolean());
        doCallRealMethod().when(player).inBed();
        doCallRealMethod().when(player).flushSleepStart();

        player.reportSleeping(false);
        player.reportSleeping(true);
        verify(player, never()).sendPlayerActionPacketToServer(any());
        player.flushSleepStart();
        assertNull(use.release());
        player.reportSleeping(true);
        player.reportSleeping(false);
        player.reportSleeping(false);
        verify(player, never()).sendPlayerActionPacketToServer(PlayerActionType.StopItemUseOn, result, 0);
        player.reportSleeping(true);

        player.flushSleepStart();
        player.flushSleepStart();
        final var actions = inOrder(player);
        actions.verify(player).sendPlayerActionPacketToServer(PlayerActionType.StartSleeping);
        actions.verify(player).sendPlayerActionPacketToServer(PlayerActionType.StopSleeping);
        actions.verify(player).sendPlayerActionPacketToServer(PlayerActionType.StopItemUseOn, result, 0);
        actions.verify(player).sendPlayerActionPacketToServer(PlayerActionType.StartSleeping);
        verify(player).sendPlayerActionPacketToServer(any(), any(), anyInt());
        verify(player, times(3)).sendPlayerActionPacketToServer(any());
    }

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
