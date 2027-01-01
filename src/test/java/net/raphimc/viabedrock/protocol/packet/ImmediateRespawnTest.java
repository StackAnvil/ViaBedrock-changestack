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
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import io.netty.channel.embedded.EmbeddedChannel;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PlayerActionType;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.storage.CameraEffectsStorage;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.mockito.Mockito.*;

final class ImmediateRespawnTest {

    @Test
    void automaticRespawnWaitsOneTickAndCannotFollowThePlayerAcrossDimensions() {
        final var channel = new EmbeddedChannel();
        channel.freezeTime();
        final var user = mock(UserConnection.class);
        final var tracker = mock(EntityTracker.class);
        when(user.getChannel()).thenReturn(channel);
        when(user.get(EntityTracker.class)).thenReturn(tracker);
        final var player = new ClientPlayerEntity(user, 12, UUID.randomUUID(), new PlayerAbilities(1, (byte) 0, (byte) 0));
        when(tracker.getClientPlayer()).thenReturn(player);
        player.setHealth(0);
        final var packet = mock(PacketWrapper.class);
        try (var factory = mockStatic(PacketWrapper.class)) {
            factory.when(() -> PacketWrapper.create(ServerboundBedrockPackets.RESPAWN, user)).thenReturn(packet);
            player.requestAutomaticRespawn();
            player.requestAutomaticRespawn();
            channel.runScheduledPendingTasks();
            verifyNoInteractions(packet);
            channel.advanceTimeBy(50, TimeUnit.MILLISECONDS);
            channel.runScheduledPendingTasks();
            verify(packet).write(Types.BYTE, (byte) 2);
            verify(packet).write(BedrockTypes.UNSIGNED_VAR_LONG, 12L);
            verify(packet).sendToServer(BedrockProtocol.class);

            player.requestAutomaticRespawn();
            player.beginDimensionChange(null);
            player.setDimensionChangeInfo(null);
            player.finishDimensionLoad();
            channel.advanceTimeBy(50, TimeUnit.MILLISECONDS);
            channel.runScheduledPendingTasks();
            verify(packet).sendToServer(BedrockProtocol.class);
        } finally {
            channel.finishAndReleaseAll();
        }
    }

    @Test
    void deathInAnotherDimensionAcknowledgesTheRespawnBeforeTheTransfer() {
        final UserConnection user = mock(UserConnection.class);
        final CameraEffectsStorage camera = mock(CameraEffectsStorage.class);
        when(user.get(CameraEffectsStorage.class)).thenReturn(camera);
        final var player = spy(new ClientPlayerEntity(user, 1, UUID.randomUUID(),
                new PlayerAbilities(1, (byte) 0, (byte) 0)));
        doNothing().when(player).sendPlayerActionPacketToServer(any(), anyInt());
        player.setHealth(0);
        player.beginDimensionChange(null);
        player.acknowledgeDimensionChange();
        verify(player, never()).sendPlayerActionPacketToServer(any(), anyInt());
        player.setDimensionChangeInfo(null);
        player.finishDimensionLoad();
        verifyNoInteractions(camera);
        player.setHealth(20);
        player.acknowledgeRespawn();
        final var order = inOrder(player, camera);
        order.verify(player).sendPlayerActionPacketToServer(PlayerActionType.Respawn, -1);
        order.verify(camera).refreshAimAssist();
        order.verify(player).sendPlayerActionPacketToServer(PlayerActionType.ChangeDimensionAck, 0);
        order.verify(camera).refreshAimAssist();
        player.finishDimensionLoad();
        verify(camera, times(2)).refreshAimAssist();
    }

}
