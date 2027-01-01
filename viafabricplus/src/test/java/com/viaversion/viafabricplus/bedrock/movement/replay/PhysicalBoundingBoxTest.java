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
package com.viaversion.viafabricplus.bedrock.movement.replay;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class PhysicalBoundingBoxTest {

    @Test
    void reappliesShapeOffsetsAroundCorrectedPositionWithoutMovingTheActorBack() {
        final var shape = new PhysicalBoundingBox(new AABB(7.75, .5, 2.25, 9.5, 3, 4.25), new Vec3(8, 1, 3));
        assertEquals(new AABB(-4.25, 4.5, 8.25, -2.5, 7, 10.25), shape.at(new Vec3(-4, 5, 9)));
        assertEquals(new AABB(7.75, .5, 2.25, 9.5, 3, 4.25), shape.bounds());
    }

}
