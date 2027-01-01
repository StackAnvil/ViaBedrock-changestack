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
import java.util.List;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.provider.PurchaseReceiptProvider;
import net.raphimc.viabedrock.protocol.storage.AuthData;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.HandshakeStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

final class PurchaseReceipts {

    private PurchaseReceipts() {
    }

    static void send(final UserConnection user, final PurchaseReceiptProvider provider) {
        if (provider == null || !connected(user)) {
            return;
        }
        final AuthData account = user.get(AuthData.class);
        final HandshakeStorage address = user.get(HandshakeStorage.class);
        final GameSessionStorage session = user.get(GameSessionStorage.class);
        if (account == null || address == null || session == null) {
            return;
        }
        final GameSessionStorage.StoreEntry store = session.getStoreEntry();
        if (store == null || store.id().isBlank()) {
            return;
        }
        final String[] receipts;
        try {
            final PurchaseReceiptProvider.Route route = provider.authorizedRoute(user);
            if (route == null || !store.id().equals(route.storeId()) || !address.hostname().equalsIgnoreCase(route.hostname())
                    || address.port() != route.port() || address.hostname().isBlank()) {
                return;
            }
            final List<String> entries = provider.receipts(user, route);
            if (entries == null || entries.isEmpty() || entries.size() > 10000) {
                return;
            }
            receipts = entries.toArray(String[]::new);
            for (final String entry : receipts) {
                if (entry == null || entry.isBlank()) {
                    return;
                }
            }
            if (!route.equals(provider.authorizedRoute(user))) {
                return;
            }
        } catch (final RuntimeException ignored) {
            // Provider failures can include sensitive account data.
            return;
        }
        if (!connected(user) || user.get(AuthData.class) != account || user.get(HandshakeStorage.class) != address
                || user.get(GameSessionStorage.class) != session || session.getStoreEntry() != store) {
            return;
        }
        final PacketWrapper packet = PacketWrapper.create(ServerboundBedrockPackets.PURCHASE_RECEIPT, user);
        packet.write(BedrockTypes.STRING_ARRAY, receipts);
        packet.sendToServer(BedrockProtocol.class);
    }

    private static boolean connected(final UserConnection user) {
        return !user.isPendingDisconnect() && user.getChannel().isActive();
    }

}
