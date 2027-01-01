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

class NativeFormMessageTest {

    @Test
    void retainsUnsignedFormIdentityAndUnicodeSceneWithoutTrailingBytes() {
        final var buffer = Unpooled.buffer();
        try {
            final var message = new NativeFormMessage(3, -1, "{\"caption\":\"é 😀 §a\"}");
            NativeFormMessage.TYPE.write(buffer, message);
            assertEquals(message, NativeFormMessage.TYPE.read(buffer));
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void rejectsUnsupportedProtocolTruncationAndOversizedUnicodePayloads() {
        final var buffer = Unpooled.buffer();
        try {
            NativeFormMessage.TYPE.write(buffer, new NativeFormMessage(3, 7, "{}"));
            final byte[] bytes = new byte[buffer.readableBytes()];
            buffer.getBytes(0, bytes);
            buffer.setByte(0, 2);
            assertThrows(IllegalArgumentException.class, () -> NativeFormMessage.TYPE.read(buffer));
            buffer.clear().writeBytes(bytes).setByte(1, 0);
            assertThrows(IllegalArgumentException.class, () -> NativeFormMessage.TYPE.read(buffer));
            buffer.clear().writeBytes(bytes).writeByte(0);
            assertThrows(IllegalArgumentException.class, () -> NativeFormMessage.TYPE.read(buffer));
            buffer.clear().writeBytes(bytes).writerIndex(bytes.length - 1);
            assertThrows(IllegalArgumentException.class, () -> NativeFormMessage.TYPE.read(buffer));
            buffer.clear();
            assertThrows(IllegalArgumentException.class, () -> NativeFormMessage.TYPE.write(buffer,
                    new NativeFormMessage(3, 1, "é".repeat(NativeFormMessage.MAX_PAYLOAD_BYTES / 2 + 1))));
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

}
