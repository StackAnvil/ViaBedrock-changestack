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

import net.pistonmaster.stackanvil.lighting.ChunkLight;

/** Approximate the classic brightest-corner rule in a Java light packet, never in the propagation cache. */
final class StockBlockLight {

    private StockBlockLight() {
    }

    static byte[] project(final byte[] section) {
        if (section == ChunkLight.FULL) {
            return section;
        }
        byte[] output = section;
        for (int i = 0; i < 4096; i++) {
            final int light = level(section, i);
            if (light == 0 || light == 15) {
                continue;
            }

            // Across two one-step slopes a face samples L, L+1, L+1, L+2. Its maximum
            // exceeds Java's average by one. Keep flat fields and single slopes intact.
            final int x = slope(section, i, light, 1);
            final int z = slope(section, i, light, 16);
            final int y = slope(section, i, light, 256);
            if (x + y + z >= 3 && (x == 2 || y == 2 || z == 2)) {
                if (output == section) {
                    output = section.clone();
                }
                output[i >> 1] += (byte) (1 << ((i & 1) * 4));
            }
        }
        return output;
    }

    // A real brighter neighbor scores two. At a section edge only, a continuing
    // inward descent scores one, so extrapolation alone cannot brighten a peak.
    private static int slope(final byte[] section, final int index, final int light, final int stride) {
        final int axis = index / stride & 15;
        if (axis > 0 && level(section, index - stride) == light + 1
                || axis < 15 && level(section, index + stride) == light + 1) {
            return 2;
        }
        if (axis != 0 && axis != 15 || light < 3) {
            return 0;
        }
        final int inward = axis == 0 ? stride : -stride;
        return level(section, index + inward) == light - 1 && level(section, index + 2 * inward) == light - 2 ? 1 : 0;
    }

    private static int level(final byte[] section, final int index) {
        return section[index >> 1] >> ((index & 1) * 4) & 15;
    }

}
