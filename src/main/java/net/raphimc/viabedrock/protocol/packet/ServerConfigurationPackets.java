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

import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import java.nio.charset.StandardCharsets;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

public final class ServerConfigurationPackets {

    private ServerConfigurationPackets() {
    }

    public static void register(final BedrockProtocol protocol) {
        protocol.registerClientbound(ClientboundBedrockPackets.SERVER_STORE_INFO, null, wrapper -> {
            wrapper.cancel();
            final GameSessionStorage.StoreEntry store = readStore(wrapper);
            if (wrapper.read(Types.REMAINING_BYTES).length == 0) {
                wrapper.user().get(GameSessionStorage.class).setStoreEntry(store);
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.SERVER_PRESENCE_INFO, null, wrapper -> {
            wrapper.cancel();
            final String presence = readPresence(wrapper);
            if (wrapper.read(Types.REMAINING_BYTES).length == 0) {
                wrapper.user().get(GameSessionStorage.class).setRichPresenceId(presence);
            }
        });
    }

    static GameSessionStorage.StoreEntry readStore(final PacketWrapper wrapper) {
        if (!wrapper.read(Types.BOOLEAN)) {
            return null;
        }
        return new GameSessionStorage.StoreEntry(wrapper.read(BedrockTypes.STRING), wrapper.read(BedrockTypes.STRING));
    }

    static String readPresence(final PacketWrapper wrapper) {
        if (!wrapper.read(Types.BOOLEAN) || !wrapper.read(Types.BOOLEAN)) {
            return null;
        }
        final byte[] id = wrapper.read(BedrockTypes.BYTE_ARRAY);
        if (id.length > 50) {
            throw new IllegalArgumentException("Rich presence ID exceeds 50 bytes");
        }
        return id.length == 0 ? null : new String(id, StandardCharsets.UTF_8);
    }

}
