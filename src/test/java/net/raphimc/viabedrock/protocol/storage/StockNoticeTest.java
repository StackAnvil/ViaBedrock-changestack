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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.BossEventOperationType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class StockNoticeTest {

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
