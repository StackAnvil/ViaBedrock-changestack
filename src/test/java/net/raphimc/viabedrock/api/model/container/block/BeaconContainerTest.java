/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.api.model.container.block;

import com.viaversion.viaversion.api.minecraft.BlockPosition;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BeaconContainerTest {

    private static final BlockPosition BEACON = new BlockPosition(-26, 209, 10);

    @Test
    void pyramidLevelStopsAtTheFirstIncompleteLayer() {
        // Two full layers, then a third layer with one missing corner.
        assertEquals(2, BeaconContainer.pyramidLevel(BEACON, position -> BEACON.y() - position.y() <= 2
                || position.x() != BEACON.x() + 3 || position.z() != BEACON.z() + 3));
        assertEquals(4, BeaconContainer.pyramidLevel(BEACON, position -> true));
        assertEquals(0, BeaconContainer.pyramidLevel(BEACON, position -> false));
    }

}
