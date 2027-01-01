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
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockBoneAnimation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockAttachableBindings;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.RandomSource;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

final class BedrockExplicitBindingsTest {

    @Test
    void reparentsTheCurrentLocalPoseAndCarriesItThroughLocatorsAndVertices() throws Exception {
        final var model = model();
        final var root = model.model().root().getChild("root");
        final var socket = root.getChild("socket");
        final var tip = socket.getChild("tip");
        final var pose = Map.of("root", transform(false), "socket", transform(false));
        for (final float reflection : new float[]{1, -1}) {
            model.pose(pose);
            final var owner = new Matrix4f().translation(6, 22, 2).rotateY(.4F).scale(2 * reflection, 1, .5F)
                    .rotateZ(.3F);
            model.bind(Map.of(), Map.of("rightitem", owner), resolved(Map.of("socket", "rightitem")));
            final var expectedSocket = new Matrix4f(owner).translate(10, -13, 4)
                    .rotateZYX(radians(40), radians(-40), radians(70)).scale(4, .5F, 2);
            assertTrue(expectedSocket.equals(model.boneMatrices().get("socket"), .000005F));
            final var expectedTip = new Matrix4f(expectedSocket).translate(4, -7, -4)
                    .rotateZYX(radians(30), radians(20), radians(10));
            assertTrue(expectedTip.equals(model.boneMatrices().get("tip"), .000005F));
            assertTrue(expectedSocket.equals(model.locatorTransform(new BedrockModelLocators.Locator("socket", 0, 0, 0, 0, 0, 0, false)), .000002F));
            assertVertices(model, List.of(root, socket), socket, expectedSocket);
            assertVertices(model, List.of(root, socket, tip), tip, expectedTip);
            assertEquals(10F, socket.x);
            assertEquals(-13F, socket.y);
            assertEquals(4F, socket.xScale);
        }
    }

    @Test
    void bindsNestedBonesIndependentlyOfSingularParentsAndRestoresTheUnboundPose() throws Exception {
        final var model = model();
        model.pose(Map.of("root", transform(false), "socket", transform(false), "tip", transform(false)));
        final var unbound = model.boneMatrices();
        final var root = new Matrix4f().translation(1, 2, 3).scale(0);
        final var socket = new Matrix4f().translation(-6, 22, 2).rotateX(-.3F).scale(-1, 2, 3);
        final var tip = new Matrix4f().translation(1, 7, -3).rotateZ(.8F);
        final var owners = Map.of("rootanchor", root, "socketanchor", socket, "tipanchor", tip);
        for (final var order : List.of(List.of("root", "socket", "tip"), List.of("tip", "socket", "root"))) {
            final Map<String, String> bindings = new LinkedHashMap<>();
            order.forEach(name -> bindings.put(name, name + "_anchor"));
            model.bind(Map.of(), owners, resolved(bindings));
            assertTrue(new Matrix4f(root).translate(8, 14, 1).rotateZYX(radians(25), 0, radians(60))
                    .scale(4, .5F, 2).equals(model.boneMatrices().get("root"), .000005F));
            assertTrue(new Matrix4f(socket).translate(10, -13, 4).rotateZYX(radians(40), radians(-40), radians(70))
                    .scale(4, .5F, 2).equals(model.boneMatrices().get("socket"), .000005F));
            assertTrue(new Matrix4f(tip).translate(11, -15, -6).rotateZYX(radians(35), radians(-10), radians(55))
                    .scale(4, .5F, 2).equals(model.boneMatrices().get("tip"), .000005F));
        }
        model.bind(Map.of(), Map.of(), BedrockAttachableBindings.Resolved.EMPTY);
        unbound.forEach((name, matrix) -> assertTrue(matrix.equals(model.boneMatrices().get(name), .000002F)));
        model.bind(Map.of("root", new Matrix4f().scale(0)), owners, resolved(Map.of("socket", "socket_anchor")));
        assertEquals(0, model.boneMatrices().get("root").determinant());
        final var selected = new Matrix4f(model.boneMatrices().get("socket"));
        socket.identity();
        assertTrue(selected.equals(model.boneMatrices().get("socket"), .000002F));
        model.pose(Map.of());
        assertFalse(model.usesNativeMatrices());
    }

    @Test
    void clearsOnlyTheInheritedBasisAfterTheCurrentLocalTranslation() throws Exception {
        final var model = model();
        for (final var owner : List.of(
                new Matrix4f().translation(2, -3, 4).rotateZYX(.5F, -.2F, .7F).scale(-2, 3, .5F),
                new Matrix4f().translation(-5, 9, 3).scale(0))) {
            model.pose(Map.of("socket", transform(true)));
            model.bind(Map.of(), Map.of("rightitem", owner), resolved(Map.of("socket", "rightitem")));
            final var expected = new Matrix4f().translation(owner.transformPosition(new Vector3f(10, -13, 4)))
                    .rotateZYX(radians(40), radians(-40), radians(70)).scale(4, .5F, 2);
            assertTrue(expected.equals(model.boneMatrices().get("socket"), .000002F));
        }
    }

    private static BedrockAttachableBindings.Resolved resolved(final Map<String, String> targets) {
        return new BedrockAttachableBindings.Resolved(targets.keySet(), targets);
    }

    private static void assertVertices(final BedrockAnimatedModel model, final List<ModelPart> path,
                                       final ModelPart bone, final Matrix4f expectedBone) {
        final var cubePart = bone.getChild("cube_0");
        final var cube = cubePart.getRandomCube(RandomSource.create());
        final var expected = new Matrix4f(expectedBone).m30(expectedBone.m30() / 16F)
                .m31(expectedBone.m31() / 16F).m32(expectedBone.m32() / 16F)
                .translate(cubePart.x / 16F, cubePart.y / 16F, cubePart.z / 16F)
                .rotateZYX(cubePart.zRot, cubePart.yRot, cubePart.xRot);
        final var consumer = mock(VertexConsumer.class);
        final var emitted = new ArrayList<Vector3f>();
        doAnswer(call -> {
            emitted.add(new Vector3f((float) call.getArgument(0), (float) call.getArgument(1), (float) call.getArgument(2)));
            return null;
        }).when(consumer).addVertex(anyFloat(), anyFloat(), anyFloat(), anyInt(), anyFloat(), anyFloat(), anyInt(), anyInt(), anyFloat(), anyFloat(), anyFloat());
        final var poses = new PoseStack();
        BedrockModelTransforms.visit(model.model().root(), poses, () -> {
            apply(model.model().root(), poses);
            path.forEach(part -> apply(part, poses));
            apply(cubePart, poses);
            assertTrue(expected.equals(poses.last().pose(), .000005F));
            cube.compile(poses.last(), consumer, 42, 23, -1);
        });
        int index = 0;
        for (final var polygon : cube.polygons) {
            for (final var vertex : polygon.vertices()) {
                final var transformed = expected.transformPosition(new Vector3f(vertex.worldX(), vertex.worldY(), vertex.worldZ()));
                assertEquals(0, transformed.distance(emitted.get(index++)), .000005F);
            }
        }
        assertEquals(24, emitted.size());
    }

    private static void apply(final ModelPart part, final PoseStack poses) {
        BedrockModelTransforms.transform(part, poses, () -> part.translateAndRotate(poses));
    }

    private static BedrockBoneAnimation.Transform transform(final boolean relative) {
        return new BedrockBoneAnimation.Transform(new BedrockBoneAnimation.Vector(7, 8, -2),
                new BedrockBoneAnimation.Vector(45, -30, 5), new BedrockBoneAnimation.Vector(4, .5F, 2), relative);
    }

    private static float radians(final float degrees) {
        return (float) Math.toRadians(degrees);
    }

    private static BedrockAnimatedModel model() throws Exception {
        return BedrockGeometry.animatedModel(BedrockGeometryModel.fromJson("""
            {"minecraft:geometry":[{"description":{"identifier":"geometry.test","texture_width":64,"texture_height":64},"bones":[
             {"name":"root","pivot":[1,2,3],"rotation":[15,30,20]},
             {"name":"socket","parent":"root","pivot":[4,7,9],"rotation":[25,-10,35],
              "cubes":[{"origin":[3,5,6],"size":[2,3,4],"uv":[0,0]}]},
             {"name":"tip","parent":"socket","pivot":[8,14,5],"rotation":[10,20,30],
              "cubes":[{"origin":[7,12,2],"size":[2,3,4],"uv":[0,0]}]}]}]}
            """).getFirst(), Map.of());
    }

}
