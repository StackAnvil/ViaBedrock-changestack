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
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import java.util.Collections;
import java.util.List;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.provider.PurchaseReceiptProvider;
import net.raphimc.viabedrock.protocol.storage.AuthData;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.HandshakeStorage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.mockito.Mockito.*;

final class PurchaseReceiptsTest {

    private final UserConnection user = mock(UserConnection.class);
    private final PurchaseReceiptProvider provider = mock(PurchaseReceiptProvider.class);
    private final PurchaseReceiptProvider.Route route = new PurchaseReceiptProvider.Route("fixture.invalid", 19132, "shop");
    private final GameSessionStorage session = mock(GameSessionStorage.class, CALLS_REAL_METHODS);

    @BeforeEach
    void connect() {
        final Channel channel = mock(Channel.class);
        when(channel.isActive()).thenReturn(true);
        when(this.user.getChannel()).thenReturn(channel);
        final var account = mock(AuthData.class);
        when(this.user.get(AuthData.class)).thenReturn(account);
        when(this.user.get(HandshakeStorage.class)).thenReturn(new HandshakeStorage(2259, "Fixture.invalid", 19132));
        when(this.user.get(GameSessionStorage.class)).thenReturn(this.session);
        this.session.setStoreEntry(new GameSessionStorage.StoreEntry("shop", "Fixture"));
        when(this.provider.authorizedRoute(this.user)).thenReturn(this.route);
    }

    @Test
    void sendsOnlyTheAuthorizedVectorOnTheMatchingConnection() throws Exception {
        final var packet = spy(new PacketWrapperImpl(ServerboundBedrockPackets.PURCHASE_RECEIPT, null, this.user));
        doNothing().when(packet).sendToServer(BedrockProtocol.class);
        when(this.provider.receipts(this.user, this.route)).thenReturn(List.of("a", "bc"));
        try (var packets = mockStatic(PacketWrapper.class)) {
            packets.when(() -> PacketWrapper.create(ServerboundBedrockPackets.PURCHASE_RECEIPT, this.user)).thenReturn(packet);
            PurchaseReceipts.send(this.user, this.provider);
            verify(packet).sendToServer(BedrockProtocol.class);
            final var data = Unpooled.buffer();
            try {
                packet.writeToBuffer(data);
                final byte[] bytes = new byte[data.readableBytes()];
                data.readBytes(bytes);
                assertArrayEquals(new byte[]{92, 2, 1, 97, 2, 98, 99}, bytes);
            } finally {
                data.release();
            }
        }
    }

    @Test
    void rejectsUntrustedRoutesBeforeReadingAnyReceipts() throws Exception {
        try (var packets = mockStatic(PacketWrapper.class)) {
            when(this.provider.authorizedRoute(this.user)).thenReturn(null,
                    new PurchaseReceiptProvider.Route("other.invalid", 19132, "shop"),
                    new PurchaseReceiptProvider.Route("fixture.invalid", 19133, "shop"),
                    new PurchaseReceiptProvider.Route("fixture.invalid", 19132, "other"));
            for (int i = 0; i < 4; i++) {
                PurchaseReceipts.send(this.user, this.provider);
            }
            this.session.setStoreEntry(null);
            PurchaseReceipts.send(this.user, this.provider);
            verify(this.provider, never()).receipts(any(), any());
            packets.verifyNoInteractions();
        }
    }

    @Test
    void dropsMissingInvalidRevokedOrStaleGrants() throws Exception {
        try (var packets = mockStatic(PacketWrapper.class)) {
            when(this.provider.receipts(this.user, this.route)).thenReturn(List.of()).thenReturn(List.of(" "))
                    .thenReturn(Collections.nCopies(10001, "a")).thenThrow(new IllegalStateException()).thenReturn(List.of("a"));
            for (int i = 0; i < 4; i++) {
                PurchaseReceipts.send(this.user, this.provider);
            }
            when(this.provider.authorizedRoute(this.user)).thenReturn(this.route, null, this.route);
            PurchaseReceipts.send(this.user, this.provider);
            final var replacement = mock(AuthData.class);
            doAnswer(call -> {
                when(this.user.get(AuthData.class)).thenReturn(replacement);
                return List.of("a");
            }).when(this.provider).receipts(this.user, this.route);
            PurchaseReceipts.send(this.user, this.provider);
            doAnswer(call -> {
                when(this.user.isPendingDisconnect()).thenReturn(true);
                return List.of("a");
            }).when(this.provider).receipts(this.user, this.route);
            PurchaseReceipts.send(this.user, this.provider);
            packets.verifyNoInteractions();
        }
    }

}
