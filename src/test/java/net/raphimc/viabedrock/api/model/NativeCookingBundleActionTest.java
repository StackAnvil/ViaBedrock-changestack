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

class NativeCookingBundleActionTest {

    @Test
    void cookingBundleRoundTripRetainsItsFullSourceCellAndResultSound() {
        final var action = new NativeCookingBundleAction(new NativeCookingControl(5, 7, 11, 12, 13, 14,
                NativeCookingControl.Mode.ACTIVATE), "furnace_ingredient_items", 0, NativeBundleAction.Kind.SECONDARY, 2, 65, 17);
        final var buffer = Unpooled.buffer();
        try {
            NativeCookingBundleAction.TYPE.write(buffer, action);
            assertEquals(action, NativeCookingBundleAction.TYPE.read(buffer));
            buffer.clear();
            final var result = NativeCookingBundleResult.reply(action, true, false);
            NativeCookingBundleResult.TYPE.write(buffer, result);
            assertEquals(result, NativeCookingBundleResult.TYPE.read(buffer));
            assertEquals(NativeBundleResult.Sound.REMOVE_ONE, result.sound());
            buffer.clear();
            NativeCookingBundleAction.TYPE.write(buffer, action);
            buffer.writeByte(0);
            assertThrows(IllegalArgumentException.class, () -> NativeCookingBundleAction.TYPE.read(buffer));
            assertThrows(IllegalArgumentException.class, () -> new NativeCookingBundleResult(action, true, false, NativeBundleResult.Sound.INSERT));
            assertThrows(IllegalArgumentException.class, () -> new NativeCookingBundleResult(action, false, true, NativeBundleResult.Sound.REMOVE_ONE));
        } finally {
            buffer.release();
        }
    }

}
