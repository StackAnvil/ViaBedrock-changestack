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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SneakingInputStateTest {

    @Test
    void consumesTheScalarBeforeProducingItFromThePreviousPosture() {
        final var state = new SneakingInputState();
        final var sneaking = new PlayerPosture(false, false, true);
        assertEquals(0.3F, state.advance(PlayerPosture.STANDING, 3));
        assertEquals(0.3F, state.advance(sneaking, 3));
        assertEquals(0.75F, state.advance(sneaking, 3));
        assertEquals(0.75F, state.advance(PlayerPosture.STANDING, 3));
        assertEquals(0.3F, state.advance(PlayerPosture.STANDING, 3));
        assertEquals(0.3F, state.advance(sneaking, 1));
        assertEquals(0.75F, state.advance(sneaking, 1));
        assertEquals(0.75F, state.advance(sneaking, 0));
        assertEquals(0.3F, state.advance(sneaking, 2));
        assertEquals(0.6F, state.advance(sneaking, 2));
        assertEquals(0.6F, state.advance(new PlayerPosture(false, true, false), 2));
        assertEquals(0.6F, state.advance(PlayerPosture.STANDING, 2));
    }

}
