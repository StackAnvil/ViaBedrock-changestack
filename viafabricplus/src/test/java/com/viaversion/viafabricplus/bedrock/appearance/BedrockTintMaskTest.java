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
package com.viaversion.viafabricplus.bedrock.appearance;

import static org.junit.jupiter.api.Assertions.*;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

final class BedrockTintMaskTest {

    @Test
    void preservesTintMaskChannelsAndFileColumnsAtEitherRowOrigin() throws Exception {
        final int[] colors = {0x00FF0000, 0x0000FF00, 0x000000FF, 0xFF000000};
        for (final int descriptor : new int[] {8, 0x28, 0x18, 0x38}) {
            final ByteBuffer bytes = ByteBuffer.allocate(18 + 16).order(ByteOrder.LITTLE_ENDIAN);
            bytes.put(2, (byte) 2);
            bytes.putShort(12, (short) 2);
            bytes.putShort(14, (short) 2);
            bytes.put(16, (byte) 32);
            bytes.put(17, (byte) descriptor);
            bytes.position(18);
            for (final int color : colors) {
                bytes.putInt(color);
            }
            final var image = BedrockPersonaSources.tga(bytes.array());
            final int[] expected = descriptor == 8 || descriptor == 0x18
                    ? new int[] {colors[2], colors[3], colors[0], colors[1]}
                    : colors;
            assertArrayEquals(expected, image.getRGB(0, 0, 2, 2, null, 0, 2));
            assertThrows(
                    IOException.class,
                    () -> BedrockPersonaSources.tga(Arrays.copyOf(bytes.array(), 25)));
        }
    }

    @Test
    void decodesCompressedMapsAndRejectsTruncatedOrOversizedRuns() throws Exception {
        final ByteBuffer bytes =
                ByteBuffer.allocate(18 + 1 + 8 + 1 + 4).order(ByteOrder.LITTLE_ENDIAN);
        bytes.put(2, (byte) 10);
        bytes.putShort(12, (short) 2);
        bytes.putShort(14, (short) 2);
        bytes.put(16, (byte) 32);
        bytes.put(17, (byte) 0x28);
        bytes.position(18);
        bytes.put((byte) 1).putInt(0x00FF0000).putInt(0x0000FF00);
        bytes.put((byte) 0x81).putInt(0xFF7F8100);
        final var image = BedrockPersonaSources.tga(bytes.array());
        assertEquals(0x00FF0000, image.getRGB(0, 0));
        assertEquals(0x0000FF00, image.getRGB(1, 0));
        assertEquals(0xFF7F8100, image.getRGB(0, 1));
        assertEquals(0xFF7F8100, image.getRGB(1, 1));
        assertThrows(
                IOException.class,
                () ->
                        BedrockPersonaSources.tga(
                                Arrays.copyOf(bytes.array(), bytes.capacity() - 1)));
        bytes.put(27, (byte) 0x82);
        assertThrows(IOException.class, () -> BedrockPersonaSources.tga(bytes.array()));
    }

}
