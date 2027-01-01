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

import com.viaversion.viaversion.api.minecraft.BlockPosition;
import net.raphimc.viabedrock.protocol.model.Position3f;
import org.junit.jupiter.api.Test;

import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BoatPlacementTest {

    // Native capture: stone floor at y 100, a pool of water from y 98 to 100 for z 62 and up.
    private static final Function<BlockPosition, String> POOL = position -> {
        if (position.y() > 100) {
            return "minecraft:air";
        }
        return position.y() >= 98 && position.z() >= 62 ? "minecraft:water" : "minecraft:stone";
    };

    @Test
    void targetsTheWaterBlockAndHitPointThatTheNativeClientClicked() {
        final BoatPlacement.Hit hit = BoatPlacement.waterHit(new Position3f(60.5F, 102.62F, 60.5F), 0F, 30F, 5.7F, POOL);
        assertEquals(new BlockPosition(60, 100, 63), hit.position());
        assertEquals(1, hit.face());
        assertEquals(0.5F, hit.click().x(), 1.0E-4F);
        assertEquals(1F, hit.click().y(), 1.0E-4F);
        assertEquals(0.306F, hit.click().z(), 1.0E-3F);
    }

    @Test
    void stopsAtSolidBlocksAndOutsideTheReach() {
        // Looking down at the stone in front of the pool.
        assertNull(BoatPlacement.waterHit(new Position3f(60.5F, 102.62F, 60.5F), 0F, 70F, 5.7F, POOL));
        // Looking along the pool surface from too far away.
        assertNull(BoatPlacement.waterHit(new Position3f(60.5F, 102.62F, 50.5F), 0F, 10F, 5.7F, POOL));
    }

}
