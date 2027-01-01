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
package net.raphimc.viabedrock.protocol.util.map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JavaMapPaletteUtilTest {

    @Test
    void convertsBedrockRgbaWirePixelToJavaRed() {
        assertEquals(18, JavaMapPaletteUtil.convertToJavaPalette(new int[]{0xFF0000FF})[0]);
    }

    @Test
    void keepsOpaqueDarkPixelsVisible() {
        final short[] palette = JavaMapPaletteUtil.convertToJavaPalette(new int[]{0x00000000, 0xFF000000});
        assertEquals(0, palette[0]);
        assertTrue(palette[1] >= 4);
    }

    @Test
    void distinguishesPaletteColorsWithNearbyRgbValues() {
        final short[] palette = JavaMapPaletteUtil.convertToJavaPalette(new int[]{0xFF696969, 0xFF6C6C6C});
        assertEquals(15, palette[0]);
        assertEquals(88, palette[1]);
    }

}
