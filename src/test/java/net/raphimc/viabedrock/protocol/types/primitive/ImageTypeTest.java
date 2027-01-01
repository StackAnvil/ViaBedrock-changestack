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
package net.raphimc.viabedrock.protocol.types.primitive;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ImageTypeTest {

    @Test
    void distinguishesEmptyImagesFromMissingPixelsAndOutOfRangeDimensions() {
        final ByteBuf buffer = Unpooled.buffer();
        try {
            BedrockTypes.IMAGE.write(buffer, null);
            assertNull(BedrockTypes.IMAGE.read(buffer));
            buffer.clear().writeIntLE(64).writeIntLE(64).writeByte(0);
            assertThrows(IllegalArgumentException.class, () -> BedrockTypes.IMAGE.read(buffer));
            buffer.clear().writeIntLE(4097).writeIntLE(1);
            BedrockTypes.BYTE_ARRAY.write(buffer, new byte[4097 * 4]);
            assertThrows(IllegalArgumentException.class, () -> BedrockTypes.IMAGE.read(buffer));
        } finally {
            buffer.release();
        }
    }

    @Test
    void rejectsOverflowedDimensionsAndTruncatedPixelDataBeforeImageAllocation() {
        final ByteBuf buffer = Unpooled.buffer();
        try {
            buffer.writeIntLE(0x40000001).writeIntLE(1);
            BedrockTypes.BYTE_ARRAY.write(buffer, new byte[4]);
            assertThrows(IllegalArgumentException.class, () -> BedrockTypes.IMAGE.read(buffer));
            buffer.clear();
            buffer.writeIntLE(64).writeIntLE(64);
            BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(buffer, Integer.MAX_VALUE);
            assertThrows(IllegalArgumentException.class, () -> BedrockTypes.IMAGE.read(buffer));
        } finally {
            buffer.release();
        }
    }

}
