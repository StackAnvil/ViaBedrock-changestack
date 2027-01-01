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

class NativeCookingQueryTest {

    @Test
    void roundTripPreservesOpeningRevisionsAndRawSearchText() {
        final var source = new NativeCookingControl(255, 11, 12, 13, 14, 15, NativeCookingControl.Mode.ACTIVATE);
        for (final String text : new String[]{"", "STONE  ", "é\0猫", "猫".repeat(NativeCookingQuery.MAX_TEXT_LENGTH)}) {
            final var result = new NativeCookingQueryResult(new NativeCookingQuery(source, 27, text), true);
            final var buffer = Unpooled.buffer();
            try {
                NativeCookingQueryResult.TYPE.write(buffer, result);
                assertEquals(result, NativeCookingQueryResult.TYPE.read(buffer));
                assertFalse(buffer.isReadable());
            } finally {
                buffer.release();
            }
        }
    }

    @Test
    void malformedSourceAndTrailingFieldsCannotBecomeAnEdit() {
        final var source = new NativeCookingControl(5, 1, 2, 3, 4, 5, NativeCookingControl.Mode.ACTIVATE);
        assertThrows(IllegalArgumentException.class, () -> new NativeCookingQuery(source, 0, ""));
        assertThrows(IllegalArgumentException.class, () -> new NativeCookingQuery(source, 1, "x".repeat(NativeCookingQuery.MAX_TEXT_LENGTH + 1)));
        final var buffer = Unpooled.buffer();
        try {
            NativeCookingQuery.TYPE.write(buffer, new NativeCookingQuery(source, 1, "stone"));
            buffer.writeByte(0);
            assertThrows(IllegalArgumentException.class, () -> NativeCookingQuery.TYPE.read(buffer));
            buffer.clear().writeByte(65).writeZero(65);
            assertThrows(IllegalArgumentException.class, () -> NativeCookingQuery.TYPE.read(buffer));
            buffer.clear();
            NativeCookingQueryResult.TYPE.write(buffer, new NativeCookingQueryResult(new NativeCookingQuery(source, 1, ""), true));
            buffer.setByte(buffer.writerIndex() - 1, 2);
            assertThrows(IllegalArgumentException.class, () -> NativeCookingQueryResult.TYPE.read(buffer));
        } finally {
            buffer.release();
        }
    }

}
