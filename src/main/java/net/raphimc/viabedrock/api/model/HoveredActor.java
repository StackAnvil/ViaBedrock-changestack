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
package net.raphimc.viabedrock.api.model;

import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;

/**
 * The Java entity under the client's crosshair and the hit point relative to that entity's position, as Java's interact
 * packet carries it. A Java client sends no packet when its crosshair target changes, but a native client reports the
 * hovered actor so the server can answer with the interact text.
 */
public record HoveredActor(int javaEntityId, float x, float y, float z) {

    public static final HoveredActor NONE = new HoveredActor(-1, 0F, 0F, 0F);
    public static final String CHANNEL = "viabedrock:hovered_actor";
    /** Carries the server's interact text for the hovered actor and held item as a string, empty when there is none. */
    public static final String INTERACT_TEXT_CHANNEL = "viabedrock:interact_text";
    public static final Type<HoveredActor> TYPE = new Type<>(HoveredActor.class) {
        @Override
        public HoveredActor read(final ByteBuf buffer) {
            if (Types.VAR_INT.readPrimitive(buffer) != 1
                    || Types.VAR_INT.readPrimitive(buffer) != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) {
                throw new IllegalArgumentException("Unsupported hovered actor");
            }
            return new HoveredActor(Types.VAR_INT.readPrimitive(buffer), buffer.readFloat(), buffer.readFloat(), buffer.readFloat());
        }

        @Override
        public void write(final ByteBuf buffer, final HoveredActor value) {
            Types.VAR_INT.writePrimitive(buffer, 1);
            Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
            Types.VAR_INT.writePrimitive(buffer, value.javaEntityId());
            buffer.writeFloat(value.x());
            buffer.writeFloat(value.y());
            buffer.writeFloat(value.z());
        }
    };

}
