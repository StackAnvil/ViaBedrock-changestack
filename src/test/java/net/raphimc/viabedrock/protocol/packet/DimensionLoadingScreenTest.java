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
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PlayerActionType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ServerboundLoadingScreenPacketType;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.storage.CameraEffectsStorage;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class DimensionLoadingScreenTest {

    @Test
    void earlyAcknowledgmentLeavesFormsPendingUntilTheDestinationTick() {
        final UserConnection user = mock(UserConnection.class);
        final var player = spy(new ClientPlayerEntity(user, 1, UUID.randomUUID(), new PlayerAbilities(1, (byte) 0, (byte) 0)));
        doNothing().when(player).sendPlayerActionPacketToServer(any(), anyInt());
        try (var packets = mockStatic(PacketFactory.class)) {
            player.beginDimensionChange(7L);
            player.acknowledgeDimensionChange();
            player.setDimensionChangeInfo(null);
            assertTrue(player.isDimensionScreenPending());
            packets.verifyNoInteractions();
            verify(player, never()).sendPlayerActionPacketToServer(any(), anyInt());
            player.tickDimensionScreen();
            player.tickDimensionScreen();
            assertFalse(player.isDimensionScreenPending());
            packets.verify(() -> PacketFactory.sendBedrockLoadingScreen(user, ServerboundLoadingScreenPacketType.StartLoadingScreen, 7L));
            verify(player).sendPlayerActionPacketToServer(PlayerActionType.ChangeDimensionAck, 0);
        }
    }

    @Test
    void travelThatFinishesBeforeTheFirstTickReportsOnlyTheFinalDestination() {
        final UserConnection user = mock(UserConnection.class);
        final var player = new ClientPlayerEntity(user, 1, UUID.randomUUID(), new PlayerAbilities(1, (byte) 0, (byte) 0));
        try (var packets = mockStatic(PacketFactory.class)) {
            player.beginDimensionChange(1L);
            player.beginDimensionChange(2L);
            packets.verifyNoInteractions();
            player.setDimensionChangeInfo(null);
            player.finishDimensionLoad();
            player.tickDimensionScreen();
            packets.verify(() -> PacketFactory.sendBedrockLoadingScreen(user, ServerboundLoadingScreenPacketType.StartLoadingScreen, 2L));
            packets.verify(() -> PacketFactory.sendBedrockLoadingScreen(user, ServerboundLoadingScreenPacketType.EndLoadingScreen, 2L));
            packets.verifyNoMoreInteractions();
        }
    }

    @Test
    void interruptedTravelStartsOnceAndEndsWithTheLastDestinationWhenTerrainIsReady() {
        final UserConnection user = mock(UserConnection.class);
        final CameraEffectsStorage camera = mock(CameraEffectsStorage.class);
        when(user.get(CameraEffectsStorage.class)).thenReturn(camera);
        final var player = new ClientPlayerEntity(user, 1, UUID.randomUUID(), new PlayerAbilities(1, (byte) 0, (byte) 0));
        try (var packets = mockStatic(PacketFactory.class)) {
            player.beginDimensionChange(0L);
            packets.verifyNoInteractions();
            player.tickDimensionScreen();
            player.tickDimensionScreen();
            player.beginDimensionChange(0xFFFFFFFFL);
            verifyNoInteractions(camera);
            player.finishDimensionLoad();
            player.setDimensionChangeInfo(null);
            assertTrue(player.isLoadingDimension());
            packets.verify(() -> PacketFactory.sendBedrockLoadingScreen(user, ServerboundLoadingScreenPacketType.StartLoadingScreen, 0L));
            packets.verifyNoMoreInteractions();

            player.finishDimensionLoad();
            player.finishDimensionLoad();
            assertFalse(player.isLoadingDimension());
            verify(camera).refreshAimAssist();
            packets.verify(() -> PacketFactory.sendBedrockLoadingScreen(user, ServerboundLoadingScreenPacketType.EndLoadingScreen, 0xFFFFFFFFL));
            packets.verifyNoMoreInteractions();

            player.beginDimensionChange(null);
            player.setDimensionChangeInfo(null);
            player.finishDimensionLoad();
            verify(camera, times(2)).refreshAimAssist();
            packets.verifyNoMoreInteractions();
        }
    }

}
