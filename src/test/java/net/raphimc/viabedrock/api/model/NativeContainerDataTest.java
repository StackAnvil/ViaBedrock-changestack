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

import io.netty.buffer.Unpooled;
import java.util.List;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class NativeContainerDataTest {

    @Test
    void retainsFullCounterBitsAndRejectsTruncationAndUnrelatedDataShapes() {
        final var value = new NativeContainerData(255, Long.MAX_VALUE, ContainerUi.Kind.BREWING_STAND,
                List.of(Integer.MIN_VALUE, 65536, Integer.MAX_VALUE));
        final var buffer = Unpooled.buffer();
        try {
            NativeContainerData.TYPE.write(buffer, value);
            for (int length = 0; length < buffer.readableBytes(); length++) {
                final var truncated = buffer.copy(0, length);
                try {
                    assertThrows(RuntimeException.class, () -> NativeContainerData.TYPE.read(truncated));
                } finally {
                    truncated.release();
                }
            }
            assertEquals(value, NativeContainerData.TYPE.read(buffer));
            assertFalse(buffer.isReadable());
            buffer.readerIndex(0);
            buffer.writeByte(0);
            assertThrows(IllegalArgumentException.class, () -> NativeContainerData.TYPE.read(buffer));
            assertThrows(IllegalArgumentException.class, () -> new NativeContainerData(7, 1,
                    ContainerUi.Kind.CHEST_3_ROWS, List.of()));
            assertThrows(IllegalArgumentException.class, () -> new NativeContainerData(7, 1,
                    ContainerUi.Kind.BREWING_STAND, List.of(0, 0)));
        } finally {
            buffer.release();
        }
    }

}
