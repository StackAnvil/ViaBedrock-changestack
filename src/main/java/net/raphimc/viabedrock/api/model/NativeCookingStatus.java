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
import io.netty.buffer.ByteBuf;
import java.util.Objects;

/** Echo the full control identity so delayed acknowledgments cannot activate a refreshed screen. */
public record NativeCookingStatus(NativeCookingControl control, boolean accepted) {

    public static final String CHANNEL = "viabedrock:native_cooking_status";
    public static final Type<NativeCookingStatus> TYPE = new Type<>(NativeCookingStatus.class) {
        @Override
        public NativeCookingStatus read(final ByteBuf buffer) {
            if (buffer.readableBytes() < 2 || buffer.readableBytes() > 64) {
                throw new IllegalArgumentException("Invalid native cooking status length");
            }
            final var control = NativeCookingControl.TYPE.read(buffer.readSlice(buffer.readableBytes() - 1));
            final int accepted = buffer.readUnsignedByte();
            if (accepted > 1) {
                throw new IllegalArgumentException("Invalid native cooking status acceptance");
            }
            return new NativeCookingStatus(control, accepted == 1);
        }

        @Override
        public void write(final ByteBuf buffer, final NativeCookingStatus status) {
            NativeCookingControl.TYPE.write(buffer, status.control);
            buffer.writeBoolean(status.accepted);
        }
    };

    public NativeCookingStatus {
        Objects.requireNonNull(control);
    }

}
