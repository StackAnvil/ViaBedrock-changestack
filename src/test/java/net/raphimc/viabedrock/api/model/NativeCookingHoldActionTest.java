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

class NativeCookingHoldActionTest {

    @Test
    void completionRetainsItsStartingFrameAndRejectsTrailingOrInvalidWireData() {
        final var source = new NativeCookingControl(5, 7, 8, 9, 10, 11, NativeCookingControl.Mode.ACTIVATE);
        final var start = new NativeCookingHoldAction(source, 30, NativeCookingHoldAction.Phase.START, 0, 12);
        final var complete = new NativeCookingHoldAction(source, 30, NativeCookingHoldAction.Phase.COMPLETE, 3, 13);
        final var buffer = Unpooled.buffer();
        try {
            NativeCookingHoldAction.TYPE.write(buffer, complete);
            assertEquals(complete, NativeCookingHoldAction.TYPE.read(buffer));
            assertTrue(complete.continues(start));
            buffer.clear();
            NativeCookingHoldResult.TYPE.write(buffer, new NativeCookingHoldResult(complete, true));
            assertEquals(new NativeCookingHoldResult(complete, true), NativeCookingHoldResult.TYPE.read(buffer));
            buffer.clear();
            NativeCookingHoldAction.TYPE.write(buffer, complete);
            buffer.writeByte(0);
            assertThrows(IllegalArgumentException.class, () -> NativeCookingHoldAction.TYPE.read(buffer));
            assertThrows(IllegalArgumentException.class, () -> new NativeCookingHoldAction(source, 39,
                    NativeCookingHoldAction.Phase.START, 0, 1));
            assertThrows(IllegalArgumentException.class, () -> new NativeCookingHoldAction(source, 0,
                    NativeCookingHoldAction.Phase.COMPLETE, 0, 1));
            assertFalse(new NativeCookingHoldAction(source, 29, NativeCookingHoldAction.Phase.COMPLETE, 3, 13).continues(start));
        } finally {
            buffer.release();
        }
    }

}
