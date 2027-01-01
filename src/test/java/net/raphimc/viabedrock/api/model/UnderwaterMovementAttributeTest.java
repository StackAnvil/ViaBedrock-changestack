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
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UnderwaterMovementAttributeTest {

    @Test
    void preservesAuthoritativeZeroAndFloatBoundariesAcrossTransport() {
        for (int entityId : new int[]{0, 1, Integer.MAX_VALUE}) {
            for (float speed : new float[]{0F, Float.MIN_VALUE, 0.02F, 0.15F, Float.MAX_VALUE}) {
                final var buffer = Unpooled.buffer();
                try {
                    final UnderwaterMovementAttribute attribute = new UnderwaterMovementAttribute(entityId, speed);
                    UnderwaterMovementAttribute.TYPE.write(buffer, attribute);
                    assertEquals(attribute, UnderwaterMovementAttribute.TYPE.read(buffer));
                    assertFalse(buffer.isReadable());
                } finally {
                    buffer.release();
                }
            }
        }
        for (float invalid : new float[]{-1F, Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> new UnderwaterMovementAttribute(1, invalid));
        }
    }

}
