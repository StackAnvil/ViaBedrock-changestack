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

import net.pistonmaster.stackanvil.camera.CameraShakeState;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.pistonmaster.stackanvil.camera.CameraShakeState.Snapshot;
import net.pistonmaster.stackanvil.camera.CameraShakeState.Event;
import net.pistonmaster.stackanvil.camera.CameraShakeState.Command;

public final class CameraShakeStateCodec {

    public static final Type<CameraShakeState> TYPE =
            new Type<>(CameraShakeState.class) {
                @Override
                public CameraShakeState read(final ByteBuf b) {
                    if (Types.VAR_INT.readPrimitive(b) != 1) {
                        throw new IllegalArgumentException(
                                "Unsupported camera shake payload version");
                    }
                    final long sequence = b.readLong();
                    final float elapsed = b.readFloat();
                    final long seed = b.readLong();
                    final float phase = b.readFloat();
                    final float positional = b.readFloat();
                    final float rotational = b.readFloat();
                    final int count = Types.VAR_INT.readPrimitive(b);
                    if (count < 0 || count > CameraShakeState.MAX_EVENTS) {
                        throw new IllegalArgumentException("Invalid camera shake event count");
                    }
                    final List<Event> events = new ArrayList<>(count);
                    for (int i = 0; i < count; i++) {
                        events.add(new Event(b.readUnsignedByte(), b.readFloat(), b.readFloat()));
                    }
                    final Command command =
                            b.readBoolean()
                                    ? new Command(
                                            b.readBoolean(),
                                            b.readUnsignedByte(),
                                            b.readFloat(),
                                            b.readFloat())
                                    : null;
                    if (b.isReadable()) {
                        throw new IllegalArgumentException(
                                "Unexpected camera shake payload fields");
                    }
                    return new CameraShakeState(
                            sequence,
                            elapsed,
                            new Snapshot(seed, phase, positional, rotational, events),
                            command);
                }

                @Override
                public void write(final ByteBuf b, final CameraShakeState s) {
                    Types.VAR_INT.writePrimitive(b, 1);
                    b.writeLong(s.sequence())
                            .writeFloat(s.elapsed())
                            .writeLong(s.snapshot().seed())
                            .writeFloat(s.snapshot().phase())
                            .writeFloat(s.snapshot().positional())
                            .writeFloat(s.snapshot().rotational());
                    Types.VAR_INT.writePrimitive(b, s.snapshot().events().size());
                    for (final Event e : s.snapshot().events()) {
                        b.writeByte(e.type()).writeFloat(e.intensity()).writeFloat(e.remaining());
                    }
                    b.writeBoolean(s.command() != null);
                    if (s.command() != null) {
                        b.writeBoolean(s.command().stop())
                                .writeByte(s.command().type())
                                .writeFloat(s.command().intensity())
                                .writeFloat(s.command().duration());
                    }
                }
            };

    private CameraShakeStateCodec() { }

}
