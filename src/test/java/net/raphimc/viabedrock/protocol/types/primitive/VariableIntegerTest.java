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

import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class VariableIntegerTest {

    @Test
    void aContinuedFifthByteLeavesTheNextFieldUnread() {
        final var input = Unpooled.wrappedBuffer(new byte[]{-128, -128, -128, -128, -128, 14});
        try {
            assertThrows(IllegalArgumentException.class, () -> BedrockTypes.VAR_INT.readPrimitive(input));
            assertEquals(7, BedrockTypes.VAR_INT.readPrimitive(input));
        } finally {
            input.release();
        }
    }

    @Test
    void aContinuedTenthByteCannotWrapAnActorId() {
        final var input = Unpooled.buffer();
        try {
            for (int i = 0; i < 10; i++) {
                input.writeByte(0x80);
            }
            input.writeByte(1);
            assertThrows(IllegalArgumentException.class, () -> BedrockTypes.UNSIGNED_VAR_LONG.readPrimitive(input));
            assertEquals(1, input.readUnsignedByte());
        } finally {
            input.release();
        }
    }

    @Test
    void fullWidthSignedAndUnsignedValuesLeaveTheNextFieldIntact() {
        final var input = Unpooled.buffer();
        try {
            BedrockTypes.VAR_INT.writePrimitive(input, Integer.MIN_VALUE);
            BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(input, -1);
            BedrockTypes.VAR_LONG.writePrimitive(input, Long.MIN_VALUE);
            BedrockTypes.UNSIGNED_VAR_LONG.writePrimitive(input, -1L);
            input.writeByte(23);
            assertEquals(Integer.MIN_VALUE, BedrockTypes.VAR_INT.readPrimitive(input));
            assertEquals(-1, BedrockTypes.UNSIGNED_VAR_INT.readPrimitive(input));
            assertEquals(Long.MIN_VALUE, BedrockTypes.VAR_LONG.readPrimitive(input));
            assertEquals(-1L, BedrockTypes.UNSIGNED_VAR_LONG.readPrimitive(input));
            assertEquals(23, input.readUnsignedByte());
        } finally {
            input.release();
        }
    }

}
