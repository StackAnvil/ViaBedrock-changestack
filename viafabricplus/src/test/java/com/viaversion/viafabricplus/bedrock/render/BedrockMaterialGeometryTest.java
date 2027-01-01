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

import net.pistonmaster.stackanvil.models.BedrockBonePattern;

import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorAnimation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockBoneAnimation;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class BedrockMaterialGeometryTest {

    @Test
    void filtersSurfacesWithoutRemovingAnimatedAncestorsOrMeshBones() {
        final var geometry = geometry();
        final var meshes = meshes();
        final var groups = BedrockGeometry.partitionMaterials(geometry, meshes,
                Map.of("body", "entity", "detail", "entity_alphatest"));
        assertEquals(Map.of("entity", Set.of("body"), "entity_alphatest", Set.of("detail")), groups);
        final var complete = BedrockGeometry.animatedModel(geometry, meshes);
        final var selected = BedrockGeometry.animatedModel(geometry, meshes, groups.get("entity_alphatest"));
        final var allBody = body(complete.model().root());
        final var selectedBody = body(selected.model().root());
        assertTrue(allBody.hasChild("cube_0"));
        assertFalse(selectedBody.hasChild("cube_0"));
        assertTrue(selectedBody.getChild("detail").hasChild("mesh"));
        assertTrue(selected.model().root().hasChild("anchor"));
        final var pose = Map.of("body", new BedrockBoneAnimation.Transform(
                new BedrockBoneAnimation.Vector(3, 4, 5), new BedrockBoneAnimation.Vector(20, 30, 10),
                new BedrockBoneAnimation.Vector(1, 2, .5F), false));
        complete.pose(pose);
        selected.pose(pose);
        assertTrue(complete.drawingMatrices().get(allBody.getChild("detail"))
                .equals(selected.drawingMatrices().get(selectedBody.getChild("detail")), .00001F));
        selected.visibility(new BedrockActorAnimation.Visibility(true, List.of(List.of(
                new BedrockActorAnimation.PartVisibility(BedrockBonePattern.wildcard("body"), false)))));
        assertTrue(selectedBody.getChild("detail").getChild("mesh").visible);
    }

    @Test
    void appliesTheSameSurfaceFilterToBothPlayerHierarchies() {
        final var geometry = geometry();
        final var complete = (BedrockPlayerModel) BedrockGeometry.playerModel(geometry, false, meshes());
        final var selected = (BedrockPlayerModel) BedrockGeometry.playerModel(geometry, false, meshes(), Set.of("detail"));
        assertFalse(selected.body.hasChild("cube_0"));
        final var state = new AvatarRenderState();
        final var visibility = new BedrockActorAnimation.Visibility(true, List.of());
        complete.setupAnim(state, visibility);
        selected.setupAnim(state, visibility);
        final var selectedBody = body(selected.root().getChild("animated"));
        assertFalse(selectedBody.hasChild("cube_0"));
        assertTrue(selectedBody.getChild("detail").hasChild("mesh"));
        assertEquals(complete.body.x, selected.body.x);
        assertEquals(complete.body.y, selected.body.y);
        assertEquals(complete.body.z, selected.body.z);
    }

    private static ModelPart body(final ModelPart root) {
        return root.getChild("anchor").getChild("body");
    }

    private static BedrockGeometryModel geometry() {
        return BedrockGeometryModel.fromJson("""
                {"minecraft:geometry":[{"description":{"identifier":"geometry.material_filter","texture_width":64,"texture_height":64},
                "bones":[{"name":"anchor","pivot":[0,2,0],"rotation":[10,0,15]},
                {"name":"body","parent":"anchor","pivot":[0,12,0],"cubes":[{"origin":[0,0,0],"size":[2,2,2],"uv":[0,0]}]},
                {"name":"detail","parent":"body","pivot":[3,10,0]}]}]}
                """).getFirst();
    }

    private static Map<String, JsonObject> meshes() {
        return Map.of("detail", JsonParser.parseString("""
                {"positions":[[0,0,0],[1,0,0],[0,1,0]],"normals":[[0,0,1]],
                 "uvs":[[0,0],[1,0],[0,1]],"polys":[[[0,0,0],[1,0,1],[2,0,2]]]}
                """).getAsJsonObject());
    }

}
