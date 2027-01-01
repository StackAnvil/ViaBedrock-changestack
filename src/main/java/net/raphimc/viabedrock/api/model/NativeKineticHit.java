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

import java.util.Objects;
import java.util.UUID;

/** A kinetic hit belongs to one attacker lifetime. Bedrock sign-extends the event data to identify the target. */
public record NativeKineticHit(long runtimeId, UUID lifetime, int target) {

    public static final String CHANNEL = "viabedrock:kinetic_hit_v1";
    public static final Type<NativeKineticHit> TYPE = new Type<>(NativeKineticHit.class) {
        @Override
        public NativeKineticHit read(final ByteBuf buffer) {
            if (buffer.readableBytes() > 34 || Types.VAR_INT.readPrimitive(buffer) != 1
                    || Types.VAR_INT.readPrimitive(buffer) != ProtocolConstants.BEDROCK_PROTOCOL_VERSION || buffer.readableBytes() != 28) {
                throw new IllegalArgumentException("Invalid kinetic hit");
            }
            return new NativeKineticHit(buffer.readLong(), Types.UUID.read(buffer), buffer.readInt());
        }

        @Override
        public void write(final ByteBuf buffer, final NativeKineticHit hit) {
            Types.VAR_INT.writePrimitive(buffer, 1);
            Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
            buffer.writeLong(hit.runtimeId);
            Types.UUID.write(buffer, hit.lifetime);
            buffer.writeInt(hit.target);
        }
    };

    public NativeKineticHit {
        Objects.requireNonNull(lifetime);
    }

}
