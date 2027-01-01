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

import net.pistonmaster.stackanvil.camera.CameraEase;
import net.pistonmaster.stackanvil.camera.CameraFovState;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import net.pistonmaster.stackanvil.camera.CameraFovState.Value;
import net.pistonmaster.stackanvil.camera.CameraFovState.Command;
import net.pistonmaster.stackanvil.camera.CameraFovState.Transition;

public final class CameraFovStateCodec {

    public static final Type<CameraFovState> TYPE = new Type<>(CameraFovState.class) {
        @Override
        public CameraFovState read(final ByteBuf b) {
            if (Types.VAR_INT.readPrimitive(b) != 1) {
                throw new IllegalArgumentException("Unsupported camera FOV payload version");
            }
            final long sequence = b.readLong();
            final float elapsed = b.readFloat();
            final Transition transition = new Transition(b.readBoolean(), b.readBoolean(), b.readBoolean(),
                    readValue(b), readValue(b), readValue(b), b.readFloat(), b.readFloat(), readEase(b));
            final Command command = b.readBoolean() ? new Command(b.readFloat(), b.readFloat(), readEase(b), b.readBoolean()) : null;
            if (b.isReadable()) {
                throw new IllegalArgumentException("Unexpected camera FOV payload fields");
            }
            return new CameraFovState(sequence, elapsed, transition, command);
        }

        @Override
        public void write(final ByteBuf b, final CameraFovState state) {
            Types.VAR_INT.writePrimitive(b, 1);
            b.writeLong(state.sequence()).writeFloat(state.elapsed());
            final Transition t = state.transition();
            b.writeBoolean(t.active()).writeBoolean(t.easing()).writeBoolean(t.clear());
            writeValue(b, t.start());
            writeValue(b, t.target());
            writeValue(b, t.current());
            b.writeFloat(t.progress()).writeFloat(t.duration());
            Types.VAR_INT.writePrimitive(b, t.ease().ordinal());
            b.writeBoolean(state.command() != null);
            if (state.command() != null) {
                b.writeFloat(state.command().value()).writeFloat(state.command().duration());
                Types.VAR_INT.writePrimitive(b, state.command().ease().ordinal());
                b.writeBoolean(state.command().clear());
            }
        }
    };

    private static CameraEase readEase(final ByteBuf b) {
        final int ordinal = Types.VAR_INT.readPrimitive(b);
        if (ordinal < 0 || ordinal >= CameraEase.values().length) {
            throw new IllegalArgumentException("Invalid camera easing function");
        }
        return CameraEase.values()[ordinal];
    }

    private static Value readValue(final ByteBuf b) {
        return new Value(b.readFloat(), b.readFloat());
    }

    private static void writeValue(final ByteBuf b, final Value value) {
        b.writeFloat(value.localFactor()).writeFloat(value.radians());
    }

    private CameraFovStateCodec() { }

}
