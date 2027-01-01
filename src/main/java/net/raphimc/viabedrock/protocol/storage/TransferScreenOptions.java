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

import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.jspecify.annotations.Nullable;

/** Presentation for the transfer leaving this connection. Never forward these strings as destination query properties. */
public record TransferScreenOptions(String host, int port, @Nullable String title, @Nullable String body,
                                    @Nullable Boolean titleVisible, @Nullable Boolean bodyVisible, @Nullable String cancelText,
                                    @Nullable Boolean cancelVisible, @Nullable Float cancelDelaySeconds) implements StorableObject {

    public static TransferScreenOptions read(final PacketWrapper wrapper, final String host, final int port) {
        return new TransferScreenOptions(host, port,
                wrapper.read(Types.BOOLEAN) ? wrapper.read(BedrockTypes.STRING) : null,
                wrapper.read(Types.BOOLEAN) ? wrapper.read(BedrockTypes.STRING) : null,
                wrapper.read(Types.BOOLEAN) ? wrapper.read(Types.BOOLEAN) : null,
                wrapper.read(Types.BOOLEAN) ? wrapper.read(Types.BOOLEAN) : null,
                wrapper.read(Types.BOOLEAN) ? wrapper.read(BedrockTypes.STRING) : null,
                wrapper.read(Types.BOOLEAN) ? wrapper.read(Types.BOOLEAN) : null,
                wrapper.read(Types.BOOLEAN) ? wrapper.read(BedrockTypes.FLOAT_LE) : null);
    }

}
