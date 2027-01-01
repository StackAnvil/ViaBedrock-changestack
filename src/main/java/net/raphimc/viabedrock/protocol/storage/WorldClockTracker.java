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

import net.pistonmaster.stackanvil.environment.WorldClocks;

import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.exception.InformativeException;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.util.List;

public class WorldClockTracker extends WorldClocks implements StorableObject {

    public List<ClockUpdate> readUpdates(final PacketWrapper wrapper) throws InformativeException {
        return this.readUpdates(wrapper, 0);
    }

    public List<ClockUpdate> readUpdates(final PacketWrapper wrapper, final int clientTick) throws InformativeException {
        return this.readUpdates(new Input<InformativeException>() {
            @Override
            public int unsignedInt() throws InformativeException {
                return wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
            }

            @Override
            public long unsignedLong() throws InformativeException {
                return wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
            }

            @Override
            public int signedInt() throws InformativeException {
                return wrapper.read(BedrockTypes.VAR_INT);
            }

            @Override
            public boolean flag() throws InformativeException {
                return wrapper.read(Types.BOOLEAN);
            }

            @Override
            public int period() throws InformativeException {
                return wrapper.read(BedrockTypes.INT_LE);
            }

            @Override
            public String name() throws InformativeException {
                return wrapper.read(BedrockTypes.STRING);
            }
        }, clientTick);
    }

}
