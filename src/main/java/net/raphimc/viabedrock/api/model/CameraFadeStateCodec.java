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

import net.pistonmaster.stackanvil.camera.CameraFadeState;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.pistonmaster.stackanvil.camera.CameraFadeState.Point;

public final class CameraFadeStateCodec {

    public static final Type<CameraFadeState> TYPE = new Type<>(CameraFadeState.class) {
        @Override
        public CameraFadeState read(final ByteBuf b) {
            if (Types.VAR_INT.readPrimitive(b) != 1) {
                throw new IllegalArgumentException("Unsupported camera fade payload version");
            }
            final float red = b.readFloat();
            final float green = b.readFloat();
            final float blue = b.readFloat();
            final float elapsed = b.readFloat();
            final int count = Types.VAR_INT.readPrimitive(b);
            if (count < 0 || count > 64) {
                throw new IllegalArgumentException("Invalid camera fade point count");
            }
            final List<Point> points = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                points.add(new Point(b.readFloat(), b.readFloat()));
            }
            final CameraFadeState state = new CameraFadeState(red, green, blue, elapsed, points);
            if (b.isReadable()) {
                throw new IllegalArgumentException("Unexpected camera fade payload fields");
            }
            return state;
        }

        @Override
        public void write(final ByteBuf b, final CameraFadeState state) {
            Types.VAR_INT.writePrimitive(b, 1);
            b.writeFloat(state.red()).writeFloat(state.green()).writeFloat(state.blue()).writeFloat(state.elapsed());
            Types.VAR_INT.writePrimitive(b, state.points().size());
            for (final Point point : state.points()) {
                b.writeFloat(point.time()).writeFloat(point.alpha());
            }
        }
    };

    private CameraFadeStateCodec() { }

}
