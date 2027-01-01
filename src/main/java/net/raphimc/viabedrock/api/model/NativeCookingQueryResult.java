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

/** An acknowledgment retires only the exact edit, independently of later text and snapshots. */
public record NativeCookingQueryResult(NativeCookingQuery query, boolean accepted) {

    public static final String CHANNEL = "viabedrock:native_cooking_query_result_v1";
    public static final Type<NativeCookingQueryResult> TYPE = new Type<>(NativeCookingQueryResult.class) {
        @Override
        public NativeCookingQueryResult read(final ByteBuf buffer) {
            if (buffer.readableBytes() < 2 || buffer.readableBytes() > NativeCookingQuery.MAX_ENCODED_BYTES + 1) {
                throw new IllegalArgumentException("Invalid native cooking query result length");
            }
            final var query = NativeCookingQuery.TYPE.read(buffer.readSlice(buffer.readableBytes() - 1));
            final int accepted = buffer.readUnsignedByte();
            if (accepted > 1) {
                throw new IllegalArgumentException("Invalid native cooking query result flag");
            }
            return new NativeCookingQueryResult(query, accepted == 1);
        }

        @Override
        public void write(final ByteBuf buffer, final NativeCookingQueryResult result) {
            NativeCookingQuery.TYPE.write(buffer, result.query);
            buffer.writeBoolean(result.accepted);
        }
    };

    public NativeCookingQueryResult {
        Objects.requireNonNull(query);
    }

}
