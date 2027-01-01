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
package com.viaversion.viafabricplus.bedrock.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BedrockPlayerGeometryTest {

    @Test
    void preservesAuthoredBonesWhenTheSkinUsesTheStandardGeometryName() {
        final var geometry = PlayerSkinGeometry.classicGeometry("geometry.humanoid.custom", """
                {"format_version":"1.12.0","minecraft:geometry":[{
                    "description":{"identifier":"geometry.humanoid.custom","texture_width":128,"texture_height":128},
                    "bones":[{"name":"hat","pivot":[0,24,0],"cubes":[{"origin":[-4,24,-4],"size":[8,4,8],"uv":[0,0]}]}]
                }]}
                """);
        assertNotNull(geometry);
        assertEquals(128F, geometry.model().textureSize().getX());
        assertEquals(1, geometry.model().bones().size());
        assertEquals("hat", geometry.model().bones().getFirst().getName());
        assertEquals(1, geometry.model().bones().getFirst().getCubes().size());
    }

    @Test
    void usesTheOrdinaryPlayerFallbackWhenNoGeometryWasSupplied() {
        assertNull(PlayerSkinGeometry.classicGeometry("geometry.humanoid.customSlim", ""));
    }

}
