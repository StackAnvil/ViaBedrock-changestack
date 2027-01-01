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

import net.raphimc.viabedrock.protocol.model.Position3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SoundListenerRangeTest {

    @Test
    void retainsFloatCoordinatesAtTheLocalEmitterBoundary() {
        final Position3f listener = new Position3f(0.0005F, 2, -3);
        final float boundary = listener.x() + 16;
        assertTrue(SoundListenerRange.passes(new Position3f(Math.nextDown(boundary), 2, -3), listener, 1));
        assertFalse(SoundListenerRange.passes(new Position3f(boundary, 2, -3), listener, 1));
        assertFalse(SoundListenerRange.passes(new Position3f(Math.nextUp(boundary), 2, -3), listener, 1));
        assertTrue(SoundListenerRange.passes(new Position3f(boundary, 2, -3), listener, 2));
        assertFalse(SoundListenerRange.passes(new Position3f(Float.NaN, 2, -3), listener, Float.POSITIVE_INFINITY));
    }

}
