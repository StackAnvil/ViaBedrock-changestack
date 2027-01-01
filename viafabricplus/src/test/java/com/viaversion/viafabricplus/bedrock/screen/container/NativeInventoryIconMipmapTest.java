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
package com.viaversion.viafabricplus.bedrock.screen.container;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.client.resources.model.cuboid.ItemTransform;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.junit.jupiter.api.Test;

class NativeInventoryIconMipmapTest {

    /** Java's GUI transform for block models. */
    private static final ItemTransform GUI_BLOCK = new ItemTransform(new Vector3f(30, 225, 0), new Vector3f(), new Vector3f(.625F));
    private static final Vector3fc[] TOP = {new Vector3f(0, 1, 0), new Vector3f(0, 1, 1), new Vector3f(1, 1, 1)};
    private static final float[][] TOP_TEXELS = {{0, 0}, {0, 16}, {16, 16}};
    private static final Vector3fc[] SOUTH = {new Vector3f(0, 1, 1), new Vector3f(0, 0, 1), new Vector3f(1, 0, 1)};
    private static final float[][] SIDE_TEXELS = {{0, 0}, {0, 16}, {16, 16}};
    private static final int TRANSPARENT_LEAF = 0x00173F03;
    private static final int LEAF = 0xFF2E6A0B;

    @Test
    void blockTopReadsMipLevelOneAtTheNativeUiScaleOf1280x694() {
        assertEquals(1, level(TOP, TOP_TEXELS, 2));
    }

    @Test
    void blockTopReadsFullResolutionAtTheNativeUiScaleOf2560x1440() {
        assertEquals(0, level(TOP, TOP_TEXELS, 5));
    }

    @Test
    void blockSidesKeepFullResolutionAtTheNativeUiScaleOf1280x694() {
        assertEquals(0, level(SOUTH, SIDE_TEXELS, 2));
    }

    @Test
    void leafMipLevelOneBlendsOverTheSlotInQuarterAlphaSteps() {
        // One 2 x 2 block per opaque texel count, as in the binary alpha of a leaf texture.
        final int t = TRANSPARENT_LEAF;
        final int l = LEAF;
        final int[] leaf = {
            t, t, l, t, l, l, l, l,
            t, t, t, t, t, t, t, l
        };
        final int[] mip = NativeInventoryIconMipmap.downsample(leaf, 8, 2, 1);
        assertArrayEquals(new int[]{0, 64, 128, 191}, alphas(mip));
        // The stored color of transparent texels mixes in, as in a plain box filter: 0x17 and 0x2E average to 0x1D.
        assertEquals(0x1D, mip[1] >>> 16 & 0xFF);
        assertEquals(LEAF, NativeInventoryIconMipmap.downsample(new int[]{l, l, l, l}, 2, 2, 1)[0]);
    }

    @Test
    void opaqueTextureKeepsItsAverageColorAtFullAlpha() {
        final int[] stone = {0xFF7F7F7F, 0xFF6A6A6A, 0xFF747474, 0xFF888888};
        assertEquals(0xFF797979, NativeInventoryIconMipmap.downsample(stone, 2, 2, 1)[0]);
    }

    private static int level(final Vector3fc[] positions, final float[][] texels, final int scale) {
        final Matrix4f toPixels = NativeInventoryIconMipmap.toPixels(GUI_BLOCK, new Matrix4f(), scale);
        return NativeInventoryIconMipmap.level(NativeInventoryIconMipmap.lod(toPixels, positions, texels), 4);
    }

    private static int[] alphas(final int[] pixels) {
        final int[] alphas = new int[pixels.length];
        for (int i = 0; i < pixels.length; i++) {
            alphas[i] = pixels[i] >>> 24;
        }
        return alphas;
    }

}
