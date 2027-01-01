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
package net.raphimc.viabedrock.protocol.model;

import com.viaversion.viaversion.api.type.Type;
import io.netty.buffer.ByteBuf;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.util.ArrayList;
import java.util.List;

public record HudVisibilityUpdate(List<Integer> elements, int visibility) {

    public static final Type<HudVisibilityUpdate> TYPE = new Type<>(HudVisibilityUpdate.class) {
        @Override
        public HudVisibilityUpdate read(final ByteBuf buffer) {
            final int count = BedrockTypes.UNSIGNED_VAR_INT.readPrimitive(buffer);
            if (count < 0 || count > 4096) {
                throw new IllegalArgumentException("Invalid HUD element count");
            }
            final List<Integer> elements = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                elements.add(BedrockTypes.VAR_INT.readPrimitive(buffer));
            }
            return new HudVisibilityUpdate(elements, BedrockTypes.VAR_INT.readPrimitive(buffer));
        }

        @Override
        public void write(final ByteBuf buffer, final HudVisibilityUpdate value) {
            BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(buffer, value.elements.size());
            for (final int element : value.elements) {
                BedrockTypes.VAR_INT.writePrimitive(buffer, element);
            }
            BedrockTypes.VAR_INT.writePrimitive(buffer, value.visibility);
        }
    };

    public HudVisibilityUpdate {
        elements = List.copyOf(elements);
        if (elements.size() > 4096) {
            throw new IllegalArgumentException("Invalid HUD element count");
        }
    }

}
