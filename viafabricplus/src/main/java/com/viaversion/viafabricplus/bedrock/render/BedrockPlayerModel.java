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

import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorAnimation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockBoneAnimation;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.HumanoidArm;

import java.util.Map;
import org.joml.Matrix4f;

/** Applies native actor and emote poses to the authored bone hierarchy. */
final class BedrockPlayerModel extends PlayerModel {

    private final Map<String, ModelPart> children;
    private final Map<String, ModelPart> ordinary;
    private final BedrockAnimatedModel animated;
    private final float handOffset;

    BedrockPlayerModel(
            final ModelPart root,
            final boolean slim,
            final Map<String, ModelPart> children,
            final BedrockAnimatedModel animated) {
        super(root, slim);
        this.children = children;
        this.ordinary = Map.copyOf(children);
        this.animated = animated;
        this.handOffset = slim ? .5F / 16F : 0F;
    }

    @Override
    public void setupAnim(final AvatarRenderState state) {
        this.setupAnim(state, state instanceof BedrockPlayerAnimationState nativeState
                ? nativeState.bedrockBodyVisibility() : BedrockActorAnimation.Visibility.UNSPECIFIED);
    }

    void setupAnim(final AvatarRenderState state, final BedrockActorAnimation.Visibility visibility) {
        this.children.clear();
        this.children.putAll(this.ordinary);
        super.setupAnim(state);
        final Map<String, BedrockBoneAnimation.Transform> pose = state instanceof BedrockPlayerAnimationState nativeState
                ? nativeState.bedrockAnimationPose() : Map.of();
        if (pose.isEmpty() && !visibility.specified()) {
            return;
        }
        this.animated.pose(pose);
        this.animated.visibility(visibility);
        this.animated.copyHumanoidPose(this);
        this.children.clear();
        this.children.put("animated", this.animated.model().root());
    }

    @Override
    public void translateToHand(final AvatarRenderState state, final HumanoidArm arm, final PoseStack poses) {
        final var matrix = this.children.get("animated") == this.animated.model().root()
                ? this.animated.boneMatrix(arm == HumanoidArm.RIGHT ? "rightarm" : "leftarm") : null;
        if (matrix == null) {
            super.translateToHand(state, arm, poses);
            return;
        }
        this.root().translateAndRotate(poses);
        // SRT decomposition loses inherited shear and reflection, and is undefined for collapsed bones.
        matrix.m30(matrix.m30() / 16F + (arm == HumanoidArm.RIGHT ? this.handOffset : -this.handOffset))
                .m31(matrix.m31() / 16F).m32(matrix.m32() / 16F);
        poses.mulPose(matrix);
    }

    /**
     * Moves the pose to the native rightItem or leftItem bone, where native renderers attach held items. Returns
     * false while the Java hierarchy is drawn or the geometry has no such bone.
     */
    boolean translateToItemBone(final HumanoidArm arm, final PoseStack poses) {
        final var matrix = this.children.get("animated") == this.animated.model().root()
                ? this.animated.boneMatrix(arm == HumanoidArm.RIGHT ? "rightitem" : "leftitem") : null;
        if (matrix == null) {
            return false;
        }
        this.root().translateAndRotate(poses);
        matrix.m30(matrix.m30() / 16F).m31(matrix.m31() / 16F).m32(matrix.m32() / 16F);
        poses.mulPose(matrix);
        return true;
    }

    Map<String, Matrix4f> boneMatrices() {
        return this.animated.boneMatrices();
    }

    /** Uses global bind/current transforms only while the native hierarchy is the rendered tree. */
    Map<String, Matrix4f> animatedDeformations() {
        return this.children.get("animated") == this.animated.model().root() ? this.animated.deformations() : null;
    }

}
