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

import net.minecraft.client.model.geom.ModelPart;
import net.pistonmaster.cubeconverter.model.element.BoneTransforms;
import org.joml.Matrix4f;

/** Composes a native bone in model coordinates, before the actor and camera transforms. */
final class BedrockBoneTransform {

    private BedrockBoneTransform() {
    }

    static Matrix4f compose(final Matrix4f parent, final ModelPart bone, final boolean entityRelative) {
        return BoneTransforms.compose(parent, bone.x, bone.y, bone.z, bone.xRot, bone.yRot, bone.zRot,
                bone.xScale, bone.yScale, bone.zScale, entityRelative);
    }

}
