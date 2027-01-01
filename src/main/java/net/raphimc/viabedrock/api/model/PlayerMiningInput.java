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

import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;

/** Held target admission and successful one-hit survival breaks. */
public record PlayerMiningInput(boolean continuing, boolean instantBreak, boolean holdingFrame) {

    public static final String CHANNEL = "viabedrock:mining_input";
    public static final Type<PlayerMiningInput> TYPE = new Type<>(PlayerMiningInput.class) {
        @Override
        public PlayerMiningInput read(final ByteBuf buffer) {
            if (Types.VAR_INT.readPrimitive(buffer) != 1
                    || Types.VAR_INT.readPrimitive(buffer) != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) {
                throw new IllegalArgumentException("Unsupported mining input");
            }
            // Keep the original false/true encodings for release and held attack.
            final int flags = buffer.readUnsignedByte();
            return new PlayerMiningInput((flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0);
        }

        @Override
        public void write(final ByteBuf buffer, final PlayerMiningInput value) {
            Types.VAR_INT.writePrimitive(buffer, 1);
            Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
            buffer.writeByte((value.continuing() ? 1 : 0) | (value.instantBreak() ? 2 : 0) | (value.holdingFrame() ? 4 : 0));
        }
    };

    public PlayerMiningInput(final boolean continuing, final boolean instantBreak) {
        this(continuing, instantBreak, false);
    }

    public PlayerMiningInput(final boolean continuing) {
        this(continuing, false);
    }

    /** Progress belongs to the matching Java cancellation in this input frame. */
    public record Progress(BlockPosition position, int percent) {
        public static final String CHANNEL = "viabedrock:mining_progress";
        public static final Type<Progress> TYPE = new Type<>(Progress.class) {
            @Override
            public Progress read(final ByteBuf buffer) {
                return new Progress(Types.BLOCK_POSITION1_14.read(buffer), buffer.readUnsignedByte());
            }

            @Override
            public void write(final ByteBuf buffer, final Progress value) {
                Types.BLOCK_POSITION1_14.write(buffer, value.position);
                buffer.writeByte(value.percent);
            }
        };

        public Progress {
            if (percent < 0 || percent > 100) {
                throw new IllegalArgumentException("Invalid mining percentage");
            }
        }
    }

}
