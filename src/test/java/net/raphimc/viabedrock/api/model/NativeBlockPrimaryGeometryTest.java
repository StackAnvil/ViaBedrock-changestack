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

import net.pistonmaster.stackanvil.blocks.CustomBlockVisual;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class NativeBlockPrimaryGeometryTest {

    @Test
    void preservesRoundedChestAndEggBoundsThroughWorldTranslation() {
        final var chest = NativeBlockPrimaryGeometry.forState(new BlockState("chest", Map.of()));
        assertNotNull(chest);
        assertEquals(new CustomBlockVisual.Box(-16.975000381469727, -64, 93.0250015258789,
                -16.024999618530273, -63.04999923706055, 93.9749984741211), chest.primaryBoundsAt(-17, -64, 93));
        final var egg = NativeBlockPrimaryGeometry.forState(new BlockState("turtle_egg", Map.of()));
        assertNotNull(egg);
        assertEquals(new CustomBlockVisual.Box(-16.799999237060547, -64, 93.19999694824219,
                -16.200000762939453, -63.54999923706055, 93.80000305175781), egg.primaryBoundsAt(-17, -64, 93));
    }

    @Test
    void usesTheLecternCollisionComponentAndEmptyFlowerPrimaryProvider() {
        final var lectern = NativeBlockPrimaryGeometry.forState(new BlockState("lectern", Map.of()));
        assertNotNull(lectern);
        assertEquals(new CustomBlockVisual.Box(0, 0, 0, 1, 0.9F, 1), lectern.primaryBoundsAt(0, 0, 0));
        final var flower = NativeBlockPrimaryGeometry.forState(new BlockState("poppy", Map.of()));
        assertNotNull(flower);
        assertTrue(flower.collisionBoxes().isEmpty());
        assertEquals(new CustomBlockVisual.Box(0, 0, 0, 0, 0, 0), flower.primaryBoundsAt(-17, -64, 93));
    }

    @Test
    void keepsUnresolvedProvidersAndCustomNamespacesWithTheirExistingFallback() {
        assertNull(NativeBlockPrimaryGeometry.forState(new BlockState("oak_fence", Map.of())));
        assertNull(NativeBlockPrimaryGeometry.forState(new BlockState("probe", "stone", Map.of())));
        assertNull(NativeBlockPrimaryGeometry.forState(new BlockState("future_block", Map.of())));
    }

}
