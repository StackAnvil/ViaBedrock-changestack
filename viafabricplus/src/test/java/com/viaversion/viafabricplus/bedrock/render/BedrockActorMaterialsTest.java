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

import net.pistonmaster.cubeconverter.resource.BoneMaterials;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockActorMaterialsTest {

    @Test
    void partitionsMixedMaterialsWithLaterBoneOverrides() {
        final var selections = new LinkedHashMap<String, String>();
        selections.put("*", "entity_alphatest");
        selections.put("Light*", "entity_emissive_alpha");
        selections.put("LightFrame", "entity_alphatest_one_sided");
        final var partition = BoneMaterials.partition(List.of("Body", "Light", "LightBulb", "LightFrame"), selections);
        assertEquals(Set.of("Body"), partition.get("entity_alphatest"));
        assertEquals(Set.of("Light", "LightBulb"), partition.get("entity_emissive_alpha"));
        assertEquals(Set.of("LightFrame"), partition.get("entity_alphatest_one_sided"));
        assertTrue(BoneMaterials.matches("*Light*Frame*", "RedLightGlassFrameTop"));
        assertFalse(BoneMaterials.matches("Light*Frame", "LightFrameTop"));
    }

    @Test
    void bonePartitionKeepsAncestorTransformsButOmitsAncestorGeometry() throws Exception {
        final var geometry = BedrockGeometryModel.fromJson("""
            {"minecraft:geometry":[{"description":{"identifier":"geometry.partition","texture_width":32,"texture_height":32},
            "bones":[{"name":"Body","pivot":[0,12,0],"rotation":[0,0,30],
                "cubes":[{"origin":[0,0,0],"size":[2,2,2],"uv":[0,0]}]},
                {"name":"Light","parent":"Body","pivot":[0,18,0],
                "cubes":[{"origin":[0,16,0],"size":[2,2,2],"uv":[0,0]}]}]}]}
            """).getFirst();
        final var model = BedrockGeometry.entityModel(geometry, Set.of("Light"));
        final var body = model.root().getChild("Body");
        final var light = body.getChild("Light");
        assertFalse(body.hasChild("cube_0"));
        assertTrue(light.hasChild("cube_0"));
        assertEquals(-6F, light.y);
        assertEquals((float) Math.PI / 6F, body.zRot, 0.000001F);
    }

}
