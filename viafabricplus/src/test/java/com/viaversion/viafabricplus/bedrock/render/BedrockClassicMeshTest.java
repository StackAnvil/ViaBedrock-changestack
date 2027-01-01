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

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BedrockClassicMeshTest {

    private static final String NAME = "geometry.mesh_skin";

    @Test
    void rendersLegacyPolyMeshSurfacesOfTheClassicSkin() {
        final var geometry = PlayerSkinGeometry.classicGeometry(NAME, skin("[[0,0,0],[1,1,1],[2,2,2],[3,3,3]]"));

        assertNotNull(geometry);
        final var mesh = geometry.meshes().get("body");
        assertNotNull(mesh, "a body made only of poly_mesh needs its mesh surface");
        final var body = geometry.model().bones().stream().filter(parent -> parent.getName().equals("body")).findFirst().orElseThrow();
        final var face = BedrockGeometry.meshPart(mesh, body, 64, 64).getRandomCube(RandomSource.create()).polygons[0];
        assertEquals(4, face.vertices().length);
        // The legacy pack stores pixel UVs. Mesh UVs keep Bedrock's bottom origin, so row 16 of 64 is v = 0.75.
        assertEquals(0.5F, face.vertices()[0].u());
        assertEquals(0.75F, face.vertices()[0].v());
    }

    @Test
    void keepsTheCubeModelWhenTheReceivedMeshHasAnOutOfRangeIndex() {
        final var geometry = PlayerSkinGeometry.classicGeometry(NAME, skin("[[0,0,0],[1,1,1],[2,2,2],[9,9,9]]"));

        assertNotNull(geometry);
        assertTrue(geometry.meshes().isEmpty());
        assertEquals(1, geometry.model().bones().stream().filter(parent -> parent.getName().equals("head")).findFirst().orElseThrow().getCubes().size());
    }

    @Test
    void skipsCollapsedMeshFacesWithoutNormalsInsteadOfDroppingTheMesh() {
        // Converted 4D skins can contain zero-area faces whose normals are all zero.
        final var geometry = PlayerSkinGeometry.classicGeometry(NAME, skin("[[0,0,0],[1,1,1],[2,2,2],[3,3,3]],[[4,4,0],[4,4,1],[4,4,2],[4,4,3]]")
            .replace("[-4,24,-2]]", "[-4,24,-2],[0,18,-2]]").replace("[0,0,-1]]", "[0,0,-1],[0,0,0]]"));

        assertNotNull(geometry);
        final var mesh = geometry.meshes().get("body");
        assertNotNull(mesh);
        final var body = geometry.model().bones().stream().filter(parent -> parent.getName().equals("body")).findFirst().orElseThrow();
        final var part = BedrockGeometry.meshPart(mesh, body, 64, 64);
        final int[] faces = {0};
        part.visit(new PoseStack(), (_, _, _, _) -> faces[0]++);
        assertEquals(1, faces[0], "only the visible face is drawn");
    }

    private static String skin(final String polygon) {
        return """
                {"format_version":"1.8.0","%s":{"texturewidth":64,"textureheight":64,"bones":[
                    {"name":"head","pivot":[0,24,0],"cubes":[{"origin":[-4,24,-4],"size":[8,8,8],"uv":[0,0]}]},
                    {"name":"body","pivot":[0,24,0],"poly_mesh":{
                        "positions":[[-4,12,-2],[4,12,-2],[4,24,-2],[-4,24,-2]],
                        "normals":[[0,0,-1],[0,0,-1],[0,0,-1],[0,0,-1]],
                        "uvs":[[32,16],[40,16],[40,28],[32,28]],
                        "polys":[%s]}}]}}
                """.formatted(NAME, polygon);
    }

}
