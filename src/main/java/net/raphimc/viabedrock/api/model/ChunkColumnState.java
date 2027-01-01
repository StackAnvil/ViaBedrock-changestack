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

/**
 * A Bedrock LevelChunk column that the core loaded or unloaded. Java receives the column only after every requested
 * subchunk, but a native client resumes a far-teleport hold as soon as the column itself is loaded.
 */
public record ChunkColumnState(int chunkX, int chunkZ, boolean loaded) {

    public static final String CHANNEL = "viabedrock:chunk_column_v1";
    public static final Type<ChunkColumnState> TYPE = new Type<>(ChunkColumnState.class) {
        @Override
        public ChunkColumnState read(final ByteBuf buffer) {
            if (Types.VAR_INT.readPrimitive(buffer) != 1
                    || Types.VAR_INT.readPrimitive(buffer) != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) {
                throw new IllegalArgumentException("Unsupported chunk column state");
            }
            final ChunkColumnState state = new ChunkColumnState(Types.VAR_INT.readPrimitive(buffer),
                    Types.VAR_INT.readPrimitive(buffer), buffer.readBoolean());
            if (buffer.isReadable()) {
                throw new IllegalArgumentException("Unexpected chunk column state fields");
            }
            return state;
        }

        @Override
        public void write(final ByteBuf buffer, final ChunkColumnState value) {
            Types.VAR_INT.writePrimitive(buffer, 1);
            Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
            Types.VAR_INT.writePrimitive(buffer, value.chunkX);
            Types.VAR_INT.writePrimitive(buffer, value.chunkZ);
            buffer.writeBoolean(value.loaded);
        }
    };

}
