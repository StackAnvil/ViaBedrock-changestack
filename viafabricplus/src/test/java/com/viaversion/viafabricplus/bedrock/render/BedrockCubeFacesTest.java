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
import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.RandomSource;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import net.pistonmaster.cubeconverter.util.element.Vec3;
import net.pistonmaster.cubeconverter.util.element.UVMap;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BedrockCubeFacesTest {

    @Test
    void equivalentBoxAndExplicitFacesKeepTheSameSurfacesAndLateralTextureCoordinates() throws Exception {
        final JsonObject explicit = new JsonObject();
        final UVMap box = UVMap.fromBoxUV(new Vec3(5, 6, 7), new Float[] {2F, 3F}, false);
        box.getUvMap().forEach((direction, bounds) -> {
            final JsonObject face = new JsonObject();
            face.add("uv", vector(bounds[0], bounds[1]));
            face.add("uv_size", vector(bounds[2] - bounds[0], bounds[3] - bounds[1]));
            explicit.add(direction.name().toLowerCase(Locale.ROOT), face);
        });
        final var boxed = cube(model(vector(2, 3)));
        final var perFace = cube(model(explicit));
        for (int index = 0; index < boxed.polygons.length; index++) {
            final var expected = boxed.polygons[index];
            final var actual = perFace.polygons[index];
            assertEquals(expected.normal(), actual.normal());
            for (int vertex = 0; vertex < 4; vertex++) {
                final var expectedVertex = expected.vertices()[vertex];
                final var actualVertex = actual.vertices()[vertex];
                assertEquals(expectedVertex.x(), actualVertex.x());
                assertEquals(expectedVertex.y(), actualVertex.y());
                assertEquals(expectedVertex.z(), actualVertex.z());
                if (index >= 2) {
                    assertEquals(expectedVertex.u(), actualVertex.u());
                    assertEquals(expectedVertex.v(), actualVertex.v());
                }
            }
        }
    }

    @Test
    void explicitEastAndWestSelectOppositeCubeSurfaces() throws Exception {
        for (String direction : List.of("east", "west")) {
            final JsonObject uv = new JsonObject();
            final JsonObject face = new JsonObject();
            face.add("uv", vector(2, 3));
            face.add("uv_size", vector(7, 6));
            uv.add(direction, face);
            final var polygon = cube(model(uv)).polygons[0];
            final float expectedX = direction.equals("east") ? 2F : 7F;
            assertEquals(direction.equals("east") ? -1F : 1F, polygon.normal().x());
            for (var vertex : polygon.vertices()) {
                assertEquals(expectedX, vertex.x());
            }
            assertEquals(2F / 64F, Arrays.stream(polygon.vertices()).map(ModelPart.Vertex::u).min(Float::compare).orElseThrow());
            assertEquals(9F / 64F, Arrays.stream(polygon.vertices()).map(ModelPart.Vertex::u).max(Float::compare).orElseThrow());
        }
    }

    @Test
    void explicitUpAndDownSelectNativeTopAndBottomSurfaces() throws Exception {
        for (String direction : List.of("up", "down")) {
            final JsonObject uv = new JsonObject();
            final JsonObject face = new JsonObject();
            face.add("uv", vector(2, 3));
            face.add("uv_size", vector(-5, -7));
            uv.add(direction, face);
            final var polygon = cube(model(uv)).polygons[0];
            final float expectedY = direction.equals("up") ? -9F : -3F;
            assertEquals(direction.equals("up") ? -1F : 1F, polygon.normal().y());
            for (var vertex : polygon.vertices()) {
                assertEquals(expectedY, vertex.y());
            }
        }
    }

    @Test
    void zeroThicknessHorizontalFacesRetainNativeWindingAfterParentRotationAndScale() throws Exception {
        for (String direction : List.of("up", "down")) {
            final var geometry = BedrockGeometryModel.fromJson("""
                {"minecraft:geometry":[{"description":{"identifier":"geometry.plane","texture_width":64,"texture_height":64},
                "bones":[{"name":"root","pivot":[4,17,5],"rotation":[-15,0,0]},
                {"name":"border","parent":"root","pivot":[0,0,0],"cubes":[{"origin":[-8,3,-7],"size":[16,0,24],
                "uv":{"%s":{"uv":[21,11],"uv_size":[-5,-6]}}}]}]}]}
                """.formatted(direction)).getFirst();
            final var model = BedrockGeometry.entityModel(geometry);
            final ModelPart root = model.root().getChild("root");
            root.xScale = root.yScale = root.zScale = 2F;
            final PoseStack poses = new PoseStack();
            BedrockEntityRenderer.applyActorTransform(poses, -90F, 1.7F);
            final float sign = direction.equals("up") ? 1F : -1F;
            final Vector3f expected = new Vector3f((float) -Math.sin(Math.toRadians(15)) * sign,
                    (float) Math.cos(Math.toRadians(15)) * sign, 0);
            model.root().visit(poses, (pose, _, _, cube) -> {
                for (var polygon : cube.polygons) {
                    final Vector3f a = vertex(polygon, 0, pose);
                    final Vector3f b = vertex(polygon, 1, pose);
                    final Vector3f c = vertex(polygon, 2, pose);
                    final Vector3f winding = b.sub(a).cross(c.sub(a)).normalize();
                    assertTrue(winding.dot(expected) > 0.999F);
                    assertTrue(pose.normal().transform(new Vector3f(polygon.normal())).normalize().dot(expected) > 0.999F);
                }
            });
        }
    }

    @Test
    void oneSidedWestBannerFacesItsCameraAcrossQuadrantsAndActorYaw() throws Exception {
        final var geometry = BedrockGeometryModel.fromJson("""
            {"minecraft:geometry":[{"description":{"identifier":"geometry.banner","texture_width":72,"texture_height":48},
            "bones":[{"name":"banner","pivot":[0,16,0],"rotation":[0,90,0],
            "cubes":[{"origin":[0,0,-24],"size":[0,32,48],"uv":{"west":{"uv":[0,0],"uv_size":[72,48]}}}]}]}]}
            """).getFirst();
        final var model = BedrockGeometry.entityModel(geometry);
        final double[][] cameraDirections = {{0, 1}, {1, 1}, {1, 0}, {1, -1}, {0, -1}, {-1, -1}, {-1, 0}, {-1, 1}};
        for (var camera : cameraDirections) {
            for (float bodyYaw : new float[] {0, 35, 90, -120}) {
                model.resetPose();
                // Target 1.26.51.1 query.rotation_to_camera(1) minus query.body_y_rotation.
                final float cameraYaw = (float) Math.toDegrees(Math.atan2(camera[1], camera[0])) - 90F;
                model.root().getChild("banner").yRot += (float) Math.toRadians(cameraYaw - bodyYaw);
                final PoseStack poses = new PoseStack();
                BedrockEntityRenderer.applyActorTransform(poses, bodyYaw, 1.7F);
                model.root().visit(poses, (pose, _, _, cube) -> {
                    for (var face : cube.polygons) {
                        final Vector3f first = vertex(face, 0, pose);
                        final Vector3f second = vertex(face, 1, pose);
                        final Vector3f third = vertex(face, 2, pose);
                        final Vector3f winding = second.sub(first).cross(third.sub(first)).normalize();
                        final Vector3f expected = new Vector3f((float) camera[0], 0, (float) camera[1]).normalize();
                        assertTrue(winding.dot(expected) > 0.999F);
                        final Vector3f normal = pose.normal().transform(new Vector3f(face.normal())).normalize();
                        assertTrue(normal.dot(expected) > 0.999F);
                    }
                });
            }
        }
    }

    private static Vector3f vertex(final ModelPart.Polygon face, final int index, final PoseStack.Pose pose) {
        final var vertex = face.vertices()[index];
        return pose.pose().transformPosition(new Vector3f(vertex.worldX(), vertex.worldY(), vertex.worldZ()));
    }

    private static ModelPart model(final JsonElement uv) throws Exception {
        final JsonObject definition = JsonParser.parseString("""
            {"minecraft:geometry":[{"description":{"identifier":"geometry.faces","texture_width":64,"texture_height":64},
            "bones":[{"name":"root","pivot":[0,0,0],"cubes":[{"origin":[2,3,4],"size":[5,6,7]}]}]}]}
            """).getAsJsonObject();
        definition.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones")
            .get(0).getAsJsonObject().getAsJsonArray("cubes").get(0).getAsJsonObject().add("uv", uv);
        return BedrockGeometry.entityModel(BedrockGeometryModel.fromJson(definition).getFirst()).root();
    }

    private static ModelPart.Cube cube(final ModelPart root) {
        return root.getChild("root").getChild("cube_0").getRandomCube(RandomSource.create());
    }

    private static JsonArray vector(final float... values) {
        final JsonArray result = new JsonArray();
        for (float value : values) {
            result.add(value);
        }
        return result;
    }

}
