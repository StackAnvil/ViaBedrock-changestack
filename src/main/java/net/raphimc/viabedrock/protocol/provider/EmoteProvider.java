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
package net.raphimc.viabedrock.protocol.provider;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.platform.providers.Provider;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import java.util.UUID;

/** Client integrations may consume native emotes directly or through the versioned payload. */
public class EmoteProvider implements Provider {

    public static final String CHANNEL = "viabedrock:emote";
    public static final int VERSION = 1;

    private PacketWrapper payload(final UserConnection user, final UUID player, final int kind) {
        if (!user.get(ChannelStorage.class).hasChannel(CHANNEL)) {
            return null;
        }
        final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_3.CUSTOM_PAYLOAD, user);
        packet.write(Types.STRING, CHANNEL);
        packet.write(Types.VAR_INT, VERSION);
        packet.write(Types.VAR_INT, kind);
        packet.write(Types.UUID, player);
        return packet;
    }

    public boolean isEmoting(final UserConnection user) {
        return false;
    }

    public void play(final UserConnection user, final UUID player, final UUID emote, final long lengthTicks, final int flags) {
        final PacketWrapper packet = this.payload(user, player, 0);
        if (packet == null) {
            return;
        }
        packet.write(Types.UUID, emote);
        packet.write(Types.VAR_LONG, lengthTicks);
        packet.write(Types.UNSIGNED_BYTE, (short) flags);
        packet.send(BedrockProtocol.class);
    }

    public void setAvailable(final UserConnection user, final UUID player, final UUID[] emotes) {
        final PacketWrapper packet = this.payload(user, player, 1);
        if (packet == null) {
            return;
        }
        packet.write(Types.UUID_ARRAY, emotes);
        packet.send(BedrockProtocol.class);
    }

}
