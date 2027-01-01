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
import com.viaversion.viafabricplus.bedrock.appearance.BedrockBoneAnimation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorAnimation;
import net.pistonmaster.stackanvil.models.BedrockBonePattern;

import net.minecraft.client.renderer.entity.state.AvatarRenderState;

import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.List;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.client.model.ArmedModel;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class BedrockPlayerModelTest {

    @Test
    void heldItemPointsRetainMirroredShearedAndCollapsedParentTransforms() throws Exception {
        final var geometry = BedrockGeometryModel.fromJson("""
                {"minecraft:geometry":[{"description":{"identifier":"geometry.hand_parent","texture_width":64,"texture_height":64},
                 "bones":[{"name":"root","pivot":[0,0,0]},
                  {"name":"rightarm","parent":"root","pivot":[-6,22,0]},
                  {"name":"leftarm","parent":"root","pivot":[6,22,0]}]}]}
                """).getFirst();
        for (final boolean slim : List.of(false, true)) {
            final var model = BedrockGeometry.playerModel(geometry, slim);
            for (final float scale : new float[]{-2F, 0F}) {
                final var state = new State();
                state.pose = BedrockBoneAnimation.parse(JsonParser.parseString("""
                        {"bones":{"root":{"rotation":[0,0,30],"scale":[%s,%s,%s]},
                         "rightarm":{"rotation":[0,45,0]},"leftarm":{"rotation":[0,-45,0]}}}
                        """.formatted(scale, scale == 0 ? 0 : 1, scale == 0 ? 0 : .5F))
                        .getAsJsonObject()).playback().sample(0, Map.of());
                model.setupAnim(state);
                for (final var hand : HumanoidArm.values()) {
                    final boolean right = hand == HumanoidArm.RIGHT;
                    final var expected = new Matrix4f().translation(0, 1.5F, 0).rotateZ((float) Math.toRadians(30))
                            .scale(scale, scale == 0 ? 0 : 1, scale == 0 ? 0 : .5F)
                            .translate((right ? -6F : 6F) / 16F, -22F / 16F, 0)
                            .rotateY((float) Math.toRadians(right ? 45 : -45));
                    // Preserve Java's root-space half-pixel anchor for slim fallback items.
                    if (slim) {
                        expected.m30(expected.m30() + (right ? .5F : -.5F) / 16F);
                    }
                    final var incoming = new Matrix4f().translation(2, -.5F, 3).rotateY(.4F);
                    expected.set(new Matrix4f(incoming).mul(expected));
                    final var actual = new PoseStack();
                    actual.mulPose(incoming);
                    final ArmedModel<AvatarRenderState> heldItemOwner = model;
                    heldItemOwner.translateToHand(state, hand, actual);
                    for (final var point : List.of(new Vector3f(), new Vector3f(.125F, .25F, -.5F))) {
                        final var wanted = expected.transformPosition(new Vector3f(point));
                        final var submitted = actual.last().pose().transformPosition(new Vector3f(point));
                        assertTrue(submitted.isFinite(), "Collapsed bones must not produce invalid item positions");
                        assertEquals(wanted.x, submitted.x, .000005F, hand + " x, slim=" + slim + ", scale=" + scale);
                        assertEquals(wanted.y, submitted.y, .000005F, hand + " y, slim=" + slim + ", scale=" + scale);
                        assertEquals(wanted.z, submitted.z, .000005F, hand + " z, slim=" + slim + ", scale=" + scale);
                    }
                }
            }
        }
    }

    @Test
    void restoresJavaHandPlacementWhenTheNativeTreeRetiresOrTheArmIsMissing() throws Exception {
        for (final boolean slim : List.of(false, true)) {
            for (final boolean hasArms : List.of(false, true)) {
                final var geometry = BedrockGeometryModel.fromJson("""
                    {"minecraft:geometry":[{"description":{"identifier":"geometry.missing_arm","texture_width":64,"texture_height":64},
                     "bones":[{"name":"root","pivot":[0,0,0]},{"name":"head","parent":"root","pivot":[0,24,0]}%s]}]}
                    """.formatted(hasArms ? """
                        ,{"name":"rightarm","parent":"root","pivot":[-6,22,0]},
                         {"name":"leftarm","parent":"root","pivot":[6,22,0]}
                        """ : "")).getFirst();
                final var model = BedrockGeometry.playerModel(geometry, slim);
                final var state = new State();
                model.setupAnim(state);
                final var ordinary = new PoseStack();
                model.translateToHand(state, HumanoidArm.RIGHT, ordinary);
                state.pose = BedrockBoneAnimation.parse(JsonParser.parseString("""
                    {"bones":{"root":{"rotation":[0,30,0]}}}
                    """).getAsJsonObject()).playback().sample(0, Map.of());
                model.setupAnim(state);
                final var missing = new PoseStack();
                model.translateToHand(state, HumanoidArm.RIGHT, missing);
                if (!hasArms) {
                    assertEquals(ordinary.last().pose(), missing.last().pose());
                } else {
                    assertNotEquals(ordinary.last().pose(), missing.last().pose());
                }
                state.pose = Map.of();
                model.setupAnim(state);
                final var restored = new PoseStack();
                model.translateToHand(state, HumanoidArm.RIGHT, restored);
                assertEquals(ordinary.last().pose(), restored.last().pose());
            }
        }
    }

    @Test
    void appliesControllerVisibilityWithoutBoneTransformsAndRestoresTheJavaTree() {
        final var geometry = BedrockGeometryModel.fromJson("""
                {"minecraft:geometry":[{"description":{"identifier":"geometry.visibility","texture_width":64,"texture_height":64},
                "bones":[{"name":"root","pivot":[0,0,0]},
                {"name":"body","parent":"root","pivot":[0,24,0],"cubes":[{"origin":[-4,12,-2],"size":[8,12,4],"uv":[0,0]}]},
                {"name":"head","parent":"root","pivot":[0,24,0],"cubes":[{"origin":[-4,24,-4],"size":[8,8,8],"uv":[0,0]}]},
                {"name":"badge","parent":"head","pivot":[0,24,0],"cubes":[{"origin":[0,24,-5],"size":[1,1,1],"uv":[0,0]}]}]}]}
                """).getFirst();
        final var model = BedrockGeometry.playerModel(geometry, false);
        final State state = new State();
        state.visibility = visibility(true);
        model.setupAnim(state);
        assertTrue(model.root().hasChild("animated"));
        final var root = model.root().getChild("animated").getChild("root");
        assertFalse(root.getChild("body").getChild("cube_0").visible);
        assertTrue(root.getChild("head").getChild("cube_0").visible);
        assertTrue(root.getChild("head").getChild("badge").getChild("cube_0").visible);

        state.visibility = visibility(false);
        model.setupAnim(state);
        assertFalse(root.getChild("head").getChild("cube_0").visible);
        assertTrue(root.getChild("head").getChild("badge").getChild("cube_0").visible);

        state.visibility = BedrockActorAnimation.Visibility.UNSPECIFIED;
        model.setupAnim(state);
        assertFalse(model.root().hasChild("animated"));
        assertTrue(model.body.getChild("cube_0").visible);
        assertTrue(model.head.getChild("cube_0").visible);
    }

    private static BedrockActorAnimation.Visibility visibility(final boolean head) {
        return new BedrockActorAnimation.Visibility(true, List.of(List.of(
                new BedrockActorAnimation.PartVisibility(BedrockBonePattern.wildcard("*"), false),
                new BedrockActorAnimation.PartVisibility(BedrockBonePattern.wildcard("head"), head),
                new BedrockActorAnimation.PartVisibility(BedrockBonePattern.wildcard("badge"), true))));
    }

    @Test
    void switchesTreesForAnEmoteAndRestoresTheOrdinaryPlayer() throws Exception {
        final var geometry =
                BedrockGeometryModel.fromJson(
                                """
                                {"minecraft:geometry":[{"description":{"identifier":"geometry.test","texture_width":64,"texture_height":64},
                                  "bones":[{"name":"root","pivot":[0,0,0],"rotation":[0,0,0]},
                                    {"name":"waist","parent":"root","pivot":[0,12,0],"rotation":[0,0,0]},
                                    {"name":"body","parent":"waist","pivot":[0,24,0],"rotation":[0,0,0]},
                                    {"name":"head","parent":"body","pivot":[0,24,0],"rotation":[0,0,0]},
                                    {"name":"rightArm","parent":"body","pivot":[-5,22,0],"rotation":[0,0,0]},
                                    {"name":"leftArm","parent":"body","pivot":[5,22,0],"rotation":[0,0,0]},
                                    {"name":"rightLeg","parent":"root","pivot":[-1.9,12,0],"rotation":[0,0,0]},
                                    {"name":"leftLeg","parent":"root","pivot":[1.9,12,0],"rotation":[0,0,0]}]}]}
                                """)
                        .getFirst();
        final var model = BedrockGeometry.playerModel(geometry, false);
        final var state = new State();
        state.pose =
                BedrockBoneAnimation.parse(
                                JsonParser.parseString(
                                                """
                                                {"bones":{"hip":{"rotation":[0,0,90]},"root":{"position":[0,2,0]}}}
                                                """)
                                        .getAsJsonObject())
                        .playback()
                        .sample(0, Map.of());
        for (int frame = 0; frame < 3; frame++) {
            model.setupAnim(state);
            assertTrue(model.root().hasChild("animated"));
            assertFalse(model.root().hasChild("head"));
            assertEquals(12, model.head.x, 0.0001F);
            assertEquals(10, model.head.y, 0.0001F);
            assertEquals((float) Math.PI / 2, model.rightArm.zRot, 0.0001F);
        }
        state.pose = Map.of();
        model.setupAnim(state);
        assertFalse(model.root().hasChild("animated"));
        assertTrue(model.root().hasChild("head"));
        assertEquals(0, model.head.x);
        assertEquals(0, model.head.y);
    }

    @Test
    void keepsEntityRelativeHeadRotationIndependentOfAnimatedParents() throws Exception {
        final var geometry = BedrockGeometryModel.fromJson("""
            {"minecraft:geometry":[{"description":{"identifier":"geometry.relative","texture_width":64,"texture_height":64},
             "bones":[{"name":"root","pivot":[0,0,0],"rotation":[0,0,0]},
              {"name":"body","parent":"root","pivot":[0,24,0],"rotation":[0,0,0]},
              {"name":"head","parent":"body","pivot":[0,24,0],"rotation":[0,0,0]},
              {"name":"rightArm","parent":"body","pivot":[-5,22,0],"rotation":[0,0,0]},
              {"name":"leftArm","parent":"body","pivot":[5,22,0],"rotation":[0,0,0]},
              {"name":"rightLeg","parent":"root","pivot":[-1.9,12,0],"rotation":[0,0,0]},
              {"name":"leftLeg","parent":"root","pivot":[1.9,12,0],"rotation":[0,0,0]}]}]}
            """).getFirst();
        final var model = BedrockGeometry.playerModel(geometry, false);
        final State state = new State();
        state.pose = BedrockBoneAnimation.parse(JsonParser.parseString("""
            {"bones":{"body":{"rotation":[30,45,20]},"head":{"relative_to":{"rotation":"entity"},"rotation":[10,25,0]}}}
            """).getAsJsonObject()).playback().sample(0, Map.of());
        for (int frame = 0; frame < 3; frame++) {
            model.setupAnim(state);
            assertEquals(Math.toRadians(10), model.head.xRot, 0.00001);
            assertEquals(Math.toRadians(25), model.head.yRot, 0.00001);
            assertEquals(0, model.head.zRot, 0.00001);
            assertEquals(Math.toRadians(30), model.rightArm.xRot, 0.00001);
            assertEquals(Math.toRadians(45), model.rightArm.yRot, 0.00001);
            assertEquals(Math.toRadians(20), model.rightArm.zRot, 0.00001);
        }
    }

    @Test
    void transfersNativeRootWaistAndBodyPoseToAnEquippedHierarchy() throws Exception {
        final var geometry = BedrockGeometryModel.fromJson("""
            {"minecraft:geometry":[{"description":{"identifier":"geometry.owner","texture_width":64,"texture_height":64},
             "bones":[{"name":"root","pivot":[0,0,0]},
              {"name":"waist","parent":"root","pivot":[0,12,0]},
              {"name":"body","parent":"waist","pivot":[0,24,0]},
              {"name":"wing","parent":"body","pivot":[4,24,2]}]}]}
            """).getFirst();
        final var owner = BedrockGeometry.playerModel(geometry, false);
        final State state = new State();
        state.pose = BedrockBoneAnimation.parse(JsonParser.parseString("""
            {"bones":{"root":{"position":[0,3,0]},"waist":{"rotation":[0,0,20]},"body":{"rotation":[30,45,0]}}}
            """).getAsJsonObject()).playback().sample(0, Map.of());
        owner.setupAnim(state);
        final var attached = BedrockGeometry.animatedModel(geometry, Map.of());
        attached.pose(Map.of());
        attached.bind(BedrockAnimatedModel.deformations(owner));
        final var actual = attached.locatorTransform(new BedrockModelLocators.Locator("body", 0, 0, 0, 0, 0, 0, false));
        final var expected = new Matrix4f().translate(owner.body.x, owner.body.y, owner.body.z)
                .rotateZYX(owner.body.zRot, owner.body.yRot, owner.body.xRot).scale(owner.body.xScale, owner.body.yScale, owner.body.zScale);
        assertTrue(expected.equals(actual, .0001F));
    }

    @Test
    void removesAuthoredAncestorBindRotationsOnlyForTheActiveNativeTree() throws Exception {
        final var geometry = BedrockGeometryModel.fromJson("""
            {"minecraft:geometry":[{"description":{"identifier":"geometry.rest","texture_width":64,"texture_height":64},
             "bones":[{"name":"root","pivot":[0,0,0],"rotation":[5,25,10]},
              {"name":"waist","parent":"root","pivot":[0,12,0],"rotation":[20,0,15]},
              {"name":"body","parent":"waist","pivot":[0,24,0],"rotation":[0,10,0]}]}]}
            """).getFirst();
        final var owner = BedrockGeometry.playerModel(geometry, false);
        final State state = new State();
        state.pose = BedrockBoneAnimation.parse(JsonParser.parseString("""
            {"bones":{"root":{"position":[0,0,0]}}}
            """).getAsJsonObject()).playback().sample(0, Map.of());
        owner.setupAnim(state);
        final var resting = BedrockAnimatedModel.deformations(owner);
        for (final var deformation : resting.values()) {
            assertTrue(new Matrix4f().equals(deformation, .0001F));
        }

        final var bindModel = BedrockGeometry.animatedModel(geometry, Map.of());
        final var bindBody = bindModel.locatorTransform(new BedrockModelLocators.Locator("body", 0, 0, 0, 0, 0, 0, false));
        state.pose = BedrockBoneAnimation.parse(JsonParser.parseString("""
            {"bones":{"root":{"position":[0,3,0]},"body":{"rotation":[10,20,0]}}}
            """).getAsJsonObject()).playback().sample(0, Map.of());
        owner.setupAnim(state);
        final var currentBody = new Matrix4f().translate(owner.body.x, owner.body.y, owner.body.z)
                .rotateZYX(owner.body.zRot, owner.body.yRot, owner.body.xRot).scale(owner.body.xScale, owner.body.yScale, owner.body.zScale);
        assertTrue(currentBody.mul(new Matrix4f(bindBody).invert())
                .equals(BedrockAnimatedModel.deformations(owner).get("body"), .0001F));

        state.pose = Map.of();
        owner.setupAnim(state);
        assertNull(((BedrockPlayerModel) owner).animatedDeformations());
        assertEquals(6, BedrockAnimatedModel.deformations(owner).size());
    }

    private static final class State extends AvatarRenderState implements BedrockPlayerAnimationState {
        private Map<String, BedrockBoneAnimation.Transform> pose = Map.of();
        private BedrockActorAnimation.Visibility visibility =
                BedrockActorAnimation.Visibility.UNSPECIFIED;

        @Override
        public BedrockActorAnimation.Visibility bedrockBodyVisibility() {
            return this.visibility;
        }

        @Override
        public void bedrockBodyVisibility(final BedrockActorAnimation.Visibility visibility) {
            this.visibility = visibility;
        }

        @Override
        public Map<String, BedrockBoneAnimation.Transform> bedrockAnimationPose() {
            return this.pose;
        }

        @Override
        public void bedrockAnimationPose(final Map<String, BedrockBoneAnimation.Transform> pose) {
            this.pose = pose;
        }
    }

}
