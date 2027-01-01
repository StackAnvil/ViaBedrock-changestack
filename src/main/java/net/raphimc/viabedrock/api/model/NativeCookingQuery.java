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
import com.viaversion.viaversion.api.type.types.StringType;
import io.netty.buffer.ByteBuf;
import java.util.Objects;

/** Raw cooking search input belongs to one displayed opening and snapshot. */
public record NativeCookingQuery(NativeCookingControl source, long requestSequence, String text) {

    public static final String CHANNEL = "viabedrock:native_cooking_query_v1";
    public static final int MAX_TEXT_LENGTH = 8192;
    static final int MAX_ENCODED_BYTES = MAX_TEXT_LENGTH * 3 + 80;
    private static final StringType TEXT = new StringType(MAX_TEXT_LENGTH);
    public static final Type<NativeCookingQuery> TYPE = new Type<>(NativeCookingQuery.class) {
        @Override
        public NativeCookingQuery read(final ByteBuf buffer) {
            if (buffer.readableBytes() > MAX_ENCODED_BYTES) {
                throw new IllegalArgumentException("Invalid native cooking query length");
            }
            final int sourceLength = buffer.readUnsignedByte();
            if (sourceLength == 0 || sourceLength > 64 || sourceLength > buffer.readableBytes()) {
                throw new IllegalArgumentException("Invalid native cooking query source");
            }
            final var query = new NativeCookingQuery(NativeCookingControl.TYPE.read(buffer.readSlice(sourceLength)),
                    Types.VAR_LONG.readPrimitive(buffer), TEXT.read(buffer));
            if (buffer.isReadable()) {
                throw new IllegalArgumentException("Trailing native cooking query fields");
            }
            return query;
        }

        @Override
        public void write(final ByteBuf buffer, final NativeCookingQuery query) {
            final int lengthIndex = buffer.writerIndex();
            buffer.writeByte(0);
            NativeCookingControl.TYPE.write(buffer, query.source);
            buffer.setByte(lengthIndex, buffer.writerIndex() - lengthIndex - 1);
            Types.VAR_LONG.writePrimitive(buffer, query.requestSequence);
            TEXT.write(buffer, query.text);
        }
    };

    public NativeCookingQuery {
        Objects.requireNonNull(source);
        Objects.requireNonNull(text);
        if (source.mode() != NativeCookingControl.Mode.ACTIVATE || requestSequence <= 0 || text.length() > MAX_TEXT_LENGTH) {
            throw new IllegalArgumentException("Invalid native cooking query");
        }
    }

    public static NativeCookingQuery forMessage(final NativeCookingMessage message, final long requestSequence, final String text) {
        return new NativeCookingQuery(NativeCookingControl.forMessage(message, NativeCookingControl.Mode.ACTIVATE), requestSequence, text);
    }

}
