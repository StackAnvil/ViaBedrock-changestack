/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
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
