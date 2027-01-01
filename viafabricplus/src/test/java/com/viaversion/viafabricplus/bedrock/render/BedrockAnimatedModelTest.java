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

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockBoneAnimation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorAnimation;

import net.minecraft.world.entity.HumanoidArm;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockAttachableBindings;
import java.util.List;
import java.util.regex.Pattern;

final class BedrockAnimatedModelTest {

    @Test
    void allayHoldsItsItemAtTheTiltedItemBoneWithoutAnExtraArmOffset() {
        final var geometry = BedrockGeometryModel.fromJson("""
                {"minecraft:geometry":[{"description":{"identifier":"geometry.allay","texture_width":32,"texture_height":32},
                  "bones":[{"name":"body","pivot":[0,5,0]},
                    {"name":"rightItem","parent":"body","pivot":[0,0,-2],"rotation":[-80,0,0]},
                    {"name":"right_arm","parent":"body","pivot":[-1.75,4.5,0]}]}]}
                """).getFirst();
        final var model = BedrockGeometry.actorModel(geometry);
        final var anchor = model.boneMatrix("rightItem");
        final var bones = Map.of("rightitem", anchor, "right_arm", model.boneMatrix("right_arm"));
        final var pose = BedrockWorldActorRenderer.heldItemPose(bones, HumanoidArm.RIGHT, false);
        assertNotNull(pose);
        assertEquals(0F, pose.getTranslation(new Vector3f()).distance(anchor.getTranslation(new Vector3f()).div(16F)), 1E-5F);
        assertEquals(0F, pose.transformDirection(new Vector3f(0, 1, 0)).distance(anchor.transformDirection(new Vector3f(0, .7F, 0))), 1E-5F);
        assertNull(BedrockWorldActorRenderer.heldItemPose(bones, HumanoidArm.LEFT, false));
    }

    @Test
    void offhandAttachmentRequiresTheOwnersLeftItemBoneBeforeReplacingTheHeldItem() {
        final var binding = new BedrockAttachableBindings.Resolved(Set.of("shield"), Map.of("shield", "leftItem"));
        final var bones = Map.of("leftitem", new Matrix4f());
        assertTrue(BedrockWorldActorRenderer.hasOwnerBinding(binding, bones));
        assertFalse(BedrockWorldActorRenderer.hasOwnerBinding(binding, Map.of("rightitem", new Matrix4f())));
        assertFalse(BedrockWorldActorRenderer.hasOwnerBinding(BedrockAttachableBindings.Resolved.EMPTY, bones));
    }

    @Test
    void retainsTheAuthoredLocalOriginWhenReparentingAnExplicitBinding() {
        final var geometry = BedrockGeometryModel.fromJson("""
            {"minecraft:geometry":[{"description":{"identifier":"geometry.item","texture_width":16,"texture_height":16},
              "bones":[{"name":"item","pivot":[0,0,0],"cubes":[{"origin":[0,0,0],"size":[1,1,1],"uv":[0,0]}]}]}]}
            """).getFirst();
        final var item = BedrockGeometry.animatedModel(geometry, Map.of());
        final var owner = new Matrix4f().translation(5, 9, 1).rotateZ((float) Math.PI / 2);
        item.pose(Map.of());
        item.bind(Map.of(), Map.of("rightitem", owner), new BedrockAttachableBindings.Resolved(Set.of("item"), Map.of("item", "rightItem")));
        final var matrix = item.drawingMatrices().get(item.model().root().getChild("item"));
        final var position = matrix.transformPosition(new Vector3f());
        assertEquals(-19F / 16F, position.x, .00001F);
        assertEquals(9F / 16F, position.y, .00001F);
        assertEquals(1F / 16F, position.z, .00001F);
        final var direction = matrix.transformDirection(new Vector3f(1, 0, 0));
        assertEquals(0, direction.x, .00001F);
        assertEquals(1, direction.y, .00001F);
        item.pose(Map.of());
        item.bind(Map.of(), Map.of("leftitem", new Matrix4f().translation(-5, 9, 1)), new BedrockAttachableBindings.Resolved(Set.of("item"), Map.of("item", "leftItem")));
        assertEquals(-5F / 16F, item.drawingMatrices().get(item.model().root().getChild("item")).m30(), .00001F);
    }

    @Test
    void hidesParentSurfacesWithoutDroppingAnimatedChildTransforms() {
        final var geometry = BedrockGeometryModel.fromJson("""
                {"minecraft:geometry":[{"description":{"identifier":"geometry.hand","texture_width":64,"texture_height":64},
                  "bones":[{"name":"body","pivot":[0,24,0],"cubes":[{"origin":[-4,12,-2],"size":[8,12,4],"uv":[0,0]}]},
                    {"name":"rightArm","parent":"body","pivot":[5,22,0],
                     "cubes":[{"origin":[4,10,-2],"size":[4,12,4],"uv":[0,0]}]}]}]}
                """).getFirst();
        final var model = BedrockGeometry.animatedModel(geometry, Map.of());
        final var body = model.model().root().getChild("body");
        final var arm = body.getChild("rightArm");
        model.pose(Map.of("body", new BedrockBoneAnimation.Transform(new BedrockBoneAnimation.Vector(0, 2, 0),
                new BedrockBoneAnimation.Vector(0, 0, 90), new BedrockBoneAnimation.Vector(1, 1, 1), false)));
        model.visibility(new BedrockActorAnimation.Visibility(true, List.of(List.of(
                new BedrockActorAnimation.PartVisibility(Pattern.compile(".*"), false),
                new BedrockActorAnimation.PartVisibility(Pattern.compile("rightArm"), true)))));
        assertTrue(body.visible);
        assertFalse(body.getChild("cube_0").visible);
        assertTrue(arm.getChild("cube_0").visible);
        final var poses = new PoseStack();
        body.translateAndRotate(poses);
        arm.translateAndRotate(poses);
        final var origin = poses.last().pose().transformPosition(new Vector3f());
        assertEquals(-2F / 16F, origin.x, .00001F);
        assertEquals(3F / 16F, origin.y, .00001F);
        model.visibility(BedrockActorAnimation.Visibility.UNSPECIFIED);
        assertTrue(body.getChild("cube_0").visible);
    }

    @Test
    void keepsTheWaistHierarchyAndResetsPoseBetweenPlaybacks() throws Exception {
        final var geometry =
                BedrockGeometryModel.fromJson(
                                """
                                {"minecraft:geometry":[{"description":{"identifier":"geometry.test","texture_width":64,"texture_height":64},
                                  "bones":[{"name":"root","pivot":[0,0,0],"rotation":[0,0,0]},
                                    {"name":"waist","parent":"root","pivot":[0,12,0],"rotation":[0,0,0]},
                                    {"name":"body","parent":"waist","pivot":[0,24,0],"rotation":[0,0,0]},
                                    {"name":"head","parent":"body","pivot":[0,24,0],"rotation":[0,0,0]}]}]}
                                """)
                        .getFirst();
        final var model = BedrockGeometry.animatedModel(geometry, Map.of());
        final var root = model.model().root().getChild("root");
        final var waist = root.getChild("waist");
        final var body = waist.getChild("body");
        final var head = body.getChild("head");
        final var animation =
                BedrockBoneAnimation.parse(
                        JsonParser.parseString(
                                        """
                                        {"bones":{"hip":{"rotation":[0,0,90]},"root":{"position":[0,2,0]}}}
                                        """)
                                .getAsJsonObject());
        for (int frame = 0; frame < 3; frame++) {
            model.pose(animation.playback().sample(0, Map.of()));
            final var pose = new PoseStack();
            root.translateAndRotate(pose);
            waist.translateAndRotate(pose);
            body.translateAndRotate(pose);
            head.translateAndRotate(pose);
            final Vector3f headOrigin = pose.last().pose().transformPosition(new Vector3f());
            assertEquals(.75F, headOrigin.x, 0.0001F);
            assertEquals(.625F, headOrigin.y, 0.0001F);
        }
        model.pose(Map.of());
        assertEquals(24, root.y);
        assertEquals(0, waist.zRot);
    }

}
