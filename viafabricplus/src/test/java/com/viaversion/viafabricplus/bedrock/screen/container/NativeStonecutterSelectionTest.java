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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NativeStonecutterSelectionTest {

    @Test
    void newInputSelectsTheFirstRecipeLikeNative() {
        // Native 1.26.60.5 showed stone's first recipe result and sent StonecutterSetRecipe index 0 after the stone was placed.
        assertEquals(0, NativeStonecutterSelection.button(-1, 11));
    }

    @Test
    void chosenRecipeAndEmptyInputSendNothing() {
        assertEquals(-1, NativeStonecutterSelection.button(4, 11));
        assertEquals(-1, NativeStonecutterSelection.button(-1, 0));
    }

}
