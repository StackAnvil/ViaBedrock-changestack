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
package net.raphimc.viabedrock.api.model;

import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;

/** Flight values that the standard Java abilities packet cannot represent. */
public record FlightMovementContext(int entityId, int gameType, int levelGameType, float verticalSpeed, boolean legacyFriction,
                                    float frictionModifier, float dragModifier) {

    public static final String CHANNEL = "viabedrock:flight_movement";
    public static final Type<FlightMovementContext> TYPE = new Type<>(FlightMovementContext.class) {
        @Override
        public FlightMovementContext read(final ByteBuf buffer) {
            if (Types.VAR_INT.readPrimitive(buffer) != 1
                    || Types.VAR_INT.readPrimitive(buffer) != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) {
                throw new IllegalArgumentException("Unsupported flight movement context");
            }
            return new FlightMovementContext(Types.VAR_INT.readPrimitive(buffer), Types.VAR_INT.readPrimitive(buffer),
                    Types.VAR_INT.readPrimitive(buffer), Types.FLOAT.readPrimitive(buffer), Types.BOOLEAN.read(buffer),
                    Types.FLOAT.readPrimitive(buffer), Types.FLOAT.readPrimitive(buffer));
        }

        @Override
        public void write(final ByteBuf buffer, final FlightMovementContext context) {
            Types.VAR_INT.writePrimitive(buffer, 1);
            Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
            Types.VAR_INT.writePrimitive(buffer, context.entityId());
            Types.VAR_INT.writePrimitive(buffer, context.gameType());
            Types.VAR_INT.writePrimitive(buffer, context.levelGameType());
            Types.FLOAT.writePrimitive(buffer, context.verticalSpeed());
            Types.BOOLEAN.write(buffer, context.legacyFriction());
            Types.FLOAT.writePrimitive(buffer, context.frictionModifier());
            Types.FLOAT.writePrimitive(buffer, context.dragModifier());
        }
    };

    public FlightMovementContext {
        if (!Float.isFinite(verticalSpeed) || !Float.isFinite(frictionModifier) || !Float.isFinite(dragModifier)) {
            throw new IllegalArgumentException("Invalid flight movement attributes");
        }
    }

}
