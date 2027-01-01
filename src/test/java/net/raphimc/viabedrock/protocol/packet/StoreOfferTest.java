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

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.ViaManager;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.platform.providers.ViaProviders;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import java.util.UUID;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.provider.StoreOfferProvider;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

final class StoreOfferTest {

    @Test
    void routesOffersOnlyToTheCurrentConnectionsAvailableDestination() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        PlayPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.getPacket(91)), isNull(), handler.capture());
        final var user = mock(UserConnection.class);
        final var other = mock(UserConnection.class);
        final var session = mock(GameSessionStorage.class, CALLS_REAL_METHODS);
        when(user.get(GameSessionStorage.class)).thenReturn(session);
        when(other.get(GameSessionStorage.class)).thenReturn(mock(GameSessionStorage.class));
        final var providers = new ViaProviders();
        final var manager = mock(ViaManager.class);
        when(manager.getProviders()).thenReturn(providers);
        try (var via = mockStatic(Via.class)) {
            via.when(Via::getManager).thenReturn(manager);
            send(handler.getValue(), user, 1, false);
            final var provider = mock(StoreOfferProvider.class);
            providers.register(StoreOfferProvider.class, provider);
            final UUID offer = UUID.fromString("12345678-9abc-def0-8111-222233334444");
            send(handler.getValue(), user, 0, false);
            send(handler.getValue(), user, 255, false);
            verify(provider, times(2)).showMarketplaceOffer(user, offer);
            send(handler.getValue(), user, 1, false);
            verify(provider).showDressingRoomOffer(user, offer);
            session.setStoreEntry(new GameSessionStorage.StoreEntry("", "Name"));
            send(handler.getValue(), user, 2, false);
            final var store = new GameSessionStorage.StoreEntry("id", "Name");
            session.setStoreEntry(store);
            send(handler.getValue(), other, 2, false);
            send(handler.getValue(), user, 2, true);
            send(handler.getValue(), user, 2, false);
            session.setStoreEntry(null);
            send(handler.getValue(), user, 2, false);
            verify(provider).showServerPage(user, store);
            verifyNoMoreInteractions(provider);
        }
    }

    private static void send(final PacketHandler handler, final UserConnection user, final int redirect, final boolean trailing) throws Exception {
        final var bytes = Unpooled.buffer();
        try {
            bytes.writeLongLE(0x123456789ABCDEF0L).writeLongLE(0x8111222233334444L).writeByte(redirect);
            if (trailing) {
                bytes.writeByte(0);
            }
            final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.getPacket(91), bytes, user);
            handler.handle(packet);
            assertTrue(packet.isCancelled());
        } finally {
            bytes.release();
        }
    }

}
