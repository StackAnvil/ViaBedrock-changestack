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

import net.pistonmaster.stackanvil.movement.TimedEffect;

import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;

/** Confirmed effect, exact history binding and the latest paired input clock. */
public record MovementEffect(int entityId, int type, int duration, long serverTick, long clientFrame, long inputTick, long inputFrame, long historyStartTick) {

    public static final String CHANNEL = "viabedrock:movement_effect_v3";
    public static final Type<MovementEffect> TYPE = new Type<>(MovementEffect.class) {
        @Override
        public MovementEffect read(final ByteBuf buffer) {
            if (Types.VAR_INT.readPrimitive(buffer) != 3
                    || Types.VAR_INT.readPrimitive(buffer) != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) {
                throw new IllegalArgumentException("Unsupported movement effect");
            }
            return new MovementEffect(Types.VAR_INT.readPrimitive(buffer), Types.VAR_INT.readPrimitive(buffer),
                    Types.VAR_INT.readPrimitive(buffer), Types.VAR_LONG.readPrimitive(buffer), Types.VAR_LONG.readPrimitive(buffer),
                    Types.VAR_LONG.readPrimitive(buffer), Types.VAR_LONG.readPrimitive(buffer), Types.VAR_LONG.readPrimitive(buffer));
        }

        @Override
        public void write(final ByteBuf buffer, final MovementEffect effect) {
            Types.VAR_INT.writePrimitive(buffer, 3);
            Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
            Types.VAR_INT.writePrimitive(buffer, effect.entityId());
            Types.VAR_INT.writePrimitive(buffer, effect.type());
            Types.VAR_INT.writePrimitive(buffer, effect.duration());
            Types.VAR_LONG.writePrimitive(buffer, effect.serverTick());
            Types.VAR_LONG.writePrimitive(buffer, effect.clientFrame());
            Types.VAR_LONG.writePrimitive(buffer, effect.inputTick());
            Types.VAR_LONG.writePrimitive(buffer, effect.inputFrame());
            Types.VAR_LONG.writePrimitive(buffer, effect.historyStartTick());
        }
    };

    public MovementEffect {
        if (clientFrame < -1 || inputFrame < -1) {
            throw new IllegalArgumentException("Invalid movement effect context");
        }
    }

    public TimedEffect timed() {
        return new TimedEffect(this.entityId, this.type, this.duration, this.serverTick, this.clientFrame, this.inputTick, this.inputFrame, this.historyStartTick);
    }

    public boolean isGlideBoost() {
        return this.timed().isGlideBoost();
    }

    /** Native command construction uses unsigned clock order and signed 32-bit duration arithmetic. */
    public int adjustedDuration(final long tick) {
        return this.timed().adjustedDuration(tick);
    }

    public boolean hasTiming() {
        return this.timed().hasTiming();
    }

    /** Age a confirmed snapshot from its paired frame without inventing an evicted frame identity. */
    public int remainingAt(final long frame) {
        return this.timed().remainingAt(frame);
    }

    public boolean activeAt(final long frame) {
        return this.timed().activeAt(frame);
    }

}
