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
package net.raphimc.viabedrock.protocol.types.array;

import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockArrayTest {

    @Test
    void commandStringsCanBeEmptyButEachNeedsItsOwnLength() {
        final var data = Unpooled.wrappedBuffer(new byte[]{2, 0, 0, 2, 0});
        try {
            assertArrayEquals(new String[]{"", ""}, BedrockTypes.STRING_ARRAY.read(data));
            assertThrows(IllegalArgumentException.class, () -> BedrockTypes.STRING_ARRAY.read(data));
            assertEquals(1, data.readableBytes());
        } finally {
            data.release();
        }
    }

    @Test
    void unsignedExperimentCountCannotWrapToNegativeLength() {
        final var data = Unpooled.buffer().writeIntLE(-1);
        try {
            assertThrows(IllegalArgumentException.class, () -> BedrockTypes.EXPERIMENT_ARRAY.read(data));
        } finally {
            data.release();
        }
    }

}
