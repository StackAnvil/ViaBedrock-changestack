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

import com.viaversion.viaversion.api.type.Types;
import net.raphimc.viabedrock.api.model.PlayerInputPermissions;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.PlayerInputStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

public final class InputPermissionPackets {

    public static void register(final BedrockProtocol protocol) {
        protocol.registerClientbound(ClientboundBedrockPackets.UPDATE_CLIENT_INPUT_LOCKS, null, wrapper -> {
            wrapper.cancel();
            final PlayerInputPermissions permissions = new PlayerInputPermissions(wrapper.read(BedrockTypes.UNSIGNED_VAR_INT));
            if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                throw new IllegalArgumentException("Unexpected input permission fields");
            }
            final PlayerInputStorage storage = wrapper.user().get(PlayerInputStorage.class);
            storage.setPermissions(permissions);
            final var player = wrapper.user().get(EntityTracker.class).getClientPlayer();
            player.setInputFlags(storage.standardInputFlags());
            storage.sendSnapshot();
        });
    }

    private InputPermissionPackets() {
    }

}
