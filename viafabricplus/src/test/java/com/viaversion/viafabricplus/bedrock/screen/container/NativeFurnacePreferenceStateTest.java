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

import net.raphimc.viabedrock.protocol.model.FurnaceOptions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NativeFurnacePreferenceStateTest {

    @Test
    void oldReceiversAndDisconnectsCannotOverwriteTheNewConnectionsIndependentFamilies() {
        final var state = new NativeFurnacePreferenceState<Object>();
        final var old = new Object();
        final var current = new Object();
        final var furnace = new FurnaceOptions(1, 4, true, 2);
        final var smoker = new FurnaceOptions(3, 1, false, 1);
        state.begin(old);
        state.accept(old, furnace);
        final long before = state.revision(old);
        state.accept(old, furnace);
        assertEquals(before, state.revision(old));
        state.accept(old, smoker);
        assertTrue(state.revision(old) > before);
        assertEquals(furnace, state.options(old, 1));
        assertEquals(smoker, state.options(old, 3));
        state.begin(current);
        state.accept(old, furnace);
        state.clear(old);
        assertNull(state.options(current, 1));
        assertEquals(-1, state.revision(old));
        state.accept(current, smoker);
        state.accept(null, furnace);
        assertEquals(smoker, state.options(current, 3));
        state.accept(current, new FurnaceOptions(3, Integer.MIN_VALUE, true, Integer.MAX_VALUE));
        assertEquals(Integer.MIN_VALUE, state.options(current, 3).leftTab());
        state.clear(current);
        state.accept(current, smoker);
        assertNull(state.options(current, 3));
        assertEquals(-1, state.revision(current));
    }

}
