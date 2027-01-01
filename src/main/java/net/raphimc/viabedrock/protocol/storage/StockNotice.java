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
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.BossEventOperationType;

import java.util.UUID;

/** A top-of-screen label that leaves the server's titles, action bar and real bosses alone. */
public final class StockNotice {

    public static final String TOAST_CHANNEL = "viabedrock:java_toast_v1";

    private final UUID id = UUID.randomUUID();
    private String shown;

    public void show(final UserConnection user, final String title, final String content) {
        final PacketWrapper packet = this.update(user, title, content);
        if (packet != null) {
            packet.send(BedrockProtocol.class);
        }
    }

    PacketWrapper update(final UserConnection user, final String title, final String content) {
        final String text = title.isEmpty() ? content : content.isEmpty() ? title : title + "§r  " + content;
        if (text.isEmpty() ? this.shown == null : text.equals(this.shown)) {
            return null;
        }
        final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_4.BOSS_EVENT, user);
        packet.write(Types.UUID, this.id);
        if (text.isEmpty()) {
            packet.write(Types.VAR_INT, BossEventOperationType.REMOVE.ordinal());
            this.shown = null;
            return packet;
        }
        packet.write(Types.VAR_INT, (this.shown == null ? BossEventOperationType.ADD : BossEventOperationType.UPDATE_NAME).ordinal());
        packet.write(Types.TAG, TextUtil.stringToNbt(text, user));
        if (this.shown == null) {
            packet.write(Types.FLOAT, 1F);
            packet.write(Types.VAR_INT, 6); // white
            packet.write(Types.VAR_INT, 0); // continuous
            packet.write(Types.UNSIGNED_BYTE, (short) 0); // no music, sky or fog changes
        }
        this.shown = text;
        return packet;
    }

}
