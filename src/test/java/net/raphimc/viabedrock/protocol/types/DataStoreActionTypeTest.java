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
package net.raphimc.viabedrock.protocol.types;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.HexFormat;
import java.util.List;
import net.raphimc.viabedrock.protocol.model.DataStoreAction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DataStoreActionTypeTest {

    @Test
    void decodesMixedActionsWithTheCounterOnEitherSideOfTheValue() {
        final ByteBuf input = Unpooled.wrappedBuffer(HexFormat.of().parseHex(
                "03" + "0101610200000002024869" + "000162000000000000001640feffffff" + "020163"));
        try {
            assertEquals(List.of(new DataStoreAction.Change("a", 2, "Hi"),
                    new DataStoreAction.Update("b", 5.5D, 0xFFFFFFFEL), new DataStoreAction.Removal("c")),
                    List.of(BedrockTypes.DATA_STORE_ACTION_ARRAY.read(input)));
            assertFalse(input.isReadable());
        } finally {
            input.release();
        }
    }

    @Test
    void rejectsUnknownTagsOversizedBatchesAndIncompleteScalars() {
        for (final String hex : List.of("0103", "0100016103", "f503", "01000161020461", "010001610101ffffffff")) {
            final ByteBuf input = Unpooled.wrappedBuffer(HexFormat.of().parseHex(hex));
            try {
                assertThrows(DecoderException.class, () -> BedrockTypes.DATA_STORE_ACTION_ARRAY.read(input));
            } finally {
                input.release();
            }
        }
    }

    @Test
    void sendsOnlyTheNameScalarAndCounterForClientEdits() {
        final ByteBuf output = Unpooled.buffer();
        try {
            BedrockTypes.DATA_STORE_UPDATE.write(output, new DataStoreAction.Update("s", true, 3));
            final byte[] bytes = new byte[output.readableBytes()];
            output.readBytes(bytes);
            assertEquals("0173010103000000", HexFormat.of().formatHex(bytes));
        } finally {
            output.release();
        }
    }

}
