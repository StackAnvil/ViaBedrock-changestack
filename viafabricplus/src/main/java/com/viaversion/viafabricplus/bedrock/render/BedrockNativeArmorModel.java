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

import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Map;

/**
 * A Java humanoid armor piece posed from a native actor's bones, the way native players pose Java's humanoid parts.
 * Each Java part follows the global matrix of the native bone with the same role.
 */
final class BedrockNativeArmorModel extends Model<BedrockNativeArmorModel.Pose> {

    private static final Map<String, String> BONES = Map.of("head", "head", "hat", "head", "body", "body",
            "right_arm", "rightarm", "left_arm", "leftarm", "right_leg", "rightleg", "left_leg", "leftleg");

    BedrockNativeArmorModel(final ModelPart root) {
        super(root, RenderTypes::armorCutoutNoCull);
    }

    @Override
    public void setupAnim(final Pose pose) {
        this.resetPose();
        BONES.forEach((partName, boneName) -> {
            if (!this.root.hasChild(partName)) {
                return;
            }
            final ModelPart part = this.root.getChild(partName);
            final Matrix4f matrix = pose.bones().get(boneName);
            if (matrix == null) {
                part.visible = false;
                return;
            }
            final Vector3f position = matrix.getTranslation(new Vector3f());
            final Vector3f rotation = matrix.getUnnormalizedRotation(new Quaternionf()).normalize().getEulerAnglesZYX(new Vector3f());
            final Vector3f scale = matrix.getScale(new Vector3f());
            part.setPos(position.x, position.y, position.z);
            part.setRotation(rotation.x, rotation.y, rotation.z);
            part.xScale = scale.x;
            part.yScale = scale.y;
            part.zScale = scale.z;
        });
    }

    /** The native bone matrices in model pixels, keyed by lower-case bone name. */
    record Pose(Map<String, Matrix4f> bones) {
    }

}
