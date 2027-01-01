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
package net.raphimc.viabedrock.protocol.storage;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

final class StockBlockLightTest {

    @Test
    void aPointLightRecoversTheBrightestCornerWithoutFeedingLightBackIntoTheCache() {
        final byte[] section = new byte[2048];
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                final int light = Math.max(0, 14 - Math.abs(x - 4) - Math.abs(z - 4));
                section[z * 8 + x / 2] |= (byte) (light << ((x & 1) * 4));
            }
        }
        final byte[] original = section.clone();
        final byte[] projected = StockBlockLight.project(section);
        assertArrayEquals(original, section);
        assertEquals(14, projected[4 * 8 + 2] & 15);
        assertEquals(0x9A, projected[7 * 8 + 3] & 255);
        assertEquals(0xBA, projected[5 * 8] & 255);
        assertEquals(0, projected[15 * 8 + 7]);
    }

    @Test
    void uniformFloorsAndSingleAxisLightDoNotGainBrightness() {
        final byte[] section = new byte[2048];
        for (int y = 0; y < 16; y++) {
            Arrays.fill(section, y * 128, (y + 1) * 128, (byte) (y * 17));
        }
        assertSame(section, StockBlockLight.project(section));
    }

}
