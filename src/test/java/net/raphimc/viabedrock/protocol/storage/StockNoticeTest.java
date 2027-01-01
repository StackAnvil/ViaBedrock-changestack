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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.BossEventOperationType;
import net.raphimc.viabedrock.platform.ViaBedrockConfig.Presentation;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.packet.HudPackets;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class StockNoticeTest {

    @Test
    void javaToastsUseTheNegotiatedReceiverOrTheirOwnTemporaryBossBar() {
        final UserConnection user = mock(UserConnection.class);
        final var channels = new ChannelStorage();
        final var queue = new NativeToastQueue();
        when(user.get(ChannelStorage.class)).thenReturn(channels);
        when(user.get(NativeToastQueue.class)).thenReturn(queue);
        when(user.get(ResourcePackStorage.class)).thenReturn(ResourcePackStorage.empty(Presentation.JAVA));
        when(user.get(EntityTracker.class)).thenReturn(mock(EntityTracker.class));
        try (var packets = mockStatic(PacketWrapper.class)) {
            final var bar = spy(new PacketWrapperImpl(ClientboundPackets26_4.BOSS_EVENT, null, user));
            final var remove = spy(new PacketWrapperImpl(ClientboundPackets26_4.BOSS_EVENT, null, user));
            final var popup = spy(new PacketWrapperImpl(ClientboundPackets26_4.CUSTOM_PAYLOAD, null, user));
            doNothing().when(bar).send(BedrockProtocol.class);
            doNothing().when(remove).send(BedrockProtocol.class);
            doNothing().when(popup).send(BedrockProtocol.class);
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.BOSS_EVENT, user)).thenReturn(bar, remove);
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user)).thenReturn(popup);

            HudPackets.presentToast(user, queue.add(new NativeToastQueue.Toast("Checkpoint", "Platform B")));
            verify(bar).send(BedrockProtocol.class);
            assertTrue(bar.get(Types.TAG, 0).toString().contains("Platform B"));
            verify(popup, never()).send(BedrockProtocol.class);
            channels.addChannels(List.of(StockNotice.TOAST_CHANNEL));
            for (int tick = 0; tick <= NativeToastQueue.DISPLAY_TICKS + NativeToastQueue.SLIDE_OUT_TICKS; tick++) {
                HudPackets.presentToast(user, queue.tick());
            }
            assertEquals(BossEventOperationType.REMOVE.ordinal(), remove.get(Types.VAR_INT, 0));
            assertEquals(bar.get(Types.UUID, 0), remove.get(Types.UUID, 0));
            HudPackets.presentToast(user, queue.add(new NativeToastQueue.Toast("§aFinish", "Jump 5")));
            verify(popup).send(BedrockProtocol.class);
            assertEquals("§aFinish", popup.get(Types.STRING, 1));
            assertEquals("Jump 5", popup.get(Types.STRING, 2));
            verify(remove).send(BedrockProtocol.class);
        }
    }

    @Test
    void queueTimerUpdatesInPlaceAndLeavingOnlyRemovesItsOwnBar() {
        final UserConnection user = mock(UserConnection.class);
        try (var packets = mockStatic(PacketWrapper.class)) {
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.BOSS_EVENT, user))
                    .thenAnswer(call -> new PacketWrapperImpl(ClientboundPackets26_4.BOSS_EVENT, null, user));
            final var queue = new MatchmakingQueue();
            final var popups = new NativeToastQueue();
            queue.enter("Waiting", 0);
            final var first = queue.notice().update(user, queue.title(), queue.timer());
            assertEquals(BossEventOperationType.ADD.ordinal(), first.get(Types.VAR_INT, 0));
            assertEquals((short) 0, first.get(Types.UNSIGNED_BYTE, 0));
            final var id = first.get(Types.UUID, 0);
            final var popup = popups.notice().update(user, "Hello", "World");
            assertNotEquals(id, popup.get(Types.UUID, 0));
            assertTrue(popup.get(Types.TAG, 0).toString().contains("World"));
            assertTrue(queue.tick(1_000_000_000L));
            final var changed = queue.notice().update(user, queue.title(), queue.timer());
            assertEquals(id, changed.get(Types.UUID, 0));
            assertEquals(BossEventOperationType.UPDATE_NAME.ordinal(), changed.get(Types.VAR_INT, 0));
            assertTrue(changed.get(Types.TAG, 0).toString().contains("00:01"));
            final var remove = queue.notice().update(user, "", "");
            assertEquals(id, remove.get(Types.UUID, 0));
            assertEquals(BossEventOperationType.REMOVE.ordinal(), remove.get(Types.VAR_INT, 0));
            assertNull(queue.notice().update(user, "", ""));
        }
    }

}
