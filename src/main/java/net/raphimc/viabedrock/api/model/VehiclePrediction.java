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
import net.raphimc.viabedrock.protocol.model.Position3f;

import java.util.Objects;

/**
 * Completed motion of the controlling local vehicle, paired with a player frame.
 *
 * @param verticalCollision whether the vehicle's last move hit a block vertically; native sends it with the rider's input
 */
public record VehiclePrediction(long frameId, VehiclePredictionContext context, Position3f position, Position3f motion,
                                boolean verticalCollision) {

    public static final String CHANNEL = "viabedrock:vehicle_prediction_v1";
    public static final Type<VehiclePrediction> TYPE = new Type<>(VehiclePrediction.class) {
        @Override
        public VehiclePrediction read(final ByteBuf buffer) {
            VehiclePredictionContext.readHeader(buffer);
            final long frameId = Types.VAR_LONG.readPrimitive(buffer);
            final VehiclePrediction frame = new VehiclePrediction(frameId, VehiclePredictionContext.readContext(buffer), readVector(buffer), readVector(buffer),
                    buffer.readBoolean());
            if (buffer.isReadable()) {
                throw new IllegalArgumentException("Unexpected vehicle prediction fields");
            }
            return frame;
        }

        @Override
        public void write(final ByteBuf buffer, final VehiclePrediction value) {
            VehiclePredictionContext.writeHeader(buffer);
            Types.VAR_LONG.writePrimitive(buffer, value.frameId());
            VehiclePredictionContext.writeContext(buffer, value.context());
            writeVector(buffer, value.position());
            writeVector(buffer, value.motion());
            buffer.writeBoolean(value.verticalCollision());
        }
    };

    public VehiclePrediction(final long frameId, final VehiclePredictionContext context, final Position3f position, final Position3f motion) {
        this(frameId, context, position, motion, false);
    }

    public VehiclePrediction {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(context.vehicle(), "vehicle");
        if (frameId < 0) {
            throw new IllegalArgumentException("Invalid vehicle prediction frame identity");
        }
        requireFinite(position);
        requireFinite(motion);
    }

    public boolean matches(final Position3f position) {
        return close(this.position.x(), position.x()) && close(this.position.y(), position.y()) && close(this.position.z(), position.z());
    }

    private static boolean close(final float expected, final float actual) {
        return Math.abs(expected - actual) <= Math.max(0.001F, Math.ulp(actual) * 2F);
    }

    private static void requireFinite(final Position3f vector) {
        if (vector == null || !Float.isFinite(vector.x()) || !Float.isFinite(vector.y()) || !Float.isFinite(vector.z())) {
            throw new IllegalArgumentException("Non-finite vehicle prediction");
        }
    }

    private static Position3f readVector(final ByteBuf buffer) {
        return new Position3f(buffer.readFloat(), buffer.readFloat(), buffer.readFloat());
    }

    private static void writeVector(final ByteBuf buffer, final Position3f vector) {
        buffer.writeFloat(vector.x());
        buffer.writeFloat(vector.y());
        buffer.writeFloat(vector.z());
    }

}
