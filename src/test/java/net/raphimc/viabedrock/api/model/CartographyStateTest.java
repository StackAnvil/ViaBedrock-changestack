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

final class CartographyStateTest {

    @Test
    void preservesWindowAndEditAcknowledgementsAcrossWireRoundTrip() {
        final var buffer = Unpooled.buffer();
        try {
            final var state = new CartographyState(-1, 7, "clone", "Area 🌍");
            CartographyState.TYPE.write(buffer, state);
            assertEquals(state, CartographyState.TYPE.read(buffer));
            assertFalse(buffer.isReadable());
        } finally {
            buffer.release();
        }
    }

    @Test
    void rejectsUnsupportedVersionsAndUnboundedState() {
        final var buffer = Unpooled.buffer();
        try {
            buffer.writeByte(2);
            assertThrows(IllegalArgumentException.class, () -> CartographyState.TYPE.read(buffer));
        } finally {
            buffer.release();
        }
        assertThrows(IllegalArgumentException.class, () -> new CartographyState(256, 0, "empty", ""));
        assertThrows(IllegalArgumentException.class, () -> new CartographyState(1, -1, "empty", ""));
        assertThrows(IllegalArgumentException.class, () -> new CartographyState(1, 0, "empty", "x".repeat(513)));
    }

}
