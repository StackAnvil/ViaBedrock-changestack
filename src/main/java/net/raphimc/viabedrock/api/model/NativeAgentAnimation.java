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

/** One agent cue, scoped to the current actor even when a server reuses its runtime ID. */
public record NativeAgentAnimation(long runtimeId, UUID lifetime, boolean shrug, int swingTicks) {

    public static final String CHANNEL = "viabedrock:agent_animation_v1";
    public static final Type<NativeAgentAnimation> TYPE = new Type<>(NativeAgentAnimation.class) {
        @Override
        public NativeAgentAnimation read(final ByteBuf buffer) {
            if (buffer.readableBytes() > 35 || Types.VAR_INT.readPrimitive(buffer) != 1
                    || Types.VAR_INT.readPrimitive(buffer) != ProtocolConstants.BEDROCK_PROTOCOL_VERSION || buffer.readableBytes() != 29) {
                throw new IllegalArgumentException("Invalid agent animation");
            }
            final long id = buffer.readLong();
            final UUID lifetime = Types.UUID.read(buffer);
            final int cue = buffer.readUnsignedByte();
            if (cue > 1) {
                throw new IllegalArgumentException("Unknown agent animation");
            }
            return new NativeAgentAnimation(id, lifetime, cue == 1, buffer.readInt());
        }

        @Override
        public void write(final ByteBuf buffer, final NativeAgentAnimation cue) {
            Types.VAR_INT.writePrimitive(buffer, 1);
            Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
            buffer.writeLong(cue.runtimeId);
            Types.UUID.write(buffer, cue.lifetime);
            buffer.writeBoolean(cue.shrug);
            buffer.writeInt(cue.swingTicks);
        }
    };

    public NativeAgentAnimation {
        Objects.requireNonNull(lifetime);
        if (swingTicks < 0) {
            throw new IllegalArgumentException("Negative agent swing duration");
        }
    }

    public int duration() {
        return this.shrug ? 30 : this.swingTicks;
    }

}
