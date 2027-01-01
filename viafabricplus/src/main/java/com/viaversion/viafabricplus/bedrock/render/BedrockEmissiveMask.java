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
package com.viaversion.viafabricplus.bedrock.render;

/** Native inverse-alpha emission split into an opaque lit surface and additive radiance. */
final class BedrockEmissiveMask {

    private BedrockEmissiveMask() {
    }

    static int lit(final int argb) {
        return argb == 0 ? 0 : 0xFF000000 | weight(argb, argb >>> 24);
    }

    static int emission(final int argb) {
        final int rgb = weight(argb, 255 - (argb >>> 24));
        return rgb == 0 ? 0 : 0xFF000000 | rgb;
    }

    private static int weight(final int argb, final int alpha) {
        final int r = ((argb >>> 16 & 255) * alpha + 127) / 255;
        final int g = ((argb >>> 8 & 255) * alpha + 127) / 255;
        final int b = ((argb & 255) * alpha + 127) / 255;
        return r << 16 | g << 8 | b;
    }

}
